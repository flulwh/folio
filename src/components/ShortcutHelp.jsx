import React, { useMemo, useState } from 'react';
import { Modal } from '../ui/Dialog.jsx';
import { IconCommand, IconX } from './Icons.jsx';
import { SHORTCUT_GROUPS } from '../utils/shortcuts.js';

/** 「?」唤出的快捷键速查；也承担新手引导的作用。 */
export default function ShortcutHelp({ open, onClose }) {
  const [query, setQuery] = useState('');
  const groups = useMemo(() => {
    const term = query.trim().toLowerCase();
    if (!term) return SHORTCUT_GROUPS;
    return SHORTCUT_GROUPS.map((group) => ({
      ...group,
      items: group.items.filter(([keys, label]) =>
        `${label} ${keys}`.toLowerCase().includes(term)
      ),
    })).filter((group) => group.items.length > 0);
  }, [query]);
  return (
    <Modal
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose?.();
      }}
      className="shortcuts"
      backdropClassName="modal-backdrop shortcuts-backdrop"
      ariaLabel="快捷键说明"
    >
            <header className="shortcuts-head">
              <div>
                <span className="panel-eyebrow">
                  <IconCommand size={14} /> 快捷键
                </span>
                <h3>少点鼠标，多点沉浸</h3>
                <p>在任意页面按 <kbd>?</kbd> 可以再打开这份说明</p>
              </div>
              <button className="icon-btn ghost" onClick={onClose} title="关闭 (Esc)">
                <IconX size={18} />
              </button>
            </header>

            <label className="shortcuts-search">
              <IconCommand size={13} />
              <input
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                placeholder="搜索动作或按键（如 翻页、Ctrl + K）"
                spellCheck={false}
              />
              {query && (
                <button type="button" onClick={() => setQuery('')} title="清除搜索" aria-label="清除搜索">
                  <IconX size={13} />
                </button>
              )}
            </label>

            <div className="shortcuts-grid">
              {groups.length === 0 ? (
                <p className="shortcuts-empty">没有匹配「{query.trim()}」的快捷键。</p>
              ) : groups.map((group) => (
                <section key={group.title} className="shortcut-group">
                  <h4>{group.title}</h4>
                  <ul>
                    {group.items.map(([keys, label]) => (
                      <li key={`${group.title}-${keys}-${label}`}>
                        <span className="shortcut-label">{label}</span>
                        <span className="shortcut-keys">
                          {String(keys)
                            .split(' / ')
                            .map((key) => (
                              <kbd key={key}>{key}</kbd>
                            ))}
                        </span>
                      </li>
                    ))}
                  </ul>
                </section>
              ))}
            </div>

            <footer className="shortcuts-foot">
              <span>提示：输入框里按 Esc 只会取消输入，不会退出页面</span>
              <button className="btn small ghost" onClick={onClose}>
                知道了
              </button>
            </footer>
    </Modal>
  );
}
