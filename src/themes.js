/**
 * 主题令牌。
 *
 * 内置主题真正生效的是 CSS 里的 [data-theme='…'] 区块，即 src/design/tokens.css
 * —— 那是唯一的真相来源。这里保留一份同样的令牌，一是为了给设置页和阅读面板
 * 画预览卡（预览卡要显示真实的强调色，不能是另一个配色），二是给自定义主题
 * 做运行时注入。运行时注入写在 <html> 的行内样式上，优先级最高，
 * 所以对内置主题也能覆盖。
 *
 * ⚠ 两份必须保持一致：改 tokens.css 之后要同步这里，并跑 `npm run check:theme`
 *   （tools/_theme-sync.mjs）核对，否则预览卡会和实际主题对不上。
 */

export const THEME_TOKEN_KEYS = [
  'bg',
  'bgElevated',
  'bgSunken',
  'bgHover',
  'text',
  'textSoft',
  'textFaint',
  'line',
  'accent',
  'accentSoft',
  'accentContrast',
  'sheetBg',
  'toolbarBg',
];

/** 令牌名 → CSS 变量名（行内注入时用 --kebab-case） */
export const TOKEN_TO_VAR = {
  bg: '--bg',
  bgElevated: '--bg-elevated',
  bgSunken: '--bg-sunken',
  bgHover: '--bg-hover',
  text: '--text',
  textSoft: '--text-soft',
  textFaint: '--text-faint',
  line: '--line',
  accent: '--accent',
  accentSoft: '--accent-soft',
  accentContrast: '--accent-contrast',
  sheetBg: '--sheet-bg',
  toolbarBg: '--toolbar-bg',
};

export const BUILTIN_THEMES = [
  {
    id: 'paper',
    label: '纸本',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f3efe6',
      bgElevated: '#faf7f1',
      bgSunken: '#e7e0d2',
      bgHover: 'rgba(42, 36, 28, 0.05)',
      text: '#2a241c',
      textSoft: '#5c5348',
      textFaint: '#7a7166',
      line: 'rgba(42, 36, 28, 0.12)',
      accent: '#8c4a2f',
      accentSoft: 'rgba(140, 74, 47, 0.1)',
      accentContrast: '#faf7f1',
      sheetBg: '#f7f3eb',
      toolbarBg: '#f3efe6',
    },
  },
  {
    id: 'sepia',
    label: '旧书',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#efe6d4',
      bgElevated: '#f6efe2',
      bgSunken: '#e2d5be',
      bgHover: 'rgba(61, 52, 40, 0.05)',
      text: '#3d3428',
      textSoft: '#655848',
      textFaint: '#7d7060',
      line: 'rgba(61, 52, 40, 0.12)',
      accent: '#8a5a32',
      accentSoft: 'rgba(138, 90, 50, 0.1)',
      accentContrast: '#f6efe2',
      sheetBg: '#f3ebdc',
      toolbarBg: '#efe6d4',
    },
  },
  {
    id: 'night',
    label: '夜间',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#1a1814',
      bgElevated: '#24211c',
      bgSunken: '#12110e',
      bgHover: 'rgba(235, 228, 216, 0.06)',
      text: '#ebe4d8',
      textSoft: '#b3aa9c',
      textFaint: '#8f8678',
      line: 'rgba(235, 228, 216, 0.12)',
      accent: '#d4a574',
      accentSoft: 'rgba(212, 165, 116, 0.14)',
      accentContrast: '#1a1814',
      sheetBg: '#24211c',
      toolbarBg: '#1a1814',
    },
  },
  {
    id: 'forest',
    label: '松烟',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#161814',
      bgElevated: '#1f231c',
      bgSunken: '#10120e',
      bgHover: 'rgba(226, 230, 216, 0.055)',
      text: '#e2e6d8',
      textSoft: '#a8ae9c',
      textFaint: '#868c7c',
      line: 'rgba(226, 230, 216, 0.11)',
      accent: '#c4b07a',
      accentSoft: 'rgba(196, 176, 122, 0.13)',
      accentContrast: '#161814',
      sheetBg: '#1f231c',
      toolbarBg: '#161814',
    },
  },
  {
    id: 'ivory',
    label: '象牙',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f6f3ec',
      bgElevated: '#fcfaf6',
      bgSunken: '#ebe6db',
      bgHover: 'rgba(36, 32, 26, 0.045)',
      text: '#24201a',
      textSoft: '#585146',
      textFaint: '#746c60',
      line: 'rgba(36, 32, 26, 0.1)',
      accent: '#7a4e32',
      accentSoft: 'rgba(122, 78, 50, 0.09)',
      accentContrast: '#fcfaf6',
      sheetBg: '#f8f5ef',
      toolbarBg: '#f6f3ec',
    },
  },
  {
    id: 'graphite',
    label: '石墨',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#1c1b19',
      bgElevated: '#262522',
      bgSunken: '#141311',
      bgHover: 'rgba(230, 226, 218, 0.055)',
      text: '#e6e2da',
      textSoft: '#aea89c',
      textFaint: '#8a8478',
      line: 'rgba(230, 226, 218, 0.11)',
      accent: '#c9a27a',
      accentSoft: 'rgba(201, 162, 122, 0.13)',
      accentContrast: '#1c1b19',
      sheetBg: '#262522',
      toolbarBg: '#1c1b19',
    },
  },
  {
    id: 'ink',
    label: '墨色',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#12110f',
      bgElevated: '#1b1a17',
      bgSunken: '#0c0b0a',
      bgHover: 'rgba(232, 226, 214, 0.05)',
      text: '#e8e2d6',
      textSoft: '#aea696',
      textFaint: '#888074',
      line: 'rgba(232, 226, 214, 0.11)',
      accent: '#c9a06a',
      accentSoft: 'rgba(201, 160, 106, 0.13)',
      accentContrast: '#12110f',
      sheetBg: '#1b1a17',
      toolbarBg: '#12110f',
    },
  },
  {
    id: 'terracotta',
    label: '陶土',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f1ebe3',
      bgElevated: '#f8f3ec',
      bgSunken: '#e4d9cc',
      bgHover: 'rgba(48, 36, 28, 0.045)',
      text: '#30241c',
      textSoft: '#5e5046',
      textFaint: '#7a6a5e',
      line: 'rgba(48, 36, 28, 0.11)',
      accent: '#9a4b32',
      accentSoft: 'rgba(154, 75, 50, 0.1)',
      accentContrast: '#f8f3ec',
      sheetBg: '#f5efe7',
      toolbarBg: '#f1ebe3',
    },
  },
  {
    id: 'taupe',
    label: '亚麻',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f0ece6',
      bgElevated: '#f7f4ef',
      bgSunken: '#e3ddd4',
      bgHover: 'rgba(40, 36, 32, 0.045)',
      text: '#282420',
      textSoft: '#58524a',
      textFaint: '#746e66',
      line: 'rgba(40, 36, 32, 0.1)',
      accent: '#6f5340',
      accentSoft: 'rgba(111, 83, 64, 0.09)',
      accentContrast: '#f7f4ef',
      sheetBg: '#f4f0ea',
      toolbarBg: '#f0ece6',
    },
  },
  {
    id: 'olive',
    label: '橄榄',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f1f0e8',
      bgElevated: '#f8f7f1',
      bgSunken: '#e4e3d6',
      bgHover: 'rgba(36, 38, 28, 0.045)',
      text: '#24261c',
      textSoft: '#545648',
      textFaint: '#6e7062',
      line: 'rgba(36, 38, 28, 0.1)',
      accent: '#5c6238',
      accentSoft: 'rgba(92, 98, 56, 0.1)',
      accentContrast: '#f8f7f1',
      sheetBg: '#f5f4ed',
      toolbarBg: '#f1f0e8',
    },
  },
];

