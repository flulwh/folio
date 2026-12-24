import React, { useEffect, useRef, useState } from 'react';
import { Sheet } from '../ui/Dialog.jsx';
import { IconSearch, IconX } from './Icons.jsx';

const HISTORY_KEY = 'folio:reader-search-history';

function readHistory() {
  try {
    const parsed = JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]');
    return Array.isArray(parsed) ? parsed.filter((item) => typeof item === 'string').slice(0, 6) : [];
  } catch {
    return [];
  }
}

/** 命中摘录：关键词用朱砂薄底标出来，前后文保持墨色。 */
function Excerpt({ hit }) {
  const text = hit.excerpt || '';
  const start = Number(hit.start);
  const end = Number(hit.end);
  if (!(start >= 0 && end > start && end <= text.length)) {
    return <>{text}</>;
  }
  return (
    <>
      {text.slice(0, start)}
      <mark className="search-hit-word">{text.slice(start, end)}</mark>
      {text.slice(end)}
    </>
  );
}

/**
 * 全书搜索抽屉：等宽输入行 + 命中状态行 + 结果列表。
 *
 * 结果与当前游标由 Reader 持有 —— 跳转后正文也要用同一份命中做高亮，
 * 面板只负责显示和触发。
 */
export default function SearchPanel({
  open,
  bookName,
  query,
  onQueryChange,
  hits = [],
  running = false,
  cursor = -1,
  onJump,
  onStep,
  onClose,
}) {
  const inputRef = useRef(null);
  const listRef = useRef(null);
  const [history, setHistory] = useState(readHistory);

  const remember = (value) => {
    const term = value.trim();
    if (!term) return;
    setHistory((prev) => {
      const next = [term, ...prev.filter((item) => item !== term)].slice(0, 6);
      try {
        localStorage.setItem(HISTORY_KEY, JSON.stringify(next));
      } catch {
        // 存储不可用时只保留当前会话内的最近搜索
      }
      return next;
    });
  };

  // 游标变化时把当前命中带进视口
  useEffect(() => {
    if (!open || cursor < 0) return;
    const node = listRef.current?.querySelector(`[data-hit="${cursor}"]`);
    node?.scrollIntoView({ block: 'nearest' });
  }, [cursor, open]);

  const total = hits.length;

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose?.();
      }}
      side="right"
      className="panel search-panel"
      backdropClassName="panel-backdrop"
      ariaLabel="全书搜索"
      initialFocusRef={inputRef}
    >
      <header className="panel-head">
              <div>
                <span className="panel-eyebrow">
                  <IconSearch size={13} /> 全书搜索
                </span>
                <h2 className="panel-title" title={bookName}>
                  {bookName}
                </h2>
                <span className="panel-sub">
                  命中 {total} 条
                  {cursor >= 0 ? ` · 当前 ${cursor + 1}/${total}` : ''}
                  {running ? ' · 正在搜索…' : ''}
                </span>
              </div>
              <button className="icon-btn ghost" onClick={onClose} title="关闭 (Esc)">
                <IconX size={18} />
              </button>
            </header>

            <label className="search-find">
              <span className="search-find-kicker">FIND</span>
              <input
                ref={inputRef}
                value={query}
                onChange={(event) => onQueryChange(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter') {
                    event.preventDefault();
                    remember(query);
                    onStep(event.shiftKey ? -1 : 1);
                  } else if (event.key === 'Escape') {
                    event.preventDefault();
                    onClose();
                  }
                }}
                placeholder="输入关键词"
                spellCheck={false}
              />
              {query && (
                <button
                  type="button"
                  className="search-find-clear"
                  onClick={() => onQueryChange('')}
                  title="清除"
                >
                  <IconX size={13} />
                </button>
              )}
            </label>

            <div className="search-status">
              <span className="search-status-main">
                {query.trim() ? `「${query.trim()}」` : '整本书'}
              </span>
              <span className="search-status-actions">
                <button
                  type="button"
                  className="search-step"
                  onClick={() => onStep(-1)}
                  disabled={!total}
                >
                  ↑ 上一处
                </button>
                <button
                  type="button"
                  className="search-step"
                  onClick={() => onStep(1)}
                  disabled={!total}
                >
                  ↓ 下一处
                </button>
              </span>
            </div>

            <div className="search-hits" ref={listRef}>
              {!query.trim() ? (
                <div className="search-empty">
                  <span>SEARCH</span>
                  <p>输入关键词，搜当前这本书。</p>
                  {history.length > 0 && (
                    <div className="search-history">
                      <div className="search-history-head">
                        <span>最近搜索</span>
                        <button type="button" onClick={() => { setHistory([]); localStorage.removeItem(HISTORY_KEY); }}>
                          清空
                        </button>
                      </div>
                      <div className="search-history-list">
                        {history.map((term) => (
                          <button
                            type="button"
                            className="search-history-chip"
                            key={term}
                            onClick={() => onQueryChange(term)}
                          >
                            <IconSearch size={12} />
                            {term}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              ) : running && !total ? (
                <div className="search-empty">
                  <span>FINDING</span>
                  <p>正在搜索…</p>
                </div>
              ) : !total ? (
                <div className="search-empty">
                  <span>NO HITS</span>
                  <p>没有找到「{query.trim()}」。</p>
                </div>
              ) : (
                hits.map((hit, index) => (
                  <button
                    type="button"
                    key={`${hit.paraIndex}-${hit.start}`}
                    data-hit={index}
                    className={`search-hit${index === cursor ? ' active' : ''}`}
                    onClick={() => {
                      remember(query);
                      onJump(hit, index);
                    }}
                  >
                    <span className="search-hit-index">{String(index + 1).padStart(3, '0')}</span>
                    <span className="search-hit-body">
                      <span className="search-hit-chapter">
                        {hit.chapterTitle || `第 ${hit.chapterIndex + 1} 章`}
                      </span>
                      <span className="search-hit-text">
                        <Excerpt hit={hit} />
                      </span>
                    </span>
                  </button>
                ))
              )}
            </div>

            <footer className="panel-foot">
              <span className="hint">Enter 下一处 · Shift+Enter 上一处 · Esc 关闭</span>
              <span className="panel-foot-actions" />
            </footer>
    </Sheet>
  );
}
