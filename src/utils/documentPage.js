/** EPUB / PDF 阅读器的页码、百分比、画布尺寸与分段读取缓存。进度字段仍沿用旧口径。 */

export function clampPage(page, pageCount) {
  const count = Math.max(0, Math.floor(Number(pageCount) || 0));
  const n = Math.floor(Number(page) || 1);
  if (count <= 0) return Math.max(1, n);
  return Math.min(count, Math.max(1, n));
}

/** PDF 进度：第 1 页 0%，最后一页 100%。单页文档按已打开计 100%。 */
export function pdfPercent(page, pageCount) {
  const count = Math.max(0, Math.floor(Number(pageCount) || 0));
  if (count <= 0) return 0;
  if (count === 1) return 100;
  const n = clampPage(page, count);
  return Math.min(100, ((n - 1) / (count - 1)) * 100);
}

/** 宽屏才开双栏，窄屏保持单栏，避免两栏挤成细条。 */
export function columnCountForWidth(width) {
  return Number(width) > 1080 ? 2 : 1;
}

/** 把一页 PDF 等比放进舞台，留出边距。 */
export function fitPdfPage(pageWidth, pageHeight, stageWidth, stageHeight, padX = 64, padY = 32) {
  const width = Math.max(1, Number(pageWidth) || 1);
  const height = Math.max(1, Number(pageHeight) || 1);
  const availW = Math.max(240, (Number(stageWidth) || 900) - padX);
  const availH = Math.max(240, (Number(stageHeight) || 900) - padY);
  const scale = Math.max(0.15, Math.min(availW / width, availH / height));
  return {
    scale,
    cssWidth: width * scale,
    cssHeight: height * scale,
  };
}

/**
 * 画布倍率：优先跟设备像素比，保证文字边缘清楚；
 * 面积超过上限时降低倍率，避免大页把内存顶满。倍率不低于 1，保证 CSS 像素仍是 1:1。
 */
export function pdfOutputScale(devicePixelRatio, cssWidth, cssHeight, maxPixels = 16_777_216) {
  const dpr = Math.min(3, Math.max(1, Number(devicePixelRatio) || 1));
  const area = Math.max(1, Number(cssWidth) || 1) * Math.max(1, Number(cssHeight) || 1);
  const maxScale = Math.sqrt(Math.max(1, maxPixels) / area);
  return Math.min(dpr, Math.max(1, maxScale));
}

export function pdfPageCacheKey({ page, stageWidth, stageHeight, scale }) {
  return `${page}|${Math.round(stageWidth)}|${Math.round(stageHeight)}|${Number(scale).toFixed(3)}`;
}

export function nearbyPages(page, pageCount, radius = 1) {
  const count = Math.max(0, Math.floor(Number(pageCount) || 0));
  const current = clampPage(page, count || 1);
  const out = [];
  for (let n = current - radius; n <= current + radius; n += 1) {
    if (n >= 1 && n <= count) out.push(n);
  }
  return out;
}

/**
 * 分段读取的小缓存：EPUB 中央目录和 PDF 相邻页会反复要同一段字节。
 * 只缓存精确命中的区间，总容量有上限，超出后丢掉最久未用的一段。
 */
export function createRangeCache(loader, { maxBytes = 6 * 1024 * 1024 } = {}) {
  const store = new Map();
  let used = 0;

  const remember = (key, buf) => {
    if (store.has(key)) {
      used -= store.get(key).byteLength;
      store.delete(key);
    }
    store.set(key, buf);
    used += buf.byteLength;
    while (used > maxBytes && store.size > 1) {
      const oldest = store.keys().next().value;
      used -= store.get(oldest).byteLength;
      store.delete(oldest);
    }
  };

  return async (offset, length) => {
    const key = `${offset}:${length}`;
    const hit = store.get(key);
    if (hit) {
      remember(key, hit);
      return hit.slice(0);
    }
    const raw = await loader(offset, length);
    const buf = raw instanceof ArrayBuffer
      ? raw.slice(0)
      : raw.buffer.slice(raw.byteOffset, raw.byteOffset + raw.byteLength);
    remember(key, buf);
    return buf.slice(0);
  };
}
