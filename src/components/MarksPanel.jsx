import React, { useMemo, useState } from 'react';
import { Sheet } from '../ui/Dialog.jsx';
import NoteDialog from './NoteDialog.jsx';
import { IconBookmark, IconHighlight, IconNote, IconSearch, IconX } from './Icons.jsx';

function when(timestamp) {
  const date = new Date(Number(timestamp) || Date.now());
  const pad = (value) => String(value).padStart(2, '0');
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(
    date.getMinutes()
  )}`;
}

/**
 * 书签与笔记抽屉。
 *
 * 三条统计 + 整宽主操作 + 按章节/段落升序的痕迹列表。
 * 点整行跳转；行内「笔记 / 删除」是无底色的文字按钮，不抢整行点击。
 */
export default function MarksPanel({
  open,
  bookName,
  marks = [],
  currentPara = 0,
  canBookmark = false,
  isBookmarked = false,
  onToggleBookmark,
  onJump,
  onRemove,
  onUpdateNote,
  onClose,
}) {
  const [editing, setEditing] = useState(null);
  const [kind, setKind] = useState('all');
  const [query, setQuery] = useState('');

  const sorted = useMemo(
    () =>
      [...marks].sort(
        (a, b) =>
          (Number(a.chapterNo) || 0) - (Number(b.chapterNo) || 0) ||
          (Number(a.paraIndex) || 0) - (Number(b.paraIndex) || 0) ||
          (Number(a.createdAt) || 0) - (Number(b.createdAt) || 0)
      ),
    [marks]
  );

  const bookmarks = sorted.filter((item) => item.kind === 'bookmark').length;
  const highlights = sorted.length - bookmarks;

  const visible = useMemo(() => {
    const needle = query.trim().toLowerCase();
    return sorted.filter((item) => {
      if (kind !== 'all' && item.kind !== kind) return false;
      if (!needle) return true;
      return [item.excerpt, item.note, item.chapter]
        .filter(Boolean)
        .some((text) => String(text).toLowerCase().includes(needle));
    });
  }, [sorted, kind, query]);

  return (
    <>
      <Sheet
        open={open}
        onOpenChange={(next) => {
          if (!next) onClose?.();
        }}
        side="right"
        className="panel marks-panel"
        backdropClassName="panel-backdrop"
        ariaLabel="阅读痕迹"
      >
        <header className="panel-head">
                <div>
                  <span className="panel-eyebrow">
                    <IconBookmark size={13} /> 书签与笔记
                  </span>
                  <h2 className="panel-title" title={bookName}>
                    {bookName}
                  </h2>
                  <span className="panel-sub">
                    {sorted.length} 条痕迹
                    {sorted.length ? ` · 书签 ${bookmarks} / 划线 ${highlights}` : ''}
                  </span>
                </div>
                <button className="icon-btn ghost" onClick={onClose} title="关闭 (Esc)">
                  <IconX size={18} />
                </button>
              </header>

              <div className="marks-stats">
                <div className="marks-stat">
                  <strong>{bookmarks}</strong>
                  <span>书签</span>
                </div>
                <div className="marks-stat">
                  <strong>{highlights}</strong>
                  <span>划线</span>
                </div>
                <div className="marks-stat">
                  <strong>{isBookmarked ? '有' : '无'}</strong>
                  <span>P.{currentPara + 1}</span>
                </div>
              </div>

              <div className="marks-action">
                <button
                  className="btn primary full-width"
                  onClick={onToggleBookmark}
                  disabled={!canBookmark}
                >
                  <IconBookmark size={15} />
                  {isBookmarked ? '取消本段书签' : '给当前位置加书签'}
                </button>
              </div>

              <div className="marks-filters">
                <div className="marks-filter-tabs" role="tablist" aria-label="按类型筛选">
                  {[
                    ['all', '全部', sorted.length],
                    ['bookmark', '书签', bookmarks],
                    ['highlight', '划线', highlights],
                  ].map(([value, label, count]) => (
                    <button
                      key={value}
                      type="button"
                      role="tab"
                      aria-selected={kind === value}
                      className={`marks-filter${kind === value ? ' active' : ''}`}
                      onClick={() => setKind(value)}
                    >
                      {label}
                      <span>{count}</span>
                    </button>
                  ))}
                </div>
                <label className="marks-search">
                  <IconSearch size={13} />
                  <input
                    value={query}
                    onChange={(event) => setQuery(event.target.value)}
                    placeholder="搜索摘录、笔记或章节"
                    aria-label="搜索阅读痕迹"
                    spellCheck={false}
                  />
                  {query && (
                    <button type="button" onClick={() => setQuery('')} title="清除搜索">
                      <IconX size={12} />
                    </button>
                  )}
                </label>
              </div>

              <div className="marks-list">
                {sorted.length === 0 ? (
                  <div className="marks-empty">
                    <span>NO MARKS</span>
                    <p>点顶栏书签图标，或在段落上划一行字。</p>
                  </div>
                ) : visible.length === 0 ? (
                  <div className="marks-empty">
                    <span>NO MATCH</span>
                    <p>没有符合当前筛选的痕迹。</p>
                    <button
                      type="button"
                      className="btn ghost"
                      onClick={() => {
                        setKind('all');
                        setQuery('');
                      }}
                    >
                      查看全部
                    </button>
                  </div>
                ) : (
                  visible.map((mark) => (
                    <div
                      key={mark.id}
                      className="mark-row"
                      role="button"
                      tabIndex={0}
                      onClick={() => onJump(mark)}
                      onKeyDown={(event) => {
                        if (event.target !== event.currentTarget) return;
                        if (event.key === 'Enter' || event.key === ' ') {
                          event.preventDefault();
                          onJump(mark);
                        }
                      }}
                    >
                      <span className="mark-page">
                        {mark.kind === 'bookmark' ? (
                          <IconBookmark size={12} />
                        ) : (
                          <IconHighlight size={12} />
                        )}
                        P.{Number(mark.paraIndex) + 1}
                      </span>
                      <div className="mark-body">
                        <p className="mark-excerpt">{mark.excerpt || '（无摘录）'}</p>
                        {mark.note && <blockquote className="mark-note">{mark.note}</blockquote>}
                        <div className="mark-meta">
                          <span className="mark-source">
                            {mark.chapter || `第 ${Number(mark.chapterIndex) + 1} 章`}
                            {' · '}
                            {when(mark.createdAt)}
                          </span>
                          <span className="mark-tools">
                            <button
                              type="button"
                              className="mark-tool"
                              onClick={(event) => {
                                event.stopPropagation();
                                setEditing(mark);
                              }}
                            >
                              <IconNote size={12} /> 笔记
                            </button>
                            <button
                              type="button"
                              className="mark-tool danger"
                              onClick={(event) => {
                                event.stopPropagation();
                                onRemove(mark.id);
                              }}
                            >
                              删除
                            </button>
                          </span>
                        </div>
                      </div>
                    </div>
                  ))
                )}
              </div>

              <footer className="panel-foot">
                <span className="hint">
                  {visible.length === sorted.length
                    ? '点整行跳转 · B 加书签 · Esc 关闭'
                    : `显示 ${visible.length} / ${sorted.length} 条`}
                </span>
                <span className="panel-foot-actions" />
              </footer>
      </Sheet>

      <NoteDialog
        open={!!editing}
        excerpt={editing?.excerpt || ''}
        initial={editing?.note || ''}
        onClose={() => setEditing(null)}
        onSave={(text) => {
          if (editing) onUpdateNote(editing.id, text.trim());
          setEditing(null);
        }}
      />
    </>
  );
}
