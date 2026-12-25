import React from 'react';
import { motion } from 'motion/react';
import { formatDate, formatPercent } from '../utils/format.js';
import { useMotionKit } from '../design/motion.js';
import { coverStyle } from './BookCover.jsx';

/** 首页焦点：继续阅读。把主次关系、进度与章节提示收在一处，便于复用与单测。 */
export default function ContinueReading({ book, percent, chapter, coverSrc, updatedAt, onOpen }) {
  const kit = useMotionKit();
  if (!book) return null;
  return (
    <motion.section
      className="continue-card glass-card"
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0, transition: { ...kit.spring.card, delay: 0.04 } }}
      exit={{ opacity: 0, y: -8, transition: { duration: kit.dur.fast, ease: kit.ease } }}
      onClick={() => onOpen?.(book)}
      role="button"
      tabIndex={0}
      onKeyDown={(e) => e.key === 'Enter' && onOpen?.(book)}
      style={{
        ...coverStyle(book),
        ...(coverSrc ? { '--hero-cover': `url("${coverSrc}")` } : {}),
      }}
    >
      <span className="continue-watermark" aria-hidden="true">
        {book.name.slice(0, 1)}
      </span>
      <div className={`continue-cover${coverSrc ? ' has-art' : ''}`}>
        {coverSrc && (
          <span className="cover-art">
            <img src={coverSrc} alt="" draggable={false} />
          </span>
        )}
        <span className="continue-cover-glow" />
        <span className="continue-cover-title">{book.name}</span>
      </div>
      <div className="continue-info">
        <span className="continue-eyebrow">继续阅读</span>
        <h2 className="continue-title">{book.name}</h2>
        <div className="continue-progress">
          <div className="continue-bar">
            <motion.span
              initial={{ width: 0 }}
              animate={{ width: `${percent}%` }}
              transition={{ duration: 0.72, delay: 0.18, ease: kit.ease }}
            />
          </div>
          <span className="continue-percent">{formatPercent(percent)}</span>
        </div>
        <span className="continue-hint">
          {chapter ? (
            <>
              <span className="continue-chapter" title={chapter}>
                读到 {chapter}
              </span>
              <span className="dot">·</span>
            </>
          ) : null}
          {updatedAt ? `上次阅读 ${formatDate(updatedAt)}` : null}
          <span className="continue-cta">接着读 →</span>
        </span>
      </div>
    </motion.section>
  );
}
