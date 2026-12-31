import { describe, expect, it } from 'vitest';
import {
  clampPage,
  columnCountForWidth,
  createRangeCache,
  fitPdfPage,
  nearbyPages,
  pdfOutputScale,
  pdfPageCacheKey,
  pdfPercent,
} from '../src/utils/documentPage.js';

describe('clampPage', () => {
  it('把页码收进 1..总页数', () => {
    expect(clampPage(0, 10)).toBe(1);
    expect(clampPage(3, 10)).toBe(3);
    expect(clampPage(99, 10)).toBe(10);
  });

  it('总页数未知时至少回到第 1 页', () => {
    expect(clampPage(-4, 0)).toBe(1);
  });
});

describe('pdfPercent', () => {
  it('首页 0%，末页 100%', () => {
    expect(pdfPercent(1, 5)).toBe(0);
    expect(pdfPercent(5, 5)).toBe(100);
    expect(pdfPercent(3, 5)).toBe(50);
  });

  it('单页文档视为读完', () => {
    expect(pdfPercent(1, 1)).toBe(100);
  });
});

describe('columnCountForWidth', () => {
  it('宽屏双栏，窄屏单栏', () => {
    expect(columnCountForWidth(1280)).toBe(2);
    expect(columnCountForWidth(900)).toBe(1);
  });
});

describe('fitPdfPage', () => {
  it('按舞台可用区域等比缩小', () => {
    const fit = fitPdfPage(1000, 2000, 564, 1032);
    expect(fit.scale).toBeCloseTo(0.5, 5);
    expect(fit.cssWidth).toBeCloseTo(500, 5);
    expect(fit.cssHeight).toBeCloseTo(1000, 5);
  });
});

describe('pdfOutputScale', () => {
  it('普通页面跟随设备像素比', () => {
    expect(pdfOutputScale(2, 800, 1000)).toBe(2);
  });

  it('超大页降低倍率，避免画布面积失控', () => {
    expect(pdfOutputScale(3, 4000, 4000, 4_000_000)).toBeLessThan(1.1);
  });
});

describe('pdfPageCacheKey', () => {
  it('页码或舞台尺寸变化会换键', () => {
    const a = pdfPageCacheKey({ page: 2, stageWidth: 800, stageHeight: 900, scale: 2 });
    const b = pdfPageCacheKey({ page: 3, stageWidth: 800, stageHeight: 900, scale: 2 });
    const c = pdfPageCacheKey({ page: 2, stageWidth: 640, stageHeight: 900, scale: 2 });
    expect(a).not.toBe(b);
    expect(a).not.toBe(c);
  });
});

describe('nearbyPages', () => {
  it('只保留当前页和相邻页', () => {
    expect(nearbyPages(1, 5)).toEqual([1, 2]);
    expect(nearbyPages(3, 5)).toEqual([2, 3, 4]);
    expect(nearbyPages(5, 5)).toEqual([4, 5]);
  });
});

describe('createRangeCache', () => {
  it('同一区间第二次不再走底层读取', async () => {
    let calls = 0;
    const read = createRangeCache(async (offset, length) => {
      calls += 1;
      return new Uint8Array([offset, length]).buffer;
    });
    const first = await read(10, 2);
    const second = await read(10, 2);
    expect(calls).toBe(1);
    expect(new Uint8Array(second)).toEqual(new Uint8Array(first));
  });

  it('超出容量后丢掉最久未用的区间', async () => {
    const seen = [];
    const read = createRangeCache(async (offset) => {
      seen.push(offset);
      return new ArrayBuffer(8);
    }, { maxBytes: 16 });
    await read(1, 8);
    await read(2, 8);
    await read(3, 8);
    await read(1, 8);
    expect(seen).toEqual([1, 2, 3, 1]);
  });
});
