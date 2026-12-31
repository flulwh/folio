import React, { useMemo } from 'react';
import { useBooks, useProgress } from '../store/AppStore.jsx';
import { formatPercent } from '../utils/format.js';
import BookCover from './BookCover.jsx';
import { IconBook, IconPlus } from './Icons.jsx';

export default function HomeView({ onOpenBook, onNavigate, onImport }) {
  const books = useBooks();
  const progress = useProgress();

  const percentOf = (book) => Math.max(0, Math.min(100, Number(progress[book.id]?.percent) || 0));
  const byRecent = (a, b) => (progress[b.id]?.updatedAt || 0) - (progress[a.id]?.updatedAt || 0);

  const reading = useMemo(
    () => books.filter((book) => percentOf(book) > 0 && percentOf(book) < 99.5).sort(byRecent),
    [books, progress],
  );
  const recent = useMemo(
    () => [...books].sort(byRecent).slice(0, 8),
    [books, progress],
  );
  const heroBook = reading[0] || recent[0] || null;
  const readingCount = reading.length;
  const unread = useMemo(() => {
    const shown = new Set([heroBook?.id, ...recent.map((book) => book.id)].filter(Boolean));
    return books
      .filter((book) => percentOf(book) <= 0 && !shown.has(book.id))
      .sort(byRecent)
      .slice(0, 4);
  }, [books, progress, heroBook, recent]);

  if (!books.length) {
    return (
      <div className="home-view">
        <header className="home-head">
          <h1>主页</h1>
          <p>导入本地文件就能读。也可以去书市搜。</p>
        </header>
        <div className="home-empty">
          <IconBook size={28} />
          <p>支持 txt、epub、pdf 和漫画。把文件拖进窗口，或点下面选择。</p>
          <div className="home-hero-actions">
            <button className="btn primary" onClick={() => onImport()}>
              <IconPlus size={16} /> 导入书籍
            </button>
            <button className="btn ghost" onClick={() => onNavigate('market')}>
              打开书市
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="home-view">
      <header className="home-head">
        <div>
          <h1>主页</h1>
          <p>
            {readingCount
              ? `${readingCount} 本在读，共 ${books.length} 本。`
              : `共 ${books.length} 本。`}
          </p>
        </div>
        <button className="btn ghost" onClick={() => onImport()}>
          <IconPlus size={16} /> 导入
        </button>
      </header>

      {heroBook ? (
        <section className="home-now">
          <button
            className="home-now-cover"
            onClick={() => onOpenBook(heroBook)}
            title={percentOf(heroBook) > 0 ? '继续阅读' : '开始阅读'}
          >
            <BookCover book={heroBook} percent={percentOf(heroBook)} interactive={false} />
          </button>
          <div className="home-now-copy">
            <span className="home-kicker">{reading[0] ? '继续阅读' : '最近打开'}</span>
            <h2>{heroBook.name}</h2>
            <p className="home-now-meta">
              {heroBook.author ? `${heroBook.author} · ` : ''}
              {formatPercent(percentOf(heroBook))}
              {progress[heroBook.id]?.chapterTitle ? ` · ${progress[heroBook.id].chapterTitle}` : ''}
            </p>
            <div className="home-now-track" aria-hidden="true">
              <span style={{ width: `${percentOf(heroBook)}%` }} />
            </div>
            <div className="home-hero-actions">
              <button className="btn primary" onClick={() => onOpenBook(heroBook)}>
                {percentOf(heroBook) > 0 ? '继续阅读' : '开始阅读'}
              </button>
              <button className="btn ghost" onClick={() => onNavigate('library')}>
                打开书库
              </button>
            </div>
          </div>
        </section>
      ) : null}

      {reading.length > 1 ? (
        <section className="home-section">
          <div className="home-section-head">
            <h2>还在读</h2>
            <button className="home-link" onClick={() => onNavigate('library')}>全部</button>
          </div>
          <div className="home-continue-row">
            {reading.slice(1, 4).map((book) => (
              <button className="home-continue-card" key={book.id} onClick={() => onOpenBook(book)}>
                <BookCover book={book} percent={percentOf(book)} interactive={false} />
                <span className="home-continue-info">
                  <strong>{book.name}</strong>
                  <span>
                    {formatPercent(percentOf(book))}
                    {progress[book.id]?.chapterTitle ? ` · ${progress[book.id].chapterTitle}` : ''}
                  </span>
                </span>
              </button>
            ))}
          </div>
        </section>
      ) : null}

      {recent.length ? (
        <section className="home-section">
          <div className="home-section-head">
            <h2>最近打开</h2>
            <button className="home-link" onClick={() => onNavigate('library')}>书库 {books.length} 本</button>
          </div>
          <div className="home-shelf-row">
            {recent.map((book) => (
              <button className="home-shelf-item" key={book.id} onClick={() => onOpenBook(book)}>
                <BookCover book={book} percent={percentOf(book)} interactive={false} />
                <span>{book.name}</span>
              </button>
            ))}
          </div>
        </section>
      ) : null}

      {unread.length ? (
        <section className="home-section">
          <div className="home-section-head">
            <h2>未读</h2>
            <button className="home-link" onClick={() => onNavigate('library')}>去书库</button>
          </div>
          <div className="home-shelf-row">
            {unread.map((book) => (
              <button className="home-shelf-item" key={book.id} onClick={() => onOpenBook(book)}>
                <BookCover book={book} percent={percentOf(book)} interactive={false} />
                <span>{book.name}</span>
              </button>
            ))}
          </div>
        </section>
      ) : null}
    </div>
  );
}
