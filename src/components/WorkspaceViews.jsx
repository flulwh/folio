import React, { useMemo } from 'react';
import { motion } from 'motion/react';
import { motionKitFor } from '../design/motion.js';
import { useBooks, useMarks, useProgress } from '../store/AppStore.jsx';
import { buildReadingInsights, libraryMetaFor, readLibraryMeta } from '../utils/insights.js';
import { formatDate, formatPercent, formatReadingDuration } from '../utils/format.js';
import BookCover from './BookCover.jsx';
import ReadingInsights from './ReadingInsights.jsx';
import { IconBookmark, IconHighlight, IconNote, IconPlay } from './Icons.jsx';

const sectionIn = { initial: { opacity: 0, y: 12 }, animate: { opacity: 1, y: 0 } };

function useLibrary() {
  const books = useBooks();
  const progress = useProgress();
  const metaMap = useMemo(() => readLibraryMeta(), []);
  const percentOf = (book) => Math.max(0, Math.min(100, Number(progress[book.id]?.percent) || 0));
  return { books, progress, metaMap, percentOf };
}

export function CollectionsView({ onNavigate }) {
  const { books, metaMap, percentOf } = useLibrary();
  const kit = motionKitFor();
  const buckets = useMemo(() => {
    const map = new Map();
    for (const book of books) {
      const meta = libraryMetaFor(metaMap, book.id);
      if (meta.favorite) push(map, '收藏', book);
      if (meta.archived) push(map, '归档', book);
      for (const tag of meta.tags || []) push(map, tag, book);
    }
    return [...map.entries()].sort((a, b) => b[1].length - a[1].length);
  }, [books, metaMap]);
  return (
    <div className="folio-view">
      <div className="folio-view-head">
        <span className="home-eyebrow">COLLECTIONS</span>
        <h1>合集</h1>
        <p>按收藏、归档与标签整理你的书架。所有整理只写在本地。</p>
      </div>
      {buckets.length ? (
        <div className="collection-grid">
          {buckets.map(([name, items], i) => (
            <motion.button
              key={name}
              className="collection-tile"
              {...sectionIn}
              transition={{ duration: kit.dur.base, delay: i * 0.04, ease: kit.ease }}
              onClick={() => onNavigate('library')}
            >
              <span className="collection-stack">
                {items.slice(0, 3).map((book) => (
                  <span className="collection-mini-cover" key={book.id}>
                    <BookCover book={book} percent={percentOf(book)} />
                  </span>
                ))}
              </span>
              <strong>{name}</strong>
              <span>{items.length} 本</span>
            </motion.button>
          ))}
        </div>
      ) : (
        <div className="folio-empty">还没有合集。去书库里收藏或给书加标签吧。</div>
      )}
    </div>
  );
}

function push(map, key, book) {
  if (!map.has(key)) map.set(key, []);
  if (!map.get(key).includes(book)) map.get(key).push(book);
}

export function ReadingView({ onOpenBook, onNavigate }) {
  const { books, progress, percentOf } = useLibrary();
  const active = books
    .filter((b) => percentOf(b) > 0 && percentOf(b) < 99.5)
    .sort((a, b) => (progress[b.id]?.updatedAt || 0) - (progress[a.id]?.updatedAt || 0));
  return (
    <div className="folio-view">
      <div className="folio-view-head">
        <span className="home-eyebrow">READING</span>
        <h1>正在读</h1>
        <p>{active.length ? `有 ${active.length} 本书正在陪你。` : '此刻没有正在读的书。'}</p>
      </div>
      {active.length ? (
        <div className="reading-list">
          {active.map((book) => (
            <button className="reading-row" key={book.id} onClick={() => onOpenBook(book)}>
              <BookCover book={book} percent={percentOf(book)} />
              <span className="reading-row-info">
                <strong>{book.name}</strong>
                <span>{progress[book.id]?.chapterTitle || '继续上次的章节'}</span>
                <span className="reading-row-track"><span style={{ width: percentOf(book) + '%' }} /></span>
              </span>
              <span className="reading-row-percent">{formatPercent(percentOf(book))}</span>
              <IconPlay size={16} />
            </button>
          ))}
        </div>
      ) : (
        <button className="folio-empty" onClick={() => onNavigate('library')}>去书库挑一本书 →</button>
      )}
    </div>
  );
}

export function HighlightsView({ onOpenBook }) {
  const marks = useMarks();
  const books = useBooks();
  const kit = motionKitFor();
  const nameOf = (id) => books.find((b) => b.id === id)?.name || '未知书籍';
  const entries = Object.entries(marks || {}).flatMap(([bookId, list]) =>
    (Array.isArray(list) ? list : []).map((mark) => ({ ...mark, bookId, bookName: nameOf(bookId) }))
  ).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0));
  return (
    <div className="folio-view">
      <div className="folio-view-head">
        <span className="home-eyebrow">HIGHLIGHTS</span>
        <h1>标记</h1>
        <p>书签、划线与笔记都留在这里。</p>
      </div>
      {entries.length ? (
        <div className="mark-list">
          {entries.map((mark, i) => (
            <motion.button
              key={mark.id || i}
              className="mark-row"
              {...sectionIn}
              transition={{ duration: kit.dur.base, delay: Math.min(i * 0.03, 0.3), ease: kit.ease }}
              onClick={() => { const book = books.find((b) => b.id === mark.bookId); if (book) onOpenBook(book); }}
            >
              <span className="mark-kind">
                {mark.kind === 'bookmark' ? <IconBookmark size={16} /> : mark.kind === 'note' ? <IconNote size={16} /> : <IconHighlight size={16} />}
              </span>
              <span className="mark-body">
                <strong>{mark.bookName}</strong>
                <span>{mark.chapter || mark.excerpt || '一段标记'}</span>
                {mark.note ? <em>{mark.note}</em> : null}
                <small>{formatDate(mark.createdAt)}</small>
              </span>
            </motion.button>
          ))}
        </div>
      ) : (
        <div className="folio-empty">还没有标记。阅读时选中文字即可划线或写笔记。</div>
      )}
    </div>
  );
}

export function InsightsView() {
  const { books, progress } = useLibrary();
  const insights = useMemo(() => buildReadingInsights(books, progress), [books, progress]);
  return (
    <div className="folio-view">
      <div className="folio-view-head">
        <span className="home-eyebrow">INSIGHTS</span>
        <h1>阅读洞察</h1>
        <p>累计 {formatReadingDuration(insights.totalSeconds)} · 连续 {insights.streak} 天</p>
      </div>
      <ReadingInsights insights={insights} />
    </div>
  );
}
