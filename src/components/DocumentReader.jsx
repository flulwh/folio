import React, { useCallback, useEffect, useRef, useState } from 'react';
import { motion } from 'motion/react';
import { useAppActions, useProgress, useSettings } from '../store/AppStore.jsx';
import { useMotionKit } from '../design/motion.js';
import { formatPercent } from '../utils/format.js';
import {
  clampPage,
  columnCountForWidth,
  createRangeCache,
  fitPdfPage,
  nearbyPages,
  pdfOutputScale,
  pdfPageCacheKey,
  pdfPercent,
} from '../utils/documentPage.js';
import { IconArrowLeft, IconChevron, IconList, IconX } from './Icons.jsx';

/* ------------------------------------------------------------------ */
/*  EPUB / PDF 阅读器                                                   */
/*  ------------------------------------------------------------------ */
/*  EPUB 交给 foliate-js（分页、目录、CFI 定位都是它自己的实现），PDF 交给  */
/*  pdf.js 渲染成 canvas。这里只做外壳：读文件、进度回写、翻页与目录面板。  */
/*  进度沿用 progress.json 的旧字段（paraIndex / percent / chapterTitle …），*/
/*  额外多写 location（EPUB 的 CFI）或 page（PDF 页码），旧端读到会忽略。  */
/* ------------------------------------------------------------------ */

/** 目录拍平一层，缩进表达层级 */
function flattenToc(items, depth = 0, out = []) {
  for (const item of items || []) {
    if (item?.label) out.push({ label: item.label, href: item.href, depth });
    if (item?.subitems?.length) flattenToc(item.subitems, depth + 1, out);
  }
  return out;
}

/** 把当前主题的墨色注入 EPUB 的 iframe，字体与版式尽量留给原书。 */
function applyEpubStyles(view, host, settings) {
  if (!view?.renderer?.setStyles || !host) return;
  const cs = getComputedStyle(host);
  const text = cs.getPropertyValue('--text').trim() || '#1c1815';
  const accent = cs.getPropertyValue('--accent').trim() || '#b1402c';
  const serif = cs.getPropertyValue('--font-serif').trim() || 'serif';
  const size = Number(settings.fontSize) || 18;
  const lineHeight = Number(settings.lineHeight) || 1.8;
  view.renderer.setStyles(`
    html, body { background: transparent !important; }
    html { font-size: ${size}px; }
    body {
      color: ${text} !important;
      font-family: ${serif};
      line-height: ${lineHeight};
      -webkit-font-smoothing: subpixel-antialiased;
      text-rendering: auto;
    }
    p, li, dd, dt, blockquote, h1, h2, h3, h4, h5, h6 { color: inherit; }
    a { color: ${accent} !important; }
    img, svg, video { max-width: 100% !important; height: auto !important; }
    ::selection { background: ${accent}33; }
  `);
}

function motionAllowed(settings) {
  if (settings?.reduceMotion) return false;
  return !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
}

/**
 * 把主进程的分段读取伪装成 Blob：foliate 的 zip.js 只用到 `size`、
 * `slice(start, end).arrayBuffer()`（偶尔整份 `arrayBuffer()`）。
 * 这样 EPUB 的中央目录与单章资源是现读的，不用把整本先塞进渲染层内存。
 */
function makeRangeBackedFile({ name, type, size, readSlice }) {
  const clamp = (value, fallback) => {
    const num = Math.floor(Number(value));
    if (!Number.isFinite(num)) return fallback;
    return Math.max(0, Math.min(size, num));
  };
  const slice = async (start, end) => {
    const from = clamp(start, 0);
    const to = Math.max(from, clamp(end, size));
    if (to <= from) return new ArrayBuffer(0);
    return readSlice(from, to - from);
  };
  return {
    name,
    type,
    size,
    slice: (start, end) => ({ arrayBuffer: () => slice(start, end) }),
    arrayBuffer: () => slice(0, size),
  };
}

