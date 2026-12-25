import { useState } from 'react';
import { motion } from 'motion/react';
import { useMotionKit } from '../design/motion.js';
import { Modal } from '../ui/Dialog.jsx';
import { IconArchive, IconHeart, IconTag, IconTrash, IconBook } from './Icons.jsx';
import { formatDate, formatReadingDuration, formatPercent } from '../utils/format.js';

export default function BookDetail({ book, percent, meta, totalSeconds, onClose, onOpen, onToggleFavorite, onToggleArchive, onChangeTags, onDelete }) {
  const [draft, setDraft] = useState(() => (meta.tags || []).join(', '));
  const kit = useMotionKit();
  if (!book) return null;
  return (
    <Modal open={Boolean(book)} onOpenChange={(open) => !open && onClose()} className="modal editorial-detail-modal" ariaLabel="书籍详情">
      <motion.div
        initial={{ opacity: 0, y: 14, scale: 0.96 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={kit.folio.expand}
      >
      <div className="detail-kicker">Book Details</div>
      <h3>{book.name}</h3>
      <p className="detail-meta">{book.author || (book.kind === 'cloud' ? '来自书源' : '本地书籍')} · 添加于 {formatDate(book.addedAt)}</p>
      <div className="detail-progress">
        <span>阅读进度</span>
        <strong>{formatPercent(percent)}</strong>
        <div className="detail-bar"><span style={{ width: `${Math.min(100, Math.max(0, percent || 0))}%` }} /></div>
      </div>
      <div className="detail-stats">
        <span><IconBook size={14} /> {book.format ? String(book.format).toUpperCase() : book.kind === 'cloud' ? '云端' : '文本'}</span>
        <span><IconHeart size={14} /> 已读 {formatReadingDuration(totalSeconds)}</span>
      </div>
      <div className="detail-actions">
        <button type="button" className="btn primary" onClick={() => { onClose(); onOpen(book); }}>继续阅读</button>
        <button type="button" className="btn ghost" onClick={() => onToggleFavorite(book.id)}>
          <IconHeart size={15} /> {meta.favorite ? '取消收藏' : '收藏'}
        </button>
        <button type="button" className="btn ghost" onClick={() => onToggleArchive(book.id)}>
          <IconArchive size={15} /> {meta.archived ? '取消归档' : '归档'}
        </button>
      </div>
      <label className="detail-tags">
        <IconTag size={14} />
        <input value={draft} onChange={(e) => setDraft(e.target.value)} placeholder="标签，用逗号分隔" onBlur={() => onChangeTags(book.id, draft)} />
      </label>
      <div className="modal-actions">
        <button type="button" className="btn ghost danger" onClick={() => { onClose(); onDelete(book); }}><IconTrash size={15} /> 从书架移除</button>
        <button type="button" className="btn ghost" onClick={onClose}>关闭</button>
      </div>
      </motion.div>
    </Modal>
  );
}
