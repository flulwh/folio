import { useCallback, useEffect, useState } from 'react';

/**
 * 漫画长条页的 IO 窗口：只给「当前视口 ± margin 页」的 <img> 挂 src，
 * 离屏页收回 src 让浏览器释放解码位图与协议流。
 * 页面 div 常驻（保滚动高度与续读定位），只有 img 的 src 进出窗口。
 */
export default function useComicWindow({ containerRef, total, margin = 2 }) {
  const [active, setActive] = useState(() => new Set());

  const apply = useCallback((i, visible) => {
    setActive((prev) => {
      const has = prev.has(i);
      if (visible === has) return prev;
      const next = new Set(prev);
      if (visible) next.add(i);
      else next.delete(i);
      return next;
    });
  }, []);

  useEffect(() => {
    const root = containerRef.current;
    if (!root || !total) {
      setActive(new Set());
      return;
    }
    // 章节切换（total 变化）时先清掉旧章节的窗口，等 IO 重新算出可见页
    setActive(new Set());
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          const i = Number(entry.target.dataset.page);
          if (Number.isFinite(i)) apply(i, entry.isIntersecting);
        }
      },
      { root, rootMargin: `${margin * 100}% 0px`, threshold: 0 },
    );
    const nodes = root.querySelectorAll('.comic-page[data-page]');
    nodes.forEach((node) => observer.observe(node));
    return () => {
      observer.disconnect();
    };
  }, [containerRef, total, margin, apply]);

  return active;
}
