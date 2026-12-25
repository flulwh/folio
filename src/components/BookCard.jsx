import React, { memo } from 'react';
import { motion } from 'motion/react';
import { cleanSourceName } from '../utils/text.js';
import { formatDate, formatPercent } from '../utils/format.js';
import { useCachedCover } from '../hooks/useCachedCover.js';
import { ContextMenuArea } from '../ui/Menu.jsx';
import { IconCheck, IconCloud, IconDatabase, IconHeart, IconInfo, IconTrash } from './Icons.jsx';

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

export function coverStyle(book) {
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
export const BookCard = memo(function BookCard({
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
