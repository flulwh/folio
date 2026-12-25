import React, { useMemo } from 'react';
import { motion } from 'motion/react';
import { motionKitFor } from '../design/motion.js';
import { useBooks, useProgress } from '../store/AppStore.jsx';
import { buildReadingInsights } from '../utils/insights.js';
import { formatPercent, formatReadingDuration } from '../utils/format.js';
import BookCover from './BookCover.jsx';
import { IconBook, IconChevron, IconClock, IconPlay, IconPlus } from './Icons.jsx';

/* Folio 2.0 - editorial home. One hero, one rhythm, no card wall. */
export default function HomeView({ onOpenBook, onNavigate, onImport, onOpenDetail }) {
  const kit = motionKitFor();
  const books = useBooks();
  const progress = useProgress();
  const insights = useMemo(() => buildReadingInsights(books, progress), [books, progress]);

  const percentOf = (book) => Math.max(0, Math.min(100, Number(progress[book.id]?.percent) || 0));
  const active = books
    .filter((book) => percentOf(book) > 0 && percentOf(book) < 99.5)
    .sort((a, b) => (progress[b.id]?.updatedAt || 0) - (progress[a.id]?.updatedAt || 0))[0] || null;
  const finished = books.filter((book) => percentOf(book) >= 99.5);
  const heroBook = active || finished[0] || books[0] || null;
  const weekMax = Math.max(1, ...insights.week.map((x) => x.seconds));

  return (
    <motion.div className="home-view" variants={kit.folio.cascade(0.06, 0.04)} initial="hidden" animate="show">
      <motion.section
        className="home-hero"
        initial={{ opacity: 0, y: 14 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, ease: kit.ease }}
      >
        <div className="home-hero-copy">
          <span className="home-eyebrow">FOLIO · 阅读空间</span>
          <h1>把注意力，<br />还给文字。</h1>
          <p className="home-lead">一个安静、专注、属于你自己的数字阅读环境。打开一本书，就从这里继续。</p>
          {heroBook ? (
            <>
              <div className="home-hero-meta">
                <span>{active ? '正在读' : '最近打开'}</span>
                <strong>{heroBook.name}</strong>
                <span>{formatPercent(percentOf(heroBook))}</span>
              </div>
              <div className="home-hero-actions">
                <button className="btn primary" onClick={() => onOpenBook(heroBook)}>
                  <IconPlay size={16} /> 继续阅读
                </button>
                <button className="btn ghost" onClick={() => onNavigate('library')}>
                  浏览书库 <IconChevron size={15} />
                </button>
              </div>
            </>
          ) : (
            <div className="home-hero-actions">
              <button className="btn primary" onClick={() => onImport()}>
                <IconPlus size={17} /> 导入第一本书
              </button>
              <button className="btn ghost" onClick={() => onNavigate('library')}>
                打开书库 <IconChevron size={15} />
              </button>
            </div>
          )}
        </div>
        {heroBook ? (
          <button className="home-hero-cover" onClick={() => onOpenDetail?.(heroBook)} title="查看书籍详情">
            <BookCover book={heroBook} percent={percentOf(heroBook)} />
            <span className="home-hero-cover-glow" aria-hidden="true" />
          </button>
        ) : (
          <div className="home-hero-empty" aria-hidden="true"><span>F</span></div>
        )}
      </motion.section>

      <motion.section variants={kit.rise} className="home-section">
        <div className="home-section-head">
          <div><span className="home-eyebrow">CONTINUE</span><h2>继续阅读</h2></div>
          <button className="home-link" onClick={() => onNavigate('library')}>查看全部 <IconChevron size={14} /></button>
        </div>
        {active ? (
          <div className="home-continue-row">
            {books
              .filter((book) => percentOf(book) > 0 && percentOf(book) < 99.5)
              .sort((a, b) => (progress[b.id]?.updatedAt || 0) - (progress[a.id]?.updatedAt || 0))
              .slice(0, 3)
              .map((book) => (
                <button className="home-continue-card" key={book.id} onClick={() => onOpenBook(book)}>
                  <BookCover book={book} percent={percentOf(book)} />
                  <span className="home-continue-info">
                    <strong>{book.name}</strong>
                    <span>{formatPercent(percentOf(book))} · 继续</span>
                  </span>
                </button>
              ))}
          </div>
        ) : (
          <button className="home-empty-strip" onClick={() => onNavigate('library')}>
            <IconBook size={18} /> 书架上还没有正在读的书 — 去挑一本
          </button>
        )}
      </motion.section>

      <motion.section variants={kit.rise} className="home-section">
        <div className="home-section-head">
          <div><span className="home-eyebrow">ACTIVITY</span><h2>阅读节奏</h2></div>
          <button className="home-link" onClick={() => onNavigate('insights')}>完整洞察 <IconChevron size={14} /></button>
        </div>
        <div className="home-activity">
          <div className="home-activity-metrics">
            <div><IconClock size={16} /><strong>{formatReadingDuration(insights.totalSeconds)}</strong><span>累计阅读</span></div>
            <div><strong>{insights.streak}</strong><span>连续天数</span></div>
            <div><strong>{insights.finished}</strong><span>已读完</span></div>
          </div>
          <div className="home-activity-chart" aria-label="最近七天阅读时长">
            {insights.week.map((day) => (
              <div className="home-activity-day" key={day.date}>
                <span className="home-activity-track">
                  <motion.span
                    className="home-activity-bar"
                    initial={{ height: 0 }}
                    animate={{ height: Math.max(4, Math.round((day.seconds / weekMax) * 100)) + '%' }}
                    transition={{ duration: 0.6, ease: kit.ease }}
                  />
                </span>
                <span className="home-activity-label">{day.date.slice(5)}</span>
              </div>
            ))}
          </div>
        </div>
      </motion.section>

      {finished.length ? (
        <motion.section variants={kit.rise} className="home-section">
          <div className="home-section-head">
            <div><span className="home-eyebrow">SHELF</span><h2>书库精选</h2></div>
            <button className="home-link" onClick={() => onNavigate('library')}>全部 {books.length} 本 <IconChevron size={14} /></button>
          </div>
          <div className="home-shelf-row">
            {finished.slice(0, 4).map((book) => (
              <button className="home-shelf-item" key={book.id} onClick={() => onOpenBook(book)}>
                <BookCover book={book} percent={percentOf(book)} />
                <span>{book.name}</span>
              </button>
            ))}
          </div>
        </motion.section>
      ) : null}
    </motion.div>
  );
}
