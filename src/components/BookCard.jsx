import React, { memo } from 'react';
import { motion } from 'motion/react';
import { useMotionKit } from '../design/motion.js';
import { cleanSourceName } from '../utils/text.js';
import { formatDate } from '../utils/format.js';
import { useCachedCover } from '../hooks/useCachedCover.js';
import { ContextMenuArea } from '../ui/Menu.jsx';
import { IconDatabase, IconInfo, IconTrash } from './Icons.jsx';
import BookCover from './BookCover.jsx';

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
  const kit = useMotionKit();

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
        layout
        transition={kit.folio.layout}
        whileHover={selecting ? undefined : { y: -3 }}
        whileTap={selecting ? undefined : { scale: 0.985 }}
        onClick={() => (selecting ? onToggle(book.id) : onOpen(book))}
        data-selectable={selecting ? 'true' : undefined}
        draggable={!selecting}
        onDragStart={onDragStart}
        onDragOver={onDragOver}
        onDrop={onDrop}
        onDragEnd={onDragEnd}
      >
        <BookCover
          book={book}
          coverSrc={coverSrc}
          percent={percentValue}
          finished={finished}
          selecting={selecting}
          selected={selected}
          favorite={favorite}
          archived={archived}
          interactive={false}
        />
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
