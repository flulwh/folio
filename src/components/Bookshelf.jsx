import React, { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import { LiquidGlass } from '@vepando/liquid-glass-react';
import { useMotionKit } from '../design/motion.js';
import { cleanSourceName } from '../utils/text.js';
import { useAppActions, useBooks, useDevices, useProgress, useSources, dataApi } from '../store/AppStore.jsx';
import SourcePanel from './SourcePanel.jsx';
import LogPanel from './LogPanel.jsx';
import Segmented from './Segmented.jsx';
import { SAMPLE_BOOK_CONTENT, SAMPLE_BOOK_NAME } from '../data/sampleBook.js';
import { decodeBuffer, formatDate, formatPercent, isEbookFile, isProbablyTextFile } from '../utils/format.js';
import {
  buildReadingInsights,
  libraryMetaFor,
  readLibraryMeta,
  readShelfOrder,
  writeLibraryMeta,
  writeShelfOrder,
} from '../utils/insights.js';
import ReadingInsights from './ReadingInsights.jsx';
import BookDetail from './BookDetail.jsx';
import { useCachedCover, useCoverReadyTick, usePrimeShelfCovers } from '../hooks/useCachedCover.js';
import { useNotices } from '../hooks/useNotices.js';
import { ContextMenuArea } from '../ui/Menu.jsx';
import {
  IconBell,
  IconBook,
  IconCheck,
  IconCloud,
  IconCommand,
  IconDatabase,
  IconShare,
  IconGrid,
  IconHeart,
  IconInfo,
  IconPlus,
  IconSearch,
  IconSettings,
  IconSparkle,
  IconTerminal,
  IconTrash,
  IconX,
} from './Icons.jsx';

function hashHue(name) {
  let h = 0;
  for (let i = 0; i < name.length; i += 1) h = (h * 31 + name.charCodeAt(i)) % 360;
  return h;
}

/**
 * Curated cover palettes instead of raw hue rotation: every book lands on a
 * muted, modern tone that sits calmly next to the other three themes, and the
 * same title always gets the same colour.
 */
const COVER_PALETTES = [
  { a: [231, 36, 80], b: [232, 30, 63], ink: [232, 38, 18] }, // indigo
  { a: [216, 18, 82], b: [217, 15, 65], ink: [217, 22, 17] }, // slate
  { a: [158, 28, 78], b: [160, 24, 59], ink: [160, 32, 17] }, // emerald
  { a: [345, 36, 84], b: [344, 30, 67], ink: [344, 36, 23] }, // rose
  { a: [36, 48, 81], b: [30, 42, 65], ink: [28, 44, 19] }, // amber
  { a: [268, 30, 82], b: [272, 26, 65], ink: [270, 32, 19] }, // violet
];

function coverStyle(book) {
  const seed = book.hue ?? hashHue(book.name || 'book');
  const p = COVER_PALETTES[seed % COVER_PALETTES.length];
  return {
    '--cover-a': `hsl(${p.a[0]} ${p.a[1]}% ${p.a[2]}%)`,
    '--cover-b': `hsl(${p.b[0]} ${p.b[1]}% ${p.b[2]}%)`,
    '--cover-ink': `hsl(${p.ink[0]} ${p.ink[1]}% ${p.ink[2]}%)`,
  };
}

// 书卡 memo 化：书多时 Bookshelf 任意 state 变化（公告轮播、拖拽高亮、缓存面板…）
// 不再连带所有卡片重渲染。前提是传给卡片的回调引用稳定（见 Bookshelf 内 useCallback）。
const BookCard = memo(function BookCard({
  book,
  percent,
  onOpen,
  onDelete,
  onCache,
  onSend,
  canSend,
  index,
  coverTick,
  variants,
  selecting,
  selected,
  onToggle,
  onEnterSelection,
  favorite,
  archived,
  onDetail,
  dragging,
  dragOver,
  onDragStart,
  onDragOver,
  onDrop,
  onDragEnd,
}) {
  const percentValue = Math.min(100, Math.max(0, percent || 0));
  const finished = percentValue >= 99.5;
  const coverTickValue = coverTick; // 批量封面就绪后重新求一次地址
  const coverSrc = useCachedCover(book, coverTickValue);

  // 封面本体
  const cover = (
    <button
      className={`book-cover${coverSrc ? ' has-art' : ''}`}
      style={coverStyle(book)}
      onClick={(e) => {
        e.stopPropagation();
        onOpen(book);
      }}
    >
      <span className="cover-spine" />
      {coverSrc && (
        <span className="cover-art">
          <img
            src={coverSrc}
            alt=""
            loading="lazy"
            draggable={false}
            onError={(e) => {
              e.currentTarget.parentElement?.classList.remove('ready');
            }}
          />
        </span>
      )}
      <span className="cover-frame" />
      <span className="cover-title">{book.name}</span>
      <span className="cover-shine" />
      {selecting && selected && (
        <span className="cover-check" role="img" aria-label="已选中">
          <IconCheck size={13} />
        </span>
      )}
      {book.kind === 'cloud' && (
        <span className="cover-cloud" title={`来自书源：${cleanSourceName(book.sourceName)}`}>
          <IconCloud size={12} />
          书源
        </span>
      )}
      {percentValue > 0 && (
        <span className={`cover-badge${finished ? ' finished' : ''}`}>
          {finished ? '已读完' : formatPercent(percentValue)}
        </span>
      )}
      {favorite && <span className="cover-favorite" title="已收藏"><IconHeart size={12} /></span>}
      {archived && <span className="cover-archived">已归档</span>}
    </button>
  );

  const menuItems = [];
  menuItems.push({ key: 'detail', label: '书籍详情', onSelect: () => onDetail(book) });
  // 多选入口：从单卡菜单进，默认选中当前这本（同安卓端）。
  menuItems.push({ key: 'select', label: '多选', onSelect: () => onEnterSelection(book) });
  if (canSend) menuItems.push({ key: 'send', label: '发送到手机', onSelect: () => onSend(book) });
  menuItems.push({ key: 'remove', label: '从书架移除', onSelect: () => onDelete(book) });

  return (
    <ContextMenuArea items={menuItems} ariaLabel="书籍操作">
      <motion.div
        className={`book-card glass-card${selecting && selected ? ' is-selected' : ''}${
          dragging ? ' is-dragging' : ''
        }${dragOver ? ' is-drag-over' : ''}`}
        variants={variants}
        custom={index}
        onClick={() => (selecting ? onToggle(book.id) : onOpen(book))}
        data-selectable={selecting ? 'true' : undefined}
        draggable={!selecting}
        onDragStart={onDragStart}
        onDragOver={onDragOver}
        onDrop={onDrop}
        onDragEnd={onDragEnd}
      >
        {cover}
        <div className="book-meta">
          <div className="book-meta-text">
            <div className="book-name" title={book.name}>
              {book.name}
            </div>
            <div className="book-sub">
              {book.kind === 'cloud' ? (
                cleanSourceName(book.sourceName) || '云端书源'
              ) : (
                <>
                  本地
                  <span className="dot">·</span>
                  {formatDate(book.addedAt)}
                </>
              )}
            </div>
          </div>
          <div className="book-actions">
            {!selecting && (
              <button
                className="icon-btn ghost book-delete"
                title="书籍详情"
                onClick={(e) => {
                  e.stopPropagation();
                  onDetail(book);
                }}
              >
                <IconInfo size={16} />
              </button>
            )}
            {!selecting && book.kind === 'cloud' && (
              <button
                className="icon-btn ghost book-delete"
                title="缓存管理（已下载的章节）"
                onClick={(e) => {
                  e.stopPropagation();
                  onCache(book);
                }}
              >
                <IconDatabase size={16} />
              </button>
            )}
            {!selecting && (
              <button
              className="icon-btn ghost danger book-delete"
              title="从书架移除"
              onClick={(e) => {
                e.stopPropagation();
                onDelete(book);
              }}
            >
              <IconTrash size={16} />
            </button>
            )}
          </div>
        </div>
        <div className="book-progress">
          <span style={{ width: `${percentValue}%` }} />
        </div>
      </motion.div>
    </ContextMenuArea>
  );
});

export default function Bookshelf({ onOpenBook, onOpenMarket, onOpenSettings, onOpenNotices, onOpenCommand }) {
  const kit = useMotionKit();
  // 级联节奏：苹果 18ms 紧凑，一列列亮起来刚好能看清
  const containerVariants = useMemo(() => {
    return kit.stagger(0.018, 0.05);
  }, [kit]);
  const books = useBooks();
  const devices = useDevices();
  const progress = useProgress();
  const sources = useSources();
  const { notices, seen } = useNotices();
  const hasUnreadNotices = useMemo(
    () => notices.some((item) => !seen.includes(item.id)),
    [notices, seen]
  );
  const {
    addBookFromText,
    addBookFromBinary,
    addBookFromPicker,
    removeBook,
    restoreBook,
    notify,
    devices: deviceActions,
  } = useAppActions();
  const [query, setQuery] = useState('');
  const [sort, setSort] = useState(() => {
    try {
      const saved = localStorage.getItem('folio:shelf-sort');
      return saved === 'added' || saved === 'name' || saved === 'progress' ? saved : 'recent';
    } catch {
      return 'recent';
    }
  });
  const [status, setStatus] = useState(() => {
    try {
      const saved = localStorage.getItem('folio:shelf-status');
      return ['unread', 'reading', 'finished'].includes(saved) ? saved : 'all';
    } catch {
      return 'all';
    }
  });
  const [density, setDensity] = useState(() => {
    try {
      return localStorage.getItem('folio:shelf-density') === 'compact' ? 'compact' : 'comfortable';
    } catch {
      return 'comfortable';
    }
  });
  const [viewMode, setViewMode] = useState(() => {
    try {
      const saved = localStorage.getItem('folio:shelf-view');
      return ['editorial', 'gallery', 'compact', 'shelf'].includes(saved) ? saved : 'editorial';
    } catch {
      return 'editorial';
    }
  });
  const [metaMap, setMetaMap] = useState(() => readLibraryMeta());
  const [manualOrder, setManualOrder] = useState(() => readShelfOrder());
  const [dragId, setDragId] = useState(null);
  const [dragOverId, setDragOverId] = useState(null);
  const [detailBook, setDetailBook] = useState(null);
  const [metaFilter, setMetaFilter] = useState('all');
  useEffect(() => {
    try {
      localStorage.setItem('folio:shelf-view', viewMode);
    } catch {
      /* 隐私模式下写不了，忽略 */
    }
  }, [viewMode]);
  useEffect(() => {
    try {
      localStorage.setItem('folio:shelf-sort', sort);
    } catch {
      /* 隐私模式下写不了，忽略 */
    }
  }, [sort]);
  useEffect(() => {
    try {
      localStorage.setItem('folio:shelf-status', status);
    } catch {
      /* 隐私模式下写不了，忽略 */
    }
  }, [status]);
  useEffect(() => {
    try {
      localStorage.setItem('folio:shelf-density', density);
    } catch {
      /* 隐私模式下写不了，忽略 */
    }
  }, [density]);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [selecting, setSelecting] = useState(false);
  const [selectedIds, setSelectedIds] = useState(() => new Set());
  const [pendingBatchRemove, setPendingBatchRemove] = useState(null);
  const [cacheBook, setCacheBook] = useState(null);
  const [cacheStats, setCacheStats] = useState(null);
  /** 打开缓存详情面板（引用稳定，BookCard memo 的前提之一）。 */
  const openCacheDialog = useCallback((book) => {
    setCacheStats(null);
    setCacheBook(book);
  }, []);
  const [dragging, setDragging] = useState(false);
  const [sourceOpen, setSourceOpen] = useState(false);
  const [logOpen, setLogOpen] = useState(false);
  const dragDepth = useRef(0);
  const searchRef = useRef(null);

  // 云端书封面：先批量把整架封面缓存到本地，再由每张卡各自取地址
  const coverTick = useCoverReadyTick();
  usePrimeShelfCovers(books);
  // 云端书缓存统计：打开弹窗时取一次，清理后再取一次
  useEffect(() => {
    if (!cacheBook) return undefined;
    let cancelled = false;
    const load = async () => {
      try {
        const stats = await dataApi.cloudCacheStats({
          sourceId: cacheBook.sourceId,
          bookUrl: cacheBook.bookUrl,
        });
        if (!cancelled) setCacheStats(stats);
      } catch {
        if (!cancelled) setCacheStats({ cached: 0, tocChapters: 0, tocFetchedAt: 0 });
      }
    };
    load();
    return () => {
      cancelled = true;
    };
  }, [cacheBook]);

  const percentOf = useCallback(
    (book) => {
      const p = progress[book.id];
      if (!p) return 0;
      if (typeof p.percent === 'number') return p.percent;
      return 0;
    },
    [progress]
  );

  /** 只有本地且带 40 位 contentHash 的书才能推给手机；云端书只能在线读。 */
  const canSendToDevice = useCallback(
    (book) => Boolean(book && book.kind !== 'cloud' && /^[0-9a-f]{40}$/i.test(String(book.contentHash || ''))),
    []
  );

  /** 发送前挑一台最靠谱的手机：先刷新列表，再选在线的、最近见过的。 */
  const pickTargetDevice = useCallback(async () => {
    const refreshed = await deviceActions.refresh();
    const list = refreshed?.ok && Array.isArray(refreshed.devices) ? refreshed.devices : devices;
    return (
      [...(Array.isArray(list) ? list : [])]
        .filter((item) => item && !item.lost)
        .sort(
          (a, b) =>
            Number(Boolean(b.online)) - Number(Boolean(a.online)) ||
            Number(b.lastSeenAt || 0) - Number(a.lastSeenAt || 0)
        )[0] || null
    );
  }, [deviceActions, devices]);

  const sendToDevice = useCallback(
    async (book) => {
      if (!canSendToDevice(book)) {
        notify('这本书没有可用的内容哈希，暂时不能发送到手机', 'error');
        return;
      }
      // 设备列表可能刚变化（手机刚连上/断开），发送前先拉一次最新值。
      const target = await pickTargetDevice();
      if (!target) {
        notify('还没有手机连接过，用手机 App 连一次就会出现', 'info');
        return;
      }
      const result = await deviceActions.enqueue({
        deviceId: target.id,
        type: 'push-book',
        payload: {
          hash: String(book.contentHash).toLowerCase(),
          title: book.name,
          size: Number(book.size) || 0,
        },
      });
      if (!result?.ok) {
        const message =
          result?.error === 'bad_hash'
            ? '这本书缺少有效的内容哈希，暂时不能发送'
            : result?.error === 'not_found'
              ? '目标手机记录已失效，请重新连接后再试'
              : '发送失败，请稍后再试';
        notify(message, 'error');
        return;
      }
      notify(
        result.duplicate
          ? `《${book.name}》已经在待执行队列里`
          : target.online
            ? `已发送到「${target.name}」`
            : '已加入待执行队列，手机连接后自动执行（7 天内有效）'
      );
    },
    [canSendToDevice, notify, pickTargetDevice]
  );


  const lastReading = useMemo(() => {
    let best = null;
    for (const book of books) {
      const p = progress[book.id];
      if (!p || !p.updatedAt) continue;
      if (!best || p.updatedAt > progress[best.id]?.updatedAt) best = book;
    }
    return best;
  }, [books, progress]);

  // 「继续阅读」大卡也需要封面：放在顶层调用，避免在 JSX 条件分支里用 hook
  const continueCoverSrc = useCachedCover(lastReading, coverTick);

  const matchedBooks = useMemo(() => {
    const needle = query.trim().toLowerCase();
    if (!needle) return books;
    return books.filter((b) =>
      [b.name, b.author]
        .filter(Boolean)
        .some((value) => String(value).toLowerCase().includes(needle))
    );
  }, [books, query]);
  const statusCounts = useMemo(() => {
    const counts = { all: matchedBooks.length, unread: 0, reading: 0, finished: 0 };
    for (const book of matchedBooks) {
      const pct = percentOf(book);
      if (pct >= 99.5) counts.finished += 1;
      else if (pct > 0) counts.reading += 1;
      else counts.unread += 1;
    }
    return counts;
  }, [matchedBooks, percentOf]);
  const statusOptions = useMemo(
    () => [
      { value: 'all', label: '全部', count: statusCounts.all },
      { value: 'unread', label: '未读', count: statusCounts.unread },
      { value: 'reading', label: '在读', count: statusCounts.reading },
      { value: 'finished', label: '读完', count: statusCounts.finished },
    ],
    [statusCounts]
  );
  const visibleBooks = useMemo(() => {
    const list = matchedBooks.filter((b) => {
      const meta = libraryMetaFor(metaMap, b.id);
      if (metaFilter === 'favorite' && !meta.favorite) return false;
      if (metaFilter === 'archived' && !meta.archived) return false;
      if (metaFilter === 'active' && meta.archived) return false;
      if (status === 'all') return true;
      const pct = percentOf(b);
      if (status === 'finished') return pct >= 99.5;
      if (status === 'reading') return pct > 0 && pct < 99.5;
      return pct <= 0;
    });
    const byRecent = (book) => progress[book.id]?.updatedAt || book.addedAt;
    if (sort === 'manual') {
      const rank = new Map(manualOrder.map((id, index) => [id, index]));
      return [...list].sort(
        (a, b) =>
          (rank.has(a.id) ? rank.get(a.id) : Number.MAX_SAFE_INTEGER) -
            (rank.has(b.id) ? rank.get(b.id) : Number.MAX_SAFE_INTEGER) ||
          byRecent(b) - byRecent(a)
      );
    }
    if (sort === 'recent') return [...list].sort((a, b) => byRecent(b) - byRecent(a));
    if (sort === 'added') return [...list].sort((a, b) => b.addedAt - a.addedAt);
    if (sort === 'progress') return [...list].sort((a, b) => percentOf(b) - percentOf(a));
    if (sort === 'author') return [...list].sort((a, b) => String(a.author || '').localeCompare(String(b.author || ''), 'zh-Hans-CN'));
    return [...list].sort((a, b) => a.name.localeCompare(b.name, 'zh-Hans-CN'));
  }, [matchedBooks, status, sort, progress, percentOf, metaMap, metaFilter, manualOrder]);

  const reorderBooks = useCallback(
    (sourceId, targetId) => {
      if (!sourceId || !targetId || sourceId === targetId) return;
      const ids = visibleBooks.map((book) => book.id);
      const from = ids.indexOf(sourceId);
      const to = ids.indexOf(targetId);
      if (from < 0 || to < 0) return;
      ids.splice(to, 0, ...ids.splice(from, 1));
      const rest = books.map((book) => book.id).filter((id) => !ids.includes(id));
      setManualOrder(writeShelfOrder([...ids, ...rest]));
      setSort('manual');
    },
    [books, visibleBooks]
  );

  const toggleFavorite = useCallback((id) => {
    setMetaMap((prev) => {
      const current = libraryMetaFor(prev, id);
      return writeLibraryMeta(id, { favorite: !current.favorite });
    });
  }, []);
  const toggleArchive = useCallback((id) => {
    setMetaMap((prev) => {
      const current = libraryMetaFor(prev, id);
      return writeLibraryMeta(id, { archived: !current.archived });
    });
  }, []);
  const changeTags = useCallback((id, value) => {
    const tags = String(value || '').split(/[,，]/).map((tag) => tag.trim()).filter(Boolean).slice(0, 8);
    setMetaMap(writeLibraryMeta(id, { tags }));
  }, []);
  const insights = useMemo(() => buildReadingInsights(books, progress), [books, progress]);

  /* ---------------- 多选（页面内局部状态，同安卓端约定不写盘） ---------------- */

  const toggleSelect = useCallback((id) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }, []);
  /** 从某本书进多选：默认选中当前这本（同安卓端）。 */
  const enterSelection = useCallback((book) => {
    setSelecting(true);
    setSelectedIds(book ? new Set([book.id]) : new Set());
  }, []);
  const exitSelection = useCallback(() => {
    setSelecting(false);
    setSelectedIds(new Set());
  }, []);
  const allSelected = visibleBooks.length > 0 && visibleBooks.every((b) => selectedIds.has(b.id));
  const toggleAll = useCallback(() => {
    setSelectedIds(allSelected ? new Set() : new Set(visibleBooks.map((b) => b.id)));
  }, [allSelected, visibleBooks]);
  const selectedCount = useMemo(
    () => visibleBooks.reduce((n, b) => n + (selectedIds.has(b.id) ? 1 : 0), 0),
    [visibleBooks, selectedIds]
  );
  const confirmBatchRemove = useCallback(() => {
    const targets = visibleBooks.filter((b) => selectedIds.has(b.id));
    if (!targets.length) {
      notify('先选几本再操作', 'info');
      return;
    }
    setPendingBatchRemove(targets);
  }, [notify, selectedIds, visibleBooks]);
  /** 多选批量发送：同一台手机按顺序入队，汇总一条结果。 */
  const sendSelected = useCallback(async () => {
    const targets = visibleBooks.filter((b) => selectedIds.has(b.id) && canSendToDevice(b));
    if (!targets.length) {
      notify('所选的书还没有可发送的本地正文，云端书只能在线读', 'error');
      return;
    }
    const target = await pickTargetDevice();
    if (!target) {
      notify('还没有手机连接过，用手机 App 连一次就会出现', 'info');
      return;
    }
    let sent = 0;
    let duplicate = 0;
    let failed = 0;
    for (const book of targets) {
      const result = await deviceActions.enqueue({
        deviceId: target.id,
        type: 'push-book',
        payload: {
          hash: String(book.contentHash).toLowerCase(),
          title: book.name,
          size: Number(book.size) || 0,
        },
      });
      if (!result?.ok) failed += 1;
      else {
        sent += 1;
        if (result.duplicate) duplicate += 1;
      }
    }
    exitSelection();
    const parts = ['已发送 ' + sent + ' 本到「' + target.name + '」'];
    if (duplicate) parts.push(duplicate + ' 本已在队列里');
    if (failed) parts.push(failed + ' 本失败');
    notify(parts.join('，'), failed ? 'error' : 'info', { duration: 4200 });
  }, [canSendToDevice, deviceActions, exitSelection, notify, pickTargetDevice, selectedIds, visibleBooks]);

  const importBooks = useCallback(
    async (files) => {
      const list = Array.from(files).filter(
        (f) => isProbablyTextFile(f.name) || isEbookFile(f.name) || f.type.startsWith('text/')
      );
      if (!list.length) {
        notify('请拖入 TXT / Markdown 或 EPUB / PDF 文件', 'error');
        return;
      }      let ok = 0;
      let failed = 0;
      for (let i = 0; i < list.length; i += 1) {
        const file = list[i];
        if (list.length > 1) {
          notify(`正在导入 ${i + 1} / ${list.length}：《${file.name}》`, 'info', { duration: 1600 });
        }
        try {
          const buffer = await file.arrayBuffer();
          // EPUB / PDF 按二进制落盘，阅读器自己解析；其余仍按文本解码
          const added = isEbookFile(file.name)
            ? await addBookFromBinary({ name: file.name, data: new Uint8Array(buffer) })
            : await addBookFromText({
                id: `${file.name}::${file.size}::${file.lastModified || 0}`,
                name: file.name.replace(/\.(txt|md|markdown|text)$/i, ''),
                content: decodeBuffer(buffer),
              });
          if (added) ok += 1;
          else failed += 1;
        } catch (err) {
          failed += 1;
          notify(`读取《${file.name}》失败：${err.message}`, 'error');
        }
      }
      if (list.length > 1) {
        notify(
          failed ? `导入完成：成功 ${ok} 本，失败 ${failed} 本` : `已导入 ${ok} 本，开始读吧`,
          failed ? 'error' : 'info',
          { duration: 3600 }
        );
      }
    },
    [addBookFromText, addBookFromBinary, notify]
  );

  const handleImport = useCallback(async () => {
    const book = await addBookFromPicker();
    if (book) onOpenBook?.(book);
  }, [addBookFromPicker, onOpenBook]);

  const handleSample = useCallback(async () => {
    const book = await addBookFromText({
      id: 'sample::山居手记',
      name: SAMPLE_BOOK_NAME,
      content: SAMPLE_BOOK_CONTENT,
    });
    if (book) onOpenBook?.(book);
  }, [addBookFromText, onOpenBook]);
  useEffect(() => {
    const onKey = (e) => {
      const tag = (e.target?.tagName || '').toLowerCase();
      if ((e.ctrlKey || e.metaKey) && (e.key === 'o' || e.key === 'O')) {
        e.preventDefault();
        handleImport();
        return;
      }
      if (tag === 'input' || tag === 'textarea') {
        if (e.key === 'Escape') searchRef.current?.blur();
        return;
      }
      // 多选时 Esc 只退出多选，不落到搜索聚焦（同安卓端返回键只退多选）。
      if (selecting && e.key === 'Escape') {
        e.preventDefault();
        exitSelection();
        return;
      }
      if (e.key === '/' && document.activeElement !== searchRef.current) {
        e.preventDefault();
        searchRef.current?.focus();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [exitSelection, handleImport, selecting]);

  // Drag & drop import
  useEffect(() => {
    const onDragEnter = (e) => {
      if (!e.dataTransfer?.types?.includes('Files')) return;
      dragDepth.current += 1;
      setDragging(true);
    };
    const onDragOver = (e) => {
      if (e.dataTransfer?.types?.includes('Files')) e.preventDefault();
    };
    const onDragLeave = () => {
      dragDepth.current = Math.max(0, dragDepth.current - 1);
      if (dragDepth.current === 0) setDragging(false);
    };
    const onDrop = (e) => {
      e.preventDefault();
      dragDepth.current = 0;
      setDragging(false);
      if (e.dataTransfer?.files?.length) importBooks(e.dataTransfer.files);
    };
    window.addEventListener('dragenter', onDragEnter);
    window.addEventListener('dragover', onDragOver);
    window.addEventListener('dragleave', onDragLeave);
    window.addEventListener('drop', onDrop);
    return () => {
      window.removeEventListener('dragenter', onDragEnter);
      window.removeEventListener('dragover', onDragOver);
      window.removeEventListener('dragleave', onDragLeave);
      window.removeEventListener('drop', onDrop);
    };
  }, [importBooks]);

  const lastPercent = lastReading ? percentOf(lastReading) : 0;
  const lastChapter = (lastReading && progress[lastReading.id]?.chapterTitle) || '';
  const finishedCount = books.filter((b) => percentOf(b) >= 99.5).length;
  const averagePercent = books.length
    ? Math.round(books.reduce((sum, b) => sum + percentOf(b), 0) / books.length)
    : 0;

  return (
    <div className="shelf">
      <motion.header
        className="shelf-topbar"
        initial={{ opacity: 0, y: -14 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.55, ease: [0.22, 1, 0.36, 1] }}
      >
        <LiquidGlass className="brand-glass" radius={999}>
          <div className="brand">
            <span className="brand-mark">
              <IconBook size={18} />
            </span>
            <div className="brand-text">
              <span className="brand-name">Folio</span>
            </div>
          </div>
        </LiquidGlass>

        {selecting ? (
          <div className="select-bar">
            <span className="select-count">已选 {selectedCount} 本</span>
            <button type="button" className="select-action" onClick={exitSelection}>
              取消
            </button>
            <button type="button" className="select-action" onClick={toggleAll}>
              {allSelected ? '反选' : '全选'}
            </button>
            <button type="button" className="select-action" onClick={exitSelection}>
              完成
            </button>
          </div>
        ) : (
          <div className="shelf-topbar-meta">
            <span>{books.length} 本藏书</span>
            <span className="dot">·</span>
            <span>平均进度 {formatPercent(averagePercent)}</span>
          </div>
        )}
      </motion.header>

      <div className="shelf-body">
        <AnimatePresence>
          {lastReading && (
            <motion.section
              className="continue-card glass-card"
              initial={{ opacity: 0, y: 12 }}
              animate={{ opacity: 1, y: 0, transition: { ...kit.spring.card, delay: 0.04 } }}
              exit={{ opacity: 0, y: -8, transition: { duration: kit.dur.fast, ease: kit.ease } }}
              onClick={() => onOpenBook?.(lastReading)}
              role="button"
              tabIndex={0}
              onKeyDown={(e) => e.key === 'Enter' && onOpenBook?.(lastReading)}
              style={{
                ...coverStyle(lastReading),
                ...(continueCoverSrc ? { '--hero-cover': `url("${continueCoverSrc}")` } : {}),
              }}
            >
              <span className="continue-watermark" aria-hidden="true">
                {lastReading.name.slice(0, 1)}
              </span>
              <div className={`continue-cover${continueCoverSrc ? ' has-art' : ''}`}>
                {continueCoverSrc && (
                  <span className="cover-art">
                    <img src={continueCoverSrc} alt="" draggable={false} />
                  </span>
                )}
                <span className="continue-cover-glow" />
                <span className="continue-cover-title">{lastReading.name}</span>
              </div>
              <div className="continue-info">
                <span className="continue-eyebrow">继续阅读</span>
                <h2 className="continue-title">{lastReading.name}</h2>
                <div className="continue-progress">
                  <div className="continue-bar">
                    <motion.span
                      initial={{ width: 0 }}
                      animate={{ width: `${lastPercent}%` }}
                      transition={{ duration: 0.72, delay: 0.18, ease: kit.ease }}
                    />
                  </div>
                  <span className="continue-percent">{formatPercent(lastPercent)}</span>
                </div>
                <span className="continue-hint">
                  {lastChapter ? (
                    <>
                      <span className="continue-chapter" title={lastChapter}>
                        读到 {lastChapter}
                      </span>
                      <span className="dot">·</span>
                    </>
                  ) : null}
                  上次阅读 {formatDate(progress[lastReading.id]?.updatedAt)}
                  <span className="continue-cta">接着读 →</span>
                </span>
              </div>
            </motion.section>
          )}
        </AnimatePresence>

        {books.length > 0 && <ReadingInsights insights={insights} />}

        <div className="shelf-section-head">
          <h1 className="shelf-title">
            我的书架
            <span className="shelf-count">{books.length}</span>
          </h1>
          {finishedCount > 0 ? (
            <span className="shelf-stat">已读完 {finishedCount} 本</span>
          ) : null}
        </div>

        {books.length > 0 && (
          <div className="shelf-toolbar">
          <div className="shelf-categories" aria-label="书籍分类">
            {[
              { value: 'all', label: '全部' },
              { value: 'favorite', label: '收藏' },
              { value: 'active', label: '在架' },
              { value: 'archived', label: '归档' },
            ].map((item) => (
              <button
                key={item.value}
                type="button"
                className={`shelf-view-btn${metaFilter === item.value ? ' active' : ''}`}
                onClick={() => setMetaFilter(item.value)}
              >
                {item.label}
              </button>
            ))}
          </div>
          <div className="shelf-filters" role="tablist" aria-label="按阅读状态筛选">
            {statusOptions.map((option) => (
              <button
                key={option.value}
                type="button"
                role="tab"
                aria-selected={status === option.value}
                className={`shelf-filter${status === option.value ? ' active' : ''}`}
                onClick={() => setStatus(option.value)}
              >
                {option.label}
                <span className="shelf-filter-count">{option.count}</span>
              </button>
            ))}
          </div>
          <button
            type="button"
            className="shelf-density"
            onClick={() => setDensity((value) => (value === 'compact' ? 'comfortable' : 'compact'))}
            title={density === 'compact' ? '切换到宽松布局' : '切换到紧凑布局'}
            aria-pressed={density === 'compact'}
          >
            {density === 'compact' ? '宽松视图' : '紧凑视图'}
          </button>
          <div className="shelf-view-switch" role="group" aria-label="书架视图">
            {[
              { value: 'editorial', label: '编辑' },
              { value: 'gallery', label: '画廊' },
              { value: 'compact', label: '紧凑' },
              { value: 'shelf', label: '书架' },
            ].map((item) => (
              <button
                key={item.value}
                type="button"
                className={`shelf-view-btn${viewMode === item.value ? ' active' : ''}`}
                onClick={() => setViewMode(item.value)}
                aria-pressed={viewMode === item.value}
              >
                {item.label}
              </button>
            ))}
          </div>
          </div>
        )}

        {books.length === 0 ? (
          <motion.div
            className="empty-shelf"
            initial={{ opacity: 0, scale: 0.97 }}
            animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 0.5, delay: 0.1 }}
          >
            <div className="empty-illustration">
              <span className="empty-book b1" />
              <span className="empty-book b2" />
              <span className="empty-book b3" />
              <span className="empty-glow" />
              <span className="mascot" role="img" aria-label="鲸鱼娘">🐳</span>
              <span className="mascot-bubble">来读点有趣的东西吧～</span>
            </div>
            <h2>书架空着，正好放一本新书</h2>
            <p>导入 TXT / Markdown / EPUB / PDF，或把文件直接拖进窗口。也可以先读一篇内置的示例，看看沉浸阅读是什么感觉。</p>
            <div className="empty-actions">
              <button className="btn primary" onClick={handleImport}>
                <IconPlus size={17} />
                导入第一本书
              </button>
              <button className="btn ghost" onClick={handleSample}>
                <IconSparkle size={16} />
                读示例《山居手记》
              </button>
              <button className="btn ghost" onClick={() => onOpenMarket?.()}>
                <IconGrid size={16} />
                去书籍市场找书
              </button>
            </div>
          </motion.div>
        ) : visibleBooks.length === 0 ? (
          <div className="empty-search">
            <IconGrid size={22} />
            {query ? (
              <p>没有匹配「{query}」的书名或作者</p>
            ) : (
              <p>{status === 'unread' ? '没有未读的书' : status === 'reading' ? '没有在读的书' : '还没有读完的书'}</p>
            )}
            <button
              className="btn ghost"
              onClick={() => {
                setQuery('');
                setStatus('all');
              }}
            >
              {query ? '清除搜索' : '查看全部'}
            </button>
          </div>
        ) : (
          <motion.div
            className={`book-grid view-${viewMode}${density === 'compact' ? ' compact' : ''}`}
            variants={containerVariants}
            initial="hidden"
            animate="show"
          >
            <AnimatePresence mode="popLayout">
              {visibleBooks.map((book, i) => (
                <BookCard
                  key={book.id}
                  book={book}
                  index={i}
                  coverTick={coverTick}
                  variants={kit.rise}
                  percent={percentOf(book)}
                  onOpen={onOpenBook}
                  selecting={selecting}
                  selected={selectedIds.has(book.id)}
                  onToggle={toggleSelect}
                  onEnterSelection={enterSelection}
                  onDelete={setPendingDelete}
                  onSend={sendToDevice}
                  canSend={canSendToDevice(book)}
                  onCache={openCacheDialog}
                  favorite={libraryMetaFor(metaMap, book.id).favorite}
                  archived={libraryMetaFor(metaMap, book.id).archived}
                  onDetail={setDetailBook}
                  dragging={dragId === book.id}
                  dragOver={dragOverId === book.id}
                  onDragStart={(e) => {
                    e.dataTransfer.effectAllowed = 'move';
                    setDragId(book.id);
                  }}
                  onDragOver={(e) => {
                    e.preventDefault();
                    if (dragId && dragId !== book.id) setDragOverId(book.id);
                  }}
                  onDrop={(e) => {
                    e.preventDefault();
                    reorderBooks(dragId, book.id);
                    setDragId(null);
                    setDragOverId(null);
                  }}
                  onDragEnd={() => {
                    setDragId(null);
                    setDragOverId(null);
                  }}
                />
              ))}
            </AnimatePresence>
          </motion.div>
        )}
      </div>

      <motion.div
        className="shelf-dock"
        initial={{ opacity: 0, y: 26 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ ...kit.spring.panel, delay: 0.15 }}
      >
        <LiquidGlass className="dock-glass" radius={999}>
          {selecting ? (
            <div className="dock-inner select-inner">
              <button
                type="button"
                className="select-go"
                disabled={!selectedCount}
                onClick={sendSelected}
                title="把所选的本地书发送到手机"
              >
                <IconShare size={16} />
                <span>发送到手机</span>
              </button>
              <span className="dock-sep" aria-hidden="true" />
              <button
                type="button"
                className="select-go danger"
                disabled={!selectedCount}
                onClick={confirmBatchRemove}
                title="把所选的书移出书架（可撤销）"
              >
                <IconTrash size={16} />
                <span>移出书架</span>
              </button>
            </div>
          ) : (
            <div className="dock-inner">
            <label className="search" title="搜索书名或作者（/）">
              <IconSearch size={16} />
              <input
                ref={searchRef}
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="搜索书名 / 作者"
                spellCheck={false}
              />
              {query && (
                <button className="search-clear" onClick={() => setQuery('')} title="清除">
                  <IconX size={14} />
                </button>
              )}
            </label>

            <span className="dock-sep" aria-hidden="true" />

            <Segmented
              ariaLabel="排序方式"
              options={[
                { value: 'recent', label: '最近阅读' },
                { value: 'added', label: '添加时间' },
                { value: 'progress', label: '进度' },
                { value: 'author', label: '作者' },
                { value: 'name', label: '书名' },
                { value: 'manual', label: '自定义' },
              ]}
              value={sort}
              onChange={setSort}
            />

            <span className="dock-sep" aria-hidden="true" />

            <button className="dock-btn" onClick={() => setSourceOpen(true)} title="书源">
              <IconCloud size={16} />
              <span>书源</span>
              {sources.length > 0 && <span className="tool-count">{sources.length}</span>}
            </button>

            <button
              className="dock-btn"
              onClick={() => onOpenMarket?.()}
              title="打开书籍市场，在所有书源里搜书"
            >
              <IconGrid size={16} />
              <span>书籍市场</span>
            </button>

            <button
              className="dock-btn dock-btn-primary"
              onClick={handleImport}
              title="导入（拖拽文件到窗口也可以）"
            >
              <IconPlus size={16} />
              <span>导入</span>
            </button>

            <span className="dock-sep" aria-hidden="true" />

            <button
              className="dock-icon-btn"
              onClick={() => setLogOpen(true)}
              title="运行日志（排错用）"
              aria-label="运行日志"
            >
              <IconTerminal size={16} />
            </button>

            <button
              className="dock-icon-btn"
              onClick={() => onOpenCommand?.()}
              title="命令面板（Ctrl + K）"
              aria-label="命令面板"
            >
              <IconCommand size={16} />
            </button>

            <button
              className="dock-icon-btn dock-icon-bell"
              onClick={() => onOpenNotices?.()}
              title={hasUnreadNotices ? '公告（有未读）' : '公告'}
              aria-label="公告"
            >
              <IconBell size={16} />
              {hasUnreadNotices && <span className="dock-unread-dot" aria-hidden="true" />}
            </button>

            <button
              className="dock-icon-btn"
              onClick={() => onOpenSettings?.()}
              title="打开设置"
              aria-label="设置"
            >
             <IconSettings size={16} />
           </button>
         </div>
          )}
       </LiquidGlass>
      </motion.div>

      <AnimatePresence>
        {dragging && (
          <motion.div
            className="drop-overlay"
            variants={kit.backdrop}
            initial="initial"
            animate="animate"
            exit="exit"
          >
            <motion.div
              className="drop-box"
              initial={{ scale: 0.94, y: 10 }}
              animate={{ scale: 1, y: 0 }}
              exit={{ scale: 0.97 }}
              transition={kit.spring.surface}
            >
              <IconPlus size={26} />
              <p>松开即可导入到书架</p>
              <span>支持 TXT / Markdown / EPUB / PDF</span>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      <SourcePanel open={sourceOpen} onClose={() => setSourceOpen(false)} />

      <LogPanel open={logOpen} onClose={() => setLogOpen(false)} />

      <BookDetail
        key={detailBook?.id || 'closed'}
        book={detailBook}
        percent={detailBook ? percentOf(detailBook) : 0}
        meta={libraryMetaFor(metaMap, detailBook?.id)}
        totalSeconds={detailBook ? progress[detailBook.id]?.totalSeconds || 0 : 0}
        onClose={() => setDetailBook(null)}
        onOpen={onOpenBook}
        onToggleFavorite={toggleFavorite}
        onToggleArchive={toggleArchive}
        onChangeTags={changeTags}
        onDelete={setPendingDelete}
      />

      <AnimatePresence>
        {cacheBook && (
          <motion.div
            className="modal-backdrop"
            variants={kit.backdrop}
            initial="initial"
            animate="animate"
            exit="exit"
            onClick={() => setCacheBook(null)}
          >
            <motion.div
              className="modal"
              variants={kit.modal}
              initial="initial"
              animate="animate"
              exit="exit"
              onClick={(e) => e.stopPropagation()}
            >
              <h3>
                <IconDatabase size={17} /> 缓存管理
              </h3>
              <p>《{cacheBook.name}》· {cacheBook.sourceName || '书源'}</p>
              <div className="cache-stats">
                {!cacheStats ? (
                  <span className="cache-stats-row">正在统计…</span>
                ) : (
                  <>
                    <span className="cache-stats-row">
                      已缓存章节
                      <b>
                        {cacheStats.cached}
                        {cacheStats.tocChapters ? ` / 共 ${cacheStats.tocChapters} 章` : ''}
                      </b>
                    </span>
                    <span className="cache-stats-row">
                      目录抓取于
                      <b>{cacheStats.tocFetchedAt ? formatDate(cacheStats.tocFetchedAt) : '未缓存'}</b>
                    </span>
                    <span className="cache-stats-note">
                      缓存让重读秒开、离线可读；清理后阅读会重新向源站取章。
                    </span>
                  </>
                )}
              </div>
              <div className="modal-actions">
                <button className="btn ghost" onClick={() => setCacheBook(null)}>
                  关闭
                </button>
                <button
                  className="btn danger"
                  disabled={!cacheStats || !cacheStats.cached}
                  onClick={async () => {
                    await dataApi.clearCloudCache({
                      sourceId: cacheBook.sourceId,
                      bookUrl: cacheBook.bookUrl,
                    });
                    notify(`已清理《${cacheBook.name}》的章节缓存`);
                    const stats = await dataApi.cloudCacheStats({
                      sourceId: cacheBook.sourceId,
                      bookUrl: cacheBook.bookUrl,
                    });
                    setCacheStats(stats);
                  }}
                >
                  <IconTrash size={16} />
                  清理缓存
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {pendingBatchRemove && (
          <motion.div
            className="modal-backdrop"
            variants={kit.backdrop}
            initial="initial"
            animate="animate"
            exit="exit"
            onClick={() => setPendingBatchRemove(null)}
          >
            <motion.div
              className="modal"
              variants={kit.modal}
              initial="initial"
              animate="animate"
              exit="exit"
              onClick={(e) => e.stopPropagation()}
            >
              <h3>移出 {pendingBatchRemove.length} 本？</h3>
              <p>
                所选的书会从书架移除，阅读进度一起清掉；云端章节缓存保留在本地。
                移除后 10 秒内每本书的提示条都可以单独撤销。
              </p>
              <div className="modal-actions">
                <button className="btn ghost" onClick={() => setPendingBatchRemove(null)}>
                  取消
                </button>
                <button
                  className="btn danger"
                  onClick={() => {
                    const targets = pendingBatchRemove;
                    setPendingBatchRemove(null);
                    exitSelection();
                    notify('已移除 ' + targets.length + ' 本', 'info', {
                      duration: 6000,
                      action: {
                        label: '撤销全部',
                        onClick: () => {
                          targets.forEach((t) => {
                            restoreBook(t, progress[t.id] || null);
                          });
                          notify('已把 ' + targets.length + ' 本放回书架');
                        },
                      },
                    });
                    targets.forEach((t) => {
                      removeBook(t.id);
                    });
                  }}
                >
                  <IconTrash size={16} />
                  移出
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {pendingDelete && (
          <motion.div
            className="modal-backdrop"
            variants={kit.backdrop}
            initial="initial"
            animate="animate"
            exit="exit"
            onClick={() => setPendingDelete(null)}
          >
            <motion.div
              className="modal"
              variants={kit.modal}
              initial="initial"
              animate="animate"
              exit="exit"
              onClick={(e) => e.stopPropagation()}
            >
              <h3>移出书架？</h3>
              <p>
                《{pendingDelete.name}》会从书架移除，阅读进度一起清掉；云端章节缓存保留在本地。
                移除后可以在提示条里点「撤销」找回。
              </p>
              <div className="modal-actions">
                <button className="btn ghost" onClick={() => setPendingDelete(null)}>
                  取消
                </button>
                <button
                  className="btn danger"                  onClick={() => {
                    const target = pendingDelete;
                    const savedProgress = progress[target.id] || null;
                    removeBook(target.id);
                    setPendingDelete(null);
                    notify(`已移除《${target.name}》`, 'info', {
                      duration: 6000,
                      action: {
                        label: '撤销',
                        onClick: () => {
                          restoreBook(target, savedProgress);
                          notify(`已把《${target.name}》放回书架`);
                        },
                      },
                    });
                  }}
                >
                  <IconTrash size={16} />
                  移除
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
