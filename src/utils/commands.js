/**
 * 命令面板的纯数据层：命令索引、过滤排序与命中高亮。
 * 不碰 React / DOM，方便单测，后续也能给安卓端复用同一套语义。
 */

/** 命令分组顺序与展示名。 */
export const COMMAND_GROUPS = {
  nav: '跳转',
  book: '书籍',
  action: '操作',
};

const NAV_ITEMS = [
  { id: 'nav:shelf', icon: 'shelf', label: '回到书架', hint: '我的书架', view: 'library', keywords: '书架 书库 home shelf library' },
  { id: 'nav:market', icon: 'market', label: '打开书籍市场', hint: '搜书与书源', view: 'market', keywords: '市场 书城 搜书 market store' },
  { id: 'nav:settings', icon: 'settings', label: '打开设置', hint: '外观与阅读偏好', view: 'settings', keywords: '设置 偏好 主题 settings' },
  { id: 'nav:notices', icon: 'notices', label: '查看公告', hint: '版本更新与通知', view: 'notices', keywords: '公告 通知 notices' },
];

const ACTION_ITEMS = [
  { id: 'action:import', icon: 'import', label: '导入电子书', hint: 'TXT / EPUB / PDF / CBZ', action: 'import', keywords: '导入 文件 import open' },
];

/** 把查询拆成小写词元；空查询返回空数组。 */
export function tokenizeQuery(query) {
  return String(query ?? '')
    .toLowerCase()
    .trim()
    .split(/\s+/)
    .filter(Boolean);
}

/** 构造命令索引：书籍、导航与操作各有分组；默认顺序由 filterCommands 决定。 */
export function buildCommandIndex(books = [], progress = {}) {
  const items = [];
  for (const book of Array.isArray(books) ? books : []) {
    if (!book || !book.id) continue;
    const p = progress?.[book.id] || {};
    const percent = typeof p.percent === 'number' ? Math.min(100, Math.max(0, p.percent)) : 0;
    const hintParts = [];
    if (book.author) hintParts.push(book.author);
    if (book.format === 'cbz') hintParts.push('CBZ 漫画');
    else if (book.format === 'epub') hintParts.push('EPUB');
    else if (book.format === 'pdf') hintParts.push('PDF');
    else if (book.kind === 'cloud') hintParts.push('云端');
    else hintParts.push('TXT');
    if (percent > 0) hintParts.push(`已读 ${Math.round(percent)}%`);
    items.push({
      id: `book:${book.id}`,
      kind: 'book',
      group: 'book',
      bookId: book.id,
      icon: 'book',
      label: book.name || '未命名',
      hint: hintParts.join(' · '),
      keywords: [book.name, book.author, book.format].filter(Boolean).join(' '),
      recentAt: Number(p.updatedAt || book.addedAt || 0),
    });
  }
  for (const item of NAV_ITEMS) items.push({ ...item, kind: 'nav', group: 'nav' });
  for (const item of ACTION_ITEMS) items.push({ ...item, kind: 'action', group: 'action' });
  return items;
}

/** 默认顺序：导航 → 最近阅读的书籍 → 操作；保持在组内稳定。 */
function defaultOrder(a, b) {
  const rank = { nav: 0, book: 1, action: 2 };
  const diff = (rank[a.kind] ?? 9) - (rank[b.kind] ?? 9);
  if (diff !== 0) return diff;
  if (a.kind === 'book') return (b.recentAt || 0) - (a.recentAt || 0);
  return 0;
}

/** 给一条命令打分；0 表示不匹配。全部词元都必须出现。 */
function scoreItem(item, tokens) {
  if (!tokens.length) return 1;
  const label = String(item.label || '').toLowerCase();
  const keywords = String(item.keywords || '').toLowerCase();
  const hint = String(item.hint || '').toLowerCase();
  let score = 0;
  for (const token of tokens) {
    const inLabel = label.includes(token);
    const inKeywords = keywords.includes(token);
    const inHint = hint.includes(token);
    if (!inLabel && !inKeywords && !inHint) return 0;
    if (label.startsWith(token)) score += 40;
    else if (inLabel) score += 24;
    else if (inKeywords) score += 8;
    else score += 4;
  }
  return score;
}

/** 过滤并排序命令；空查询按默认顺序返回。 */
export function filterCommands(index, query, { limit = 60 } = {}) {
  const items = Array.isArray(index) ? index : [];
  const tokens = tokenizeQuery(query);
  if (!tokens.length) {
    return [...items].sort(defaultOrder).slice(0, limit);
  }
  const scored = [];
  items.forEach((item, position) => {
    const score = scoreItem(item, tokens);
    if (score > 0) scored.push({ item, score, position });
  });
  scored.sort((a, b) => b.score - a.score || a.position - b.position);
  return scored.slice(0, limit).map((entry) => entry.item);
}

/** 把标签按命中词元切片，返回 [{ text, match }]，供 <mark> 高亮。 */
export function highlightSegments(text, query) {
  const value = String(text ?? '');
  const tokens = tokenizeQuery(query);
  if (!value || !tokens.length) return [{ text: value, match: false }];
  const lower = value.toLowerCase();
  const ranges = [];
  for (const token of tokens) {
    let from = 0;
    while (from <= lower.length - token.length) {
      const hit = lower.indexOf(token, from);
      if (hit < 0) break;
      ranges.push([hit, hit + token.length]);
      from = hit + token.length;
    }
  }
  if (!ranges.length) return [{ text: value, match: false }];
  ranges.sort((a, b) => a[0] - b[0]);
  const merged = [];
  for (const range of ranges) {
    const last = merged[merged.length - 1];
    if (last && range[0] <= last[1]) last[1] = Math.max(last[1], range[1]);
    else merged.push([range[0], range[1]]);
  }
  const out = [];
  let cursor = 0;
  for (const [start, end] of merged) {
    if (start > cursor) out.push({ text: value.slice(cursor, start), match: false });
    out.push({ text: value.slice(start, end), match: true });
    cursor = end;
  }
  if (cursor < value.length) out.push({ text: value.slice(cursor), match: false });
  return out;
}