const COLOR_RE = /^(#[0-9a-f]{3,8}|rgba?\([^)]*\)|hsla?\([^)]*\)|[a-z]+)$/i;

export function normalizeTheme(raw, { builtin = false } = {}) {
  if (!raw || typeof raw !== 'object') return null;
  const id = String(raw.id || '').trim().toLowerCase();
  if (!/^[a-z0-9][a-z0-9-]{1,40}$/.test(id)) return null;
  const label = String(raw.label || raw.name || id).slice(0, 24);
  const tone = raw.tone === 'dark' ? 'dark' : 'light';
  const tokens = {};
  for (const key of THEME_TOKEN_KEYS) {
    const value = raw.tokens?.[key];
    if (typeof value === 'string' && COLOR_RE.test(value.trim())) tokens[key] = value.trim();
  }
  if (!tokens.bg || !tokens.text) return null;
  tokens.accent = tokens.accent || '#007aff';
  tokens.accentContrast = tokens.accentContrast || (tone === 'dark' ? '#000000' : '#ffffff');
  tokens.bgElevated = tokens.bgElevated || tokens.bg;
  tokens.bgSunken = tokens.bgSunken || tokens.bg;
  tokens.bgHover = tokens.bgHover || (tone === 'dark' ? 'rgba(255,255,255,0.1)' : 'rgba(0,0,0,0.06)');
  tokens.textSoft = tokens.textSoft || tokens.text;
  tokens.textFaint = tokens.textFaint || tokens.textSoft;
  tokens.line = tokens.line || (tone === 'dark' ? 'rgba(255,255,255,0.2)' : 'rgba(0,0,0,0.14)');
  tokens.accentSoft = tokens.accentSoft || tokens.bg;
  tokens.sheetBg = tokens.sheetBg || tokens.bgElevated;
  tokens.toolbarBg = tokens.toolbarBg || tokens.bg;
  return { id, label, tone, builtin, tokens };
}

/** 把主题写到 <html>，自定义主题用外壳主题承载结构性规则（阴影/描边等）。 */
export function applyTheme(theme) {
  if (typeof document === 'undefined') return;
  const theme_ = theme || BUILTIN_THEMES[0];
  const root = document.documentElement;
  const body = document.body;
  const shell = theme_.builtin ? theme_.id : theme_.tone === 'dark' ? 'night' : 'paper';

  for (const el of [root, body]) {
    el.dataset.theme = shell;
    el.dataset.themeId = theme_.id;
    el.dataset.themeTone = theme_.tone;
  }

  if (theme_.builtin) {
    for (const key of THEME_TOKEN_KEYS) root.style.removeProperty(TOKEN_TO_VAR[key]);
    return;
  }
  for (const key of THEME_TOKEN_KEYS) {
    const value = theme_.tokens?.[key];
    if (value) root.style.setProperty(TOKEN_TO_VAR[key], value);
    else root.style.removeProperty(TOKEN_TO_VAR[key]);
  }
}

export function themePreview(theme) {
  const tokens = theme.tokens || {};
  return {
    '--preview-bg': tokens.bg || '#f3efe6',
    '--preview-elevated': tokens.bgElevated || tokens.bg || '#faf7f1',
    '--preview-text': tokens.text || '#2a241c',
    '--preview-accent': tokens.accent || '#8c4a2f',
  };
}

export function themeToJson(theme) {
  return JSON.stringify(
    { id: theme.id, label: theme.label, tone: theme.tone, tokens: theme.tokens },
    null,
    2,
  );
}

export function parseThemeJson(text) {
  try {
    const data = JSON.parse(String(text || ''));
    return normalizeTheme(data);
  } catch {
    return null;
  }
}
