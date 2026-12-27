import React from 'react';
import { motion } from 'motion/react';
import { motionKitFor } from '../design/motion.js';
import {
  IconBell, IconBook, IconChevron, IconClock, IconCloud, IconCommand, IconDatabase,
  IconGrid, IconHighlight, IconPlus, IconSearch, IconSettings, IconSparkle, IconTerminal,
} from './Icons.jsx';

/* Folio 2.0 — spatial shell. Navigation lives on the left, never in a bottom dock. */
export const SHELL_NAV = [
  { id: 'home', label: '主页', en: 'HOME', Icon: IconSparkle },
  { id: 'library', label: '书库', en: 'LIBRARY', Icon: IconBook },
  { id: 'collections', label: '合集', en: 'COLLECTIONS', Icon: IconGrid },
  { id: 'highlights', label: '标记', en: 'HIGHLIGHTS', Icon: IconHighlight },
  { id: 'insights', label: '洞察', en: 'INSIGHTS', Icon: IconClock },
  { id: 'market', label: '书市', en: 'MARKET', Icon: IconCloud },
  { id: 'settings', label: '设置', en: 'SETTINGS', Icon: IconSettings },
];

export function shellLabel(id) {
  return SHELL_NAV.find((item) => item.id === id)?.label || (id === 'notices' ? '通知' : '书库');
}

export default function AppShell({
  view, onNavigate, onImport, onOpenCommand, onOpenNotices,
  onOpenSources, onOpenLog, sourceCount = 0,
  hasUnreadNotices, collapsed, onToggleCollapsed, children,
}) {
  const kit = motionKitFor();
  const currentLabel = shellLabel(view);

  return (
    <div className={`folio-shell${collapsed ? ' is-collapsed' : ''}`}>
      <motion.aside
        className="folio-rail"
        initial={{ x: -24, opacity: 0 }}
        animate={{ x: 0, opacity: 1 }}
        transition={kit.spring.panel}
      >
        <button className="folio-brand" onClick={() => onNavigate('home')} title="Folio 主页">
          <span className="folio-brand-mark">F</span>
          <span className="folio-brand-name">folio<span className="folio-brand-dot">.</span></span>
        </button>

        <div className="folio-rail-section-title">工作区</div>
        <nav className="folio-nav" aria-label="主导航">
          {SHELL_NAV.map(({ id, label, en, Icon }) => {
            const active = view === id;
            return (
              <motion.button
                key={id}
                type="button"
                className={`folio-nav-item${active ? ' active' : ''}`}
                onClick={() => onNavigate(id)}
                aria-current={active ? 'page' : undefined}
                title={label}
                whileHover={{ x: 2 }}
                whileTap={{ scale: 0.97 }}
                transition={kit.folio.press}
              >
                {active && (
                  <motion.span
                    className="folio-nav-indicator"
                    layoutId="folio-nav-active"
                    transition={kit.spring.control}
                  />
                )}
                <Icon size={18} />
                <span className="folio-nav-label">
                  <span className="folio-nav-cn">{label}</span>
                  <span className="folio-nav-en">{en}</span>
                </span>
              </motion.button>
            );
          })}
        </nav>

        <div className="folio-rail-section-title folio-tools-title">工具</div>
        <div className="folio-tools">
          <button className="folio-rail-action" onClick={() => onImport?.()} title="导入书籍">
            <IconPlus size={16} />
            <span>导入</span>
          </button>
          <button className="folio-rail-action" onClick={() => onOpenSources?.()} title="书源">
            <IconDatabase size={16} />
            <span>书源</span>
            {sourceCount > 0 && <em className="folio-rail-count">{sourceCount}</em>}
          </button>
          <button className="folio-rail-action" onClick={() => onOpenLog?.()} title="运行日志">
            <IconTerminal size={16} />
            <span>运行日志</span>
          </button>
          <button className="folio-rail-action" onClick={() => onOpenCommand?.()} title="命令面板">
            <IconCommand size={16} />
            <span>命令面板</span>
            <kbd>{/mac/i.test(navigator.userAgent) ? '⌘' : 'Ctrl'} K</kbd>
          </button>
          <button className="folio-rail-action" onClick={() => onOpenNotices?.()} title="公告">
            <IconBell size={16} />
            <span>公告</span>
            {hasUnreadNotices && <span className="folio-rail-unread" aria-label="有未读" />}
          </button>
        </div>

        <div className="folio-rail-foot">
          <button
            className="folio-collapse"
            onClick={onToggleCollapsed}
            title={collapsed ? '展开侧栏' : '收起侧栏'}
            aria-label={collapsed ? '展开侧栏' : '收起侧栏'}
          >
            <IconChevron size={16} />
          </button>
        </div>
      </motion.aside>

      <div className="folio-workspace">
        <header className="folio-topbar">
          <div className="folio-breadcrumb">
            <span>FOLIO</span>
            <span className="folio-crumb-sep">/</span>
            <strong>{currentLabel}</strong>
          </div>
          <div className="folio-topbar-actions">
            <button className="folio-search-trigger" onClick={() => onOpenCommand?.()}>
              <IconSearch size={15} />
              <span>搜索书籍、命令…</span>
              <kbd>K</kbd>
            </button>
            <button className="folio-icon-btn" onClick={() => onImport?.()}>
              <IconPlus size={17} />
              <span>导入</span>
            </button>
          </div>
        </header>
        <main className="folio-content" key={view}>
          <motion.div
            className="folio-content-inner"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: kit.dur.base, ease: kit.ease }}
          >
            {children}
          </motion.div>
        </main>
      </div>
    </div>
  );
}
