import React from 'react';
import {
  IconBell, IconBook, IconBooks, IconChevron, IconClock, IconCloud, IconCommand, IconDatabase,
  IconGrid, IconHighlight, IconPlus, IconSearch, IconSettings, IconTerminal,
} from './Icons.jsx';

export const SHELL_NAV = [
  { id: 'home', label: '主页', Icon: IconBooks },
  { id: 'library', label: '书库', Icon: IconBook },
  { id: 'collections', label: '合集', Icon: IconGrid },
  { id: 'highlights', label: '标记', Icon: IconHighlight },
  { id: 'insights', label: '统计', Icon: IconClock },
  { id: 'market', label: '书市', Icon: IconCloud },
  { id: 'settings', label: '设置', Icon: IconSettings },
];

export function shellLabel(id) {
  return SHELL_NAV.find((item) => item.id === id)?.label || (id === 'notices' ? '通知' : '书库');
}

export default function AppShell({
  view, onNavigate, onImport, onOpenCommand, onOpenNotices,
  onOpenSources, onOpenLog, sourceCount = 0,
  hasUnreadNotices, collapsed, onToggleCollapsed, children,
}) {
  const currentLabel = shellLabel(view);

  return (
    <div className={`folio-shell${collapsed ? ' is-collapsed' : ''}`}>
      <aside className="folio-rail">
        <button className="folio-brand" onClick={() => onNavigate('home')} title="Folio 主页">
          <span className="folio-brand-mark">F</span>
          <span className="folio-brand-name">Folio</span>
        </button>

        <nav className="folio-nav" aria-label="主导航">
          {SHELL_NAV.map(({ id, label, Icon }) => {
            const active = view === id;
            return (
              <button
                key={id}
                type="button"
                className={`folio-nav-item${active ? ' active' : ''}`}
                onClick={() => onNavigate(id)}
                aria-current={active ? 'page' : undefined}
                title={label}
              >
                <Icon size={18} />
                <span className="folio-nav-label">{label}</span>
              </button>
            );
          })}
        </nav>

        <div className="folio-rail-section-title">工具</div>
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
      </aside>

      <div className="folio-workspace">
        <header className="folio-topbar">
          <h1 className="folio-page-title">{currentLabel}</h1>
          <div className="folio-topbar-actions">
            <button className="folio-search-trigger" onClick={() => onOpenCommand?.()} aria-label="搜索书籍或跳转页面">
              <IconSearch size={15} />
              <span>搜索</span>
              <kbd>Ctrl K</kbd>
            </button>
            <button className="folio-icon-btn" onClick={() => onImport?.()} aria-label="导入书籍">
              <IconPlus size={17} />
              <span>导入</span>
            </button>
          </div>
        </header>
        <main className="folio-content" key={view}>
          <div className="folio-content-inner">
            {children}
          </div>
        </main>
      </div>
    </div>
  );
}