async function readExactRange(readRange, filePath, offset, length) {
  const res = await readRange(filePath, offset, length);
  if (res?.error) throw new Error(res.error);
  const data = res.data instanceof Uint8Array ? res.data : new Uint8Array(res.data || []);
  // 主进程截断时宁可报错，也不能把半份 zip / PDF 数据交给解包器
  if (data.byteLength !== length) throw new Error('读取电子书内容失败，文件可能已被移动或损坏');
  return data.buffer.slice(data.byteOffset, data.byteOffset + data.byteLength);
}

function releaseCachedPage(entry) {
  try {
    entry?.bitmap?.close?.();
  } catch {
    /* ImageBitmap 可能已经关掉 */
  }
}

function paintBitmap(canvas, entry) {
  const bitmap = entry.bitmap;
  const w = bitmap.width;
  const h = bitmap.height;
  if (canvas.width !== w) canvas.width = w;
  if (canvas.height !== h) canvas.height = h;
  canvas.style.width = `${entry.cssWidth}px`;
  canvas.style.height = `${entry.cssHeight}px`;
  const context = canvas.getContext('2d', { alpha: false });
  context.setTransform(1, 0, 0, 1, 0, 0);
  context.drawImage(bitmap, 0, 0);
}

export default function DocumentReader({ book, onClose }) {
  const { saveProgress, statBookBinary, readBookRange } = useAppActions();
  const progress = useProgress();
  const settings = useSettings();
  const kit = useMotionKit();

  const isEpub = book.format === 'epub';
  // 只在挂载时取一次存档：之后的 progress 变化来自本组件自己的回写
  const savedRef = useRef(progress[book.id]);
  const rootRef = useRef(null);
  const stageRef = useRef(null);
  const canvasRef = useRef(null);
  const viewRef = useRef(null);
  const pdfRef = useRef(null);
  const saveTimer = useRef(null);
  const lastPatch = useRef(null);
  const idleTimer = useRef(null);
  const pageNumRef = useRef(1);
  const pageCountRef = useRef(0);
  const statusRef = useRef('loading');
  const pdfCacheRef = useRef(new Map());
  const pdfPaintGen = useRef(0);
  const wheelLock = useRef(0);

  const [status, setStatus] = useState('loading');
  const [error, setError] = useState('');
  const [percent, setPercent] = useState(() => Number(savedRef.current?.percent) || 0);
  const [chapterTitle, setChapterTitle] = useState('');
  const [toc, setToc] = useState([]);
  const [tocOpen, setTocOpen] = useState(false);
  const [pageNum, setPageNum] = useState(1);
  const [pageCount, setPageCount] = useState(0);
  const [pageInput, setPageInput] = useState('');
  const [uiVisible, setUiVisible] = useState(true);
  const [resizeTick, setResizeTick] = useState(0);

  statusRef.current = status;
  pageNumRef.current = pageNum;
  pageCountRef.current = pageCount;

  const clearPdfCache = useCallback(() => {
    for (const entry of pdfCacheRef.current.values()) releaseCachedPage(entry);
    pdfCacheRef.current.clear();
  }, []);

  /* ------------------------------ 进度回写 ------------------------------ */
  const writeProgress = useCallback(
    (patch) => {
      lastPatch.current = patch;
      if (saveTimer.current) clearTimeout(saveTimer.current);
      saveTimer.current = setTimeout(() => {
        saveProgress(book.id, { ...patch, updatedAt: Date.now() });
      }, 700);
    },
    [book.id, saveProgress]
  );

  // 关书时把还没落盘的进度立即写掉，别等 700ms 的防抖
  const flushProgress = useCallback(() => {
    if (saveTimer.current) clearTimeout(saveTimer.current);
    const patch = lastPatch.current;
    if (patch) saveProgress(book.id, { ...patch, updatedAt: Date.now() });
  }, [book.id, saveProgress]);

  const onEpubRelocate = useCallback(
    (event) => {
      const detail = event.detail || {};
      const raw = typeof detail.fraction === 'number' && Number.isFinite(detail.fraction)
        ? detail.fraction
        : null;
      const section = detail.section;
      const derived = section && Number(section.total) > 0
        ? Number(section.current) / Number(section.total)
        : null;
      // foliate 对固定版式（pre-paginated）上报的 fraction 恒为 0，此时用章节位置兜底，
      // 否则每翻一页都会把进度写成 0
      const fraction = raw == null ? derived : raw === 0 && derived ? derived : raw;
      if (fraction == null) return; // 拿不到位置就保留旧进度，别写一个假的 0
      const title = detail.tocItem?.label || '';
      const value = Math.min(100, Math.max(0, fraction * 100));
      setPercent(value);
      setChapterTitle(title);
      writeProgress({
        paraIndex: 0,
        percent: value,
        chapterIndex: detail.section?.current ?? 0,
        chapterTitle: title,
        location: detail.cfi || '',
      });
    },
    [writeProgress]
  );

  const applyStageLayout = useCallback(() => {
    const view = viewRef.current;
    if (view) {
      const width = stageRef.current?.clientWidth || window.innerWidth;
      view.setAttribute('max-column-count', String(columnCountForWidth(width)));
    }
    setResizeTick((tick) => tick + 1);
  }, []);

  /* ------------------------------ EPUB ------------------------------ */
  useEffect(() => {
    if (!isEpub) return undefined;
    let cancelled = false;
    let view = null;
    setStatus('loading');
    setError('');
    (async () => {
      try {
        const info = await statBookBinary(book.filePath);
        if (info?.error) throw new Error(info.error);
        const size = Number(info?.size) || 0;
        if (!size) throw new Error('这本书是空的');
        if (cancelled || !stageRef.current) return;
        // view.js 负责注册 <foliate-view>，并自带 zip.js 解包
        await import('foliate-js/view.js');
        if (cancelled || !stageRef.current) return;
        const readSlice = createRangeCache((offset, length) =>
          readExactRange(readBookRange, book.filePath, offset, length)
        );
        // 用分段读取替身代替 File：zip.js 只按需读中央目录与当前章节
        const file = makeRangeBackedFile({
          name: `${book.name || 'book'}.epub`,
          type: 'application/epub+zip',
          size,
          readSlice,
        });
        view = document.createElement('foliate-view');
        view.setAttribute('flow', 'paginated');
        view.setAttribute('gap', '6%');
        view.setAttribute('margin', '0');
        view.setAttribute('max-inline-size', '820px');
        view.setAttribute(
          'max-column-count',
          String(columnCountForWidth(stageRef.current.clientWidth || window.innerWidth))
        );
        view.className = 'doc-epub';
        view.addEventListener('relocate', onEpubRelocate);
        stageRef.current.replaceChildren(view);
        viewRef.current = view;
        await view.open(file);
        if (cancelled) return;
        setToc(flattenToc(view.book?.toc || []));
        applyEpubStyles(view, rootRef.current, settings);
        if (motionAllowed(settings)) view.renderer?.toggleAttribute('animated', true);
        const location = savedRef.current?.location;
        await view.init(location ? { lastLocation: location } : {});
        if (cancelled) return;
        // 进度可能来自安卓端：那里只有全书百分比、没有 CFI，按比例落到最接近的位置
        const savedPercent = Number(savedRef.current?.percent) || 0;
        if (!location && savedPercent > 0) {
          try {
            await view.goToFraction(Math.min(100, savedPercent) / 100);
          } catch {
            /* 落位失败就从开头读，不影响打开 */
          }
        }
        if (cancelled) return;
        setStatus('ready');
      } catch (err) {
        if (cancelled) return;
        setError(err.message || '这本 EPUB 打不开');
        setStatus('error');
      }
    })();
    return () => {
      cancelled = true;
      try {
        view?.close();
      } catch {
        /* 元素已被移除 */
      }
      viewRef.current = null;
    };
    // settings 只影响样式与翻页动画，由下面的 effect 单独处理，避免换主题时重载整本书
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [book.filePath, book.name, book.id, isEpub, onEpubRelocate, statBookBinary, readBookRange]);

  /* ------------------------------ PDF ------------------------------ */
  useEffect(() => {
    if (isEpub) return undefined;
    let cancelled = false;
    let doc = null;
    let task = null;
    let transport = null;
    setStatus('loading');
    setError('');
    (async () => {
      try {
        const info = await statBookBinary(book.filePath);
        if (info?.error) throw new Error(info.error);
        const size = Number(info?.size) || 0;
        if (!size) throw new Error('这本书是空的');
        if (cancelled) return;
        const pdfjs = await import('pdfjs-dist');
        const worker = await import('pdfjs-dist/build/pdf.worker.min.mjs?url');
        pdfjs.GlobalWorkerOptions.workerSrc = worker.default;
        // renderer worker：把页面绘制搬进 OffscreenCanvas，主线程只收 ImageBitmap
        const renderer = await import('pdfjs-dist/build/pdf.renderer.min.mjs?url');
        pdfjs.GlobalWorkerOptions.rendererSrc = renderer.default;
        const readSlice = createRangeCache((offset, length) =>
          readExactRange(readBookRange, book.filePath, offset, length)
        );
        // 只把 pdf.js 要的那几段（xref、对象流、当前页与相邻页资源）现读过来，
        // 整本 PDF 不进主进程堆，也不整份穿过 IPC。
        transport = new pdfjs.PDFDataRangeTransport(size, null);
        transport.requestDataRange = (begin, end) => {
          readSlice(begin, end - begin)
            .then((buf) => {
              if (cancelled) return;
              transport.onDataRange(begin, new Uint8Array(buf));
            })
            .catch(() => {
              if (!cancelled) transport.abort();
            });
        };
        task = pdfjs.getDocument({
          range: transport,
          rangeChunkSize: 256 * 1024,
          disableStream: true,
          disableAutoFetch: true,
          // 硬件加速绘制 + 大页兜底：超大图不直接撕内存
          enableHWA: true,
          maxImageSize: 16 * 1024 * 1024,
          canvasMaxAreaInBytes: 256 * 1024 * 1024,
        });
        doc = await task.promise;
        if (cancelled) return;
        pdfRef.current = doc;
        setPageCount(doc.numPages);
        const saved = savedRef.current;
        // 百分比是 0 基：第 1 页 0%，最后一页 100%
        const fromPercent = Math.round(
          ((Number(saved?.percent) || 0) / 100) * Math.max(0, doc.numPages - 1)
        ) + 1;
        const start = clampPage(Number(saved?.page) || fromPercent || 1, doc.numPages);
        pageNumRef.current = start;
        setPageNum(start);
        setStatus('ready');
      } catch (err) {
        if (cancelled) return;
        setError(err.message || '这个 PDF 打不开');
        setStatus('error');
      }
    })();
    return () => {
      cancelled = true;
      try {
        transport?.abort();
        // PDFDocumentProxy 没有 destroy；销毁 worker 走 loadingTask
        task?.destroy?.();
      } catch {
        /* 已销毁 */
      }
      if (pdfRef.current === doc) pdfRef.current = null;
      clearPdfCache();
    };
  }, [book.filePath, book.id, isEpub, statBookBinary, readBookRange, clearPdfCache]);

  /* ------------------------------ PDF 单页渲染 ------------------------------ */
  useEffect(() => {
    if (isEpub || status !== 'ready') return undefined;
    const doc = pdfRef.current;
    const canvas = canvasRef.current;
    const stage = stageRef.current;
    if (!doc || !canvas || !stage) return undefined;
    let cancelled = false;
    const tasks = [];
    const gen = ++pdfPaintGen.current;
    const cache = pdfCacheRef.current;

    const layoutKey = (num, scale) => pdfPageCacheKey({
      page: num,
      stageWidth: stage.clientWidth,
      stageHeight: stage.clientHeight,
      scale,
    });

    const renderPage = async (num) => {
      const page = await doc.getPage(num);
      if (cancelled) {
        page.cleanup();
        return null;
      }
      const base = page.getViewport({ scale: 1 });
      const fit = fitPdfPage(base.width, base.height, stage.clientWidth, stage.clientHeight);
      const dpr = pdfOutputScale(window.devicePixelRatio || 1, fit.cssWidth, fit.cssHeight);
      const key = layoutKey(num, dpr);
      const hit = cache.get(num);
      if (hit && hit.key === key) {
        cache.delete(num);
        cache.set(num, hit);
        page.cleanup();
        return hit;
      }
      const viewport = page.getViewport({ scale: fit.scale * dpr });
      const offscreen = document.createElement('canvas');
      offscreen.width = Math.max(1, Math.round(viewport.width));
      offscreen.height = Math.max(1, Math.round(viewport.height));
      const renderTask = page.render({
        canvas: offscreen,
        viewport,
        intent: 'display',
      });
      tasks.push(renderTask);
      try {
        await renderTask.promise;
      } catch (err) {
        page.cleanup();
        throw err;
      }
      if (cancelled) {
        page.cleanup();
        return null;
      }
      let bitmap;
      try {
        bitmap = await createImageBitmap(offscreen);
      } catch {
        bitmap = offscreen;
      }
      page.cleanup();
      const entry = {
        key,
        bitmap,
        cssWidth: fit.cssWidth,
        cssHeight: fit.cssHeight,
      };
      const previous = cache.get(num);
      if (previous && previous !== entry) releaseCachedPage(previous);
      cache.set(num, entry);
      return entry;
    };

    (async () => {
      try {
        const current = await renderPage(pageNum);
        if (cancelled || gen !== pdfPaintGen.current || !current) return;
        paintBitmap(canvas, current);
        canvas.dataset.ready = '1';

        const keep = nearbyPages(pageNum, doc.numPages);
        for (const [num, entry] of [...cache.entries()]) {
          if (!keep.includes(num)) {
            releaseCachedPage(entry);
            cache.delete(num);
          }
        }
        for (const num of keep) {
          if (cancelled || gen !== pdfPaintGen.current || num === pageNum) continue;
          try {
            await renderPage(num);
          } catch (err) {
            if (err?.name !== 'RenderingCancelledException') {
              /* 预取失败不影响正在看的这一页 */
            }
          }
        }
      } catch (err) {
        // 翻页太快会取消上一张的渲染，这类异常不用提示；旧页留在画布上直到新页画完
        if (!cancelled && err?.name !== 'RenderingCancelledException') {
          setError(err.message || '这一页渲染失败');
          setStatus('error');
        }
      }
    })();
    return () => {
      cancelled = true;
      for (const renderTask of tasks) {
        try {
          renderTask?.cancel?.();
        } catch {
          /* 渲染已完成 */
        }
      }
    };
  }, [isEpub, status, pageNum, resizeTick]);

  /* ------------------------------ 进度显示 / 回写（PDF） ------------------------------ */
  useEffect(() => {
    if (isEpub || !pageCount) return;
    const value = pdfPercent(pageNum, pageCount);
    setPercent(value);
    const title = `第 ${pageNum} / ${pageCount} 页`;
    setChapterTitle(title);
    writeProgress({
      paraIndex: pageNum - 1,
      percent: value,
      chapterIndex: pageNum - 1,
      chapterTitle: title,
      page: pageNum,
    });
  }, [isEpub, pageNum, pageCount, writeProgress]);

  /* ------------------------------ 主题 / 正文字号变化 ------------------------------ */
  useEffect(() => {
    if (!isEpub || status !== 'ready') return;
    applyEpubStyles(viewRef.current, rootRef.current, settings);
    viewRef.current?.renderer?.toggleAttribute('animated', motionAllowed(settings));
  }, [isEpub, status, settings]);

  /* ------------------------------ 窗口尺寸 ------------------------------ */
  useEffect(() => {
    let timer = 0;
    let lastW = stageRef.current?.clientWidth || 0;
    let lastH = stageRef.current?.clientHeight || 0;
    const schedule = () => {
      // 拖拽窗口时每个像素都会触发 resize：合并成一次，避免反复重排/重绘 PDF
      if (timer) clearTimeout(timer);
      timer = window.setTimeout(() => {
        const stage = stageRef.current;
        const width = stage?.clientWidth || 0;
        const height = stage?.clientHeight || 0;
        if (width === lastW && height === lastH) return;
        lastW = width;
        lastH = height;
        clearPdfCache();
        applyStageLayout();
      }, 80);
    };
    window.addEventListener('resize', schedule);
    const stage = stageRef.current;
    const observer = stage && typeof ResizeObserver === 'function'
      ? new ResizeObserver(schedule)
      : null;
    observer?.observe(stage);
    return () => {
      window.removeEventListener('resize', schedule);
      observer?.disconnect();
      if (timer) clearTimeout(timer);
    };
  }, [applyStageLayout, clearPdfCache]);

  /* 直接关窗口时组件来不及 handleClose，把 700ms 防抖里的进度立刻落盘 */
  useEffect(() => {
    const onHide = () => flushProgress();
    window.addEventListener('pagehide', onHide);
    window.addEventListener('beforeunload', onHide);
    return () => {
      window.removeEventListener('pagehide', onHide);
      window.removeEventListener('beforeunload', onHide);
    };
  }, [flushProgress]);

  /* ------------------------------ 交互 ------------------------------ */
  const wake = useCallback(() => {
    setUiVisible(true);
    if (idleTimer.current) clearTimeout(idleTimer.current);
    idleTimer.current = setTimeout(() => setUiVisible(false), 2600);
  }, []);

  useEffect(() => {
    wake();
    window.addEventListener('mousemove', wake);
    return () => {
      window.removeEventListener('mousemove', wake);
      if (idleTimer.current) clearTimeout(idleTimer.current);
    };
  }, [wake]);

  const setPdfPage = useCallback((next) => {
    const page = clampPage(next, pageCountRef.current);
    if (page === pageNumRef.current) return;
    pageNumRef.current = page;
    setPageNum(page);
  }, []);

  const goPrev = useCallback(() => {
    if (statusRef.current !== 'ready') return;
    if (isEpub) {
      Promise.resolve(viewRef.current?.prev(undefined, { discrete: true })).catch(() => {});
      return;
    }
    setPdfPage(pageNumRef.current - 1);
  }, [isEpub, setPdfPage]);

  const goNext = useCallback(() => {
    if (statusRef.current !== 'ready') return;
    if (isEpub) {
      Promise.resolve(viewRef.current?.next(undefined, { discrete: true })).catch(() => {});
      return;
    }
    setPdfPage(pageNumRef.current + 1);
  }, [isEpub, setPdfPage]);

  const jumpToPage = useCallback(
    (event) => {
      event.preventDefault();
      const n = Number.parseInt(pageInput, 10);
      if (!Number.isFinite(n) || !pageCount) return;
      setPdfPage(n);
      setPageInput('');
    },
    [pageCount, pageInput, setPdfPage]
  );

  const handleClose = useCallback(() => {
    flushProgress();
    onClose();
  }, [flushProgress, onClose]);

  useEffect(() => {
    const onKey = (event) => {
      const tag = (event.target?.tagName || '').toLowerCase();
      if (tag === 'input' || tag === 'textarea' || event.target?.isContentEditable) return;
      if (event.key === 'Escape') {
        event.preventDefault();
        if (tocOpen) setTocOpen(false);
        else handleClose();
        return;
      }
      if (tocOpen) return;
      if (event.key === 'ArrowLeft' || event.key === 'PageUp') {
        event.preventDefault();
        goPrev();
      } else if (event.key === 'ArrowRight' || event.key === 'PageDown' || event.key === ' ') {
        event.preventDefault();
        goNext();
      } else if (!isEpub && event.key === 'Home') {
        event.preventDefault();
        setPdfPage(1);
      } else if (!isEpub && event.key === 'End') {
        event.preventDefault();
        setPdfPage(pageCountRef.current);
      } else if ((event.key === 't' || event.key === 'T') && toc.length) {
        setTocOpen((open) => !open);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [tocOpen, toc.length, goPrev, goNext, handleClose, isEpub, setPdfPage]);

  useEffect(() => {
    const stage = stageRef.current;
    if (!stage || isEpub) return undefined;
    const onWheel = (event) => {
      if (statusRef.current !== 'ready') return;
      if (Math.abs(event.deltaY) < 8 && Math.abs(event.deltaX) < 8) return;
      event.preventDefault();
      const now = Date.now();
      if (now - wheelLock.current < 160) return;
      wheelLock.current = now;
      if (event.deltaY > 0 || event.deltaX > 0) goNext();
      else goPrev();
    };
    stage.addEventListener('wheel', onWheel, { passive: false });
    return () => stage.removeEventListener('wheel', onWheel);
  }, [isEpub, goNext, goPrev, status]);

  return (
    <div className="doc-reader" ref={rootRef} data-format={book.format}>
      <motion.header
        className="reader-header"
        animate={{ y: uiVisible ? 0 : -84, opacity: uiVisible ? 1 : 0 }}
        transition={kit.chrome}
        style={{ pointerEvents: uiVisible ? 'auto' : 'none' }}
      >
        <div className="reader-head-left">
          <button className="icon-btn" onClick={handleClose} title="返回书架 (Esc)" aria-label="返回书架">
            <IconArrowLeft />
          </button>
          <div className="reader-head-titles">
            <span className="reader-book" title={book.name}>
              {book.name}
            </span>
            <span className="reader-chapter">
              {chapterTitle || (isEpub ? 'EPUB' : 'PDF')}
            </span>
          </div>
        </div>
        <div className="reader-head-right">
          <span className="reader-percent">{formatPercent(percent)}</span>
          {!isEpub && pageCount > 0 && (
            <form className="doc-page-jump" onSubmit={jumpToPage}>
              <input
                aria-label="跳转页码"
                inputMode="numeric"
                placeholder={`${pageNum}/${pageCount}`}
                value={pageInput}
                onChange={(event) => setPageInput(event.target.value.replace(/\D/g, ''))}
              />
            </form>
          )}
          {isEpub && toc.length > 0 && (
            <button
              className={`icon-btn${tocOpen ? ' active' : ''}`}
              onClick={() => setTocOpen((open) => !open)}
              title="目录 (T)"
              aria-label="目录"
            >
              <IconList />
            </button>
          )}
        </div>
      </motion.header>

      <div className="reader-hairline active" style={{ width: `${percent}%` }} />

      <div
        className={`doc-stage${isEpub ? ' doc-epub-stage' : ' doc-pdf-stage'}`}
        ref={stageRef}
      >
        {!isEpub && status === 'ready' && <canvas className="doc-pdf-page" ref={canvasRef} />}
      </div>

      {status !== 'ready' && (
        <div className="doc-overlay">
          {status === 'loading' ? (
            <div className="doc-hint">
              <span className="reader-measuring-dot" />
              正在打开 {isEpub ? 'EPUB' : 'PDF'}…
            </div>
          ) : (
            <div className="doc-error">
              <p>{error || '这本电子书打不开'}</p>
              <button className="btn ghost" onClick={handleClose}>
                返回书架
              </button>
            </div>
          )}
        </div>
      )}

      {status === 'ready' && (
        <>
          <button
            className="doc-edge prev"
            onClick={goPrev}
            disabled={!isEpub && pageNum <= 1}
            title="上一页 (←)"
            aria-label="上一页"
          >
            <IconChevron size={18} style={{ transform: 'rotate(180deg)' }} />
          </button>
          <button
            className="doc-edge next"
            onClick={goNext}
            disabled={!isEpub && pageNum >= pageCount}
            title="下一页 (→)"
            aria-label="下一页"
          >
            <IconChevron size={18} />
          </button>
        </>
      )}

      {tocOpen && (
        <motion.aside
          className="doc-toc"
          role="dialog"
          aria-label="目录"
          initial={{ x: -28, opacity: 0 }}
          animate={{ x: 0, opacity: 1 }}
          transition={kit.chrome}
        >
          <div className="doc-toc-head">
            <span>目录</span>
            <button className="icon-btn" onClick={() => setTocOpen(false)} title="关闭 (Esc)">
              <IconX size={16} />
            </button>
          </div>
          <ul className="doc-toc-list">
            {toc.map((item, index) => (
              <li key={`${item.href}-${index}`}>
                <button
                  className="doc-toc-item"
                  style={{ paddingLeft: 14 + item.depth * 14 }}
                  onClick={() => {
                    setTocOpen(false);
                    viewRef.current?.goTo(item.href);
                  }}
                >
                  {item.label}
                </button>
              </li>
            ))}
          </ul>
        </motion.aside>
      )}
    </div>
  );
}
