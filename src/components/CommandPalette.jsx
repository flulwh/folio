import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Modal } from '../ui/Dialog.jsx';
import { useProgress } from '../store/AppStore.jsx';
import { buildCommandIndex, COMMAND_GROUPS, filterCommands, highlightSegments } from '../utils/commands.js';
import { mod } from '../utils/shortcuts.js';
import {
  IconBell,
  IconBook,
  IconCommand,
  IconGrid,
  IconPlus,
  IconSearch,
  IconSettings,
  IconX,
} from './Icons.jsx';

const GROUP_ICONS = {
  shelf: IconBook,
  market: IconGrid,
  settings: IconSettings,
  notices: IconBell,
  import: IconPlus,
  book: IconBook,
};

function Highlighted({ text, query }) {
  const segments = highlightSegments(text, query);
  return (
    <>
      {segments.map((segment, index) =>
        segment.match ? (
          <mark key={index}>{segment.text}</mark>
        ) : (
          <React.Fragment key={index}>{segment.text}</React.Fragment>
        )
      )}
    </>
  );
}

/**
 * 全局命令面板：Ctrl/Cmd+K 打开，可搜书名、跳转页面和执行常用操作。
 * 数据层全在 utils/commands.js，这里只做展示、焦点和键盘循环。
 */
export default function CommandPalette({
  open,
  onOpenChange,
  books,
  onOpenBook,
  onNavigate,
  onImport,
}) {
  const progress = useProgress();
  const [query, setQuery] = useState('');
  const [activeIndex, setActiveIndex] = useState(0);
  const inputRef = useRef(null);
  const listRef = useRef(null);

  const index = useMemo(() => buildCommandIndex(books, progress), [books, progress]);
  const results = useMemo(() => filterCommands(index, query, { limit: 80 }), [index, query]);

  const sections = useMemo(() => {
    const order = [];
    const buckets = new Map();
    results.forEach((item) => {
      if (!buckets.has(item.group)) {
        buckets.set(item.group, []);
        order.push(item.group);
      }
      buckets.get(item.group).push(item);
    });
    let offset = 0;
    return order.map((group) => {
      const items = buckets.get(group).map((item) => ({ ...item, flatIndex: offset++ }));
      return { group, title: COMMAND_GROUPS[group] || group, items };
    });
  }, [results]);

  useEffect(() => {
    if (!open) {
      setQuery('');
      setActiveIndex(0);
    }
  }, [open]);

  useEffect(() => {
    setActiveIndex(0);
  }, [query]);

  useEffect(() => {
    const node = listRef.current?.querySelector(`[data-command-index="${activeIndex}"]`);
    node?.scrollIntoView?.({ block: 'nearest' });
  }, [activeIndex, results.length]);

  const runItem = (item) => {
    if (!item) return;
    onOpenChange?.(false);
    if (item.kind === 'book') {
      const book = books.find((entry) => entry.id === item.bookId);
      if (book) onOpenBook?.(book);
      return;
    }
    if (item.kind === 'nav') {
      onNavigate?.(item.view);
      return;
    }
    if (item.kind === 'action' && item.action === 'import') {
      onImport?.();
    }
  };

  const onInputKeyDown = (event) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      if (results.length) setActiveIndex((current) => (current + 1) % results.length);
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      if (results.length) setActiveIndex((current) => (current - 1 + results.length) % results.length);
    } else if (event.key === 'Enter') {
      event.preventDefault();
      runItem(results[activeIndex]);
    } else if (event.key === 'Escape') {
      event.preventDefault();
      onOpenChange?.(false);
    }
  };

  return (
    <Modal
      open={open}
      onOpenChange={onOpenChange}
      className="modal command-palette"
      backdropClassName="modal-backdrop shortcuts-backdrop"
      ariaLabel="命令面板"
      initialFocusRef={inputRef}
    >
      <div className="command-search">
        <IconSearch size={18} />
        <input
          ref={inputRef}
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          onKeyDown={onInputKeyDown}
          placeholder="搜索书名，或输入「设置」「导入」…"
          autoComplete="off"
          spellCheck={false}
          role="combobox"
          aria-expanded="true"
          aria-controls="command-list"
          aria-activedescendant={results[activeIndex] ? `command-${activeIndex}` : undefined}
          aria-label="搜索命令或书名"
        />
        <kbd className="command-kbd">{mod} K</kbd>
        <button
          type="button"
          className="command-close"
          onClick={() => onOpenChange?.(false)}
          aria-label="关闭命令面板"
          title="关闭 (Esc)"
        >
          <IconX size={16} />
        </button>
      </div>

      <div className="command-list" ref={listRef} id="command-list" role="listbox">
        {results.length === 0 ? (
          <div className="command-empty">
            <IconCommand size={20} />
            <p>没有匹配「{query}」的命令或书籍</p>
          </div>
        ) : (
          sections.map((section) => (
            <section key={section.group} className="command-section">
              <h4 className="command-section-title">{section.title}</h4>
              {section.items.map((item) => {
                const Icon = GROUP_ICONS[item.icon] || IconBook;
                const active = item.flatIndex === activeIndex;
                return (
                  <button
                    key={item.id}
                    id={`command-${item.flatIndex}`}
                    type="button"
                    role="option"
                    aria-selected={active}
                    data-command-index={item.flatIndex}
                    className="command-item"
                    data-active={active ? 'true' : 'false'}
                    onMouseEnter={() => setActiveIndex(item.flatIndex)}
                    onClick={() => runItem(item)}
                  >
                    <span className="command-item-icon">
                      <Icon size={17} />
                    </span>
                    <span className="command-item-text">
                      <span className="command-item-label">
                        <Highlighted text={item.label} query={query} />
                      </span>
                      {item.hint ? <span className="command-item-hint">{item.hint}</span> : null}
                    </span>
                    {active ? <span className="command-enter">↵</span> : null}
                  </button>
                );
              })}
            </section>
          ))
        )}
      </div>

      <footer className="command-foot">
        <span><kbd>↑</kbd><kbd>↓</kbd> 选择</span>
        <span><kbd>Enter</kbd> 打开</span>
        <span><kbd>Esc</kbd> 关闭</span>
        <span className="command-foot-hint">{mod} + K 随时唤起</span>
      </footer>
    </Modal>
  );
}
