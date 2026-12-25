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
    label: '浅色',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f5f7fa',
      bgElevated: '#ffffff',
      bgSunken: '#e9edf3',
      bgHover: 'rgba(15, 23, 42, 0.045)',
      text: '#111827',
      textSoft: '#4b5563',
      textFaint: '#6b7280',
      line: 'rgba(15, 23, 42, 0.1)',
      accent: '#2563eb',
      accentSoft: 'rgba(37, 99, 235, 0.09)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(255, 255, 255, 0.92)',
      toolbarBg: 'rgba(245, 247, 250, 0.9)',
    },
  },
  {
    id: 'sepia',
    label: '薄雾',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#eef2f6',
      bgElevated: '#f8fafc',
      bgSunken: '#e2e8f0',
      bgHover: 'rgba(15, 23, 42, 0.04)',
      text: '#172033',
      textSoft: '#526074',
      textFaint: '#6b7a90',
      line: 'rgba(15, 23, 42, 0.09)',
      accent: '#3b6fd4',
      accentSoft: 'rgba(59, 111, 212, 0.09)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(248, 250, 252, 0.93)',
      toolbarBg: 'rgba(238, 242, 246, 0.9)',
    },
  },
  {
    id: 'night',
    label: '深空',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#0b0f16',
      bgElevated: '#141a24',
      bgSunken: '#080b11',
      bgHover: 'rgba(226, 232, 240, 0.06)',
      text: '#e8edf5',
      textSoft: '#9aa7ba',
      textFaint: '#7b899d',
      line: 'rgba(226, 232, 240, 0.12)',
      accent: '#5b8cff',
      accentSoft: 'rgba(91, 140, 255, 0.14)',
      accentContrast: '#07101f',
      sheetBg: 'rgba(20, 26, 36, 0.94)',
      toolbarBg: 'rgba(11, 15, 22, 0.92)',
    },
  },
  {
    id: 'forest',
    label: '石板',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#151a1f',
      bgElevated: '#1e252c',
      bgSunken: '#10151a',
      bgHover: 'rgba(226, 232, 240, 0.055)',
      text: '#dde5ec',
      textSoft: '#93a1ae',
      textFaint: '#748391',
      line: 'rgba(226, 232, 240, 0.11)',
      accent: '#6f9bd6',
      accentSoft: 'rgba(111, 155, 214, 0.13)',
      accentContrast: '#0c1218',
      sheetBg: 'rgba(30, 37, 44, 0.94)',
      toolbarBg: 'rgba(21, 26, 31, 0.92)',
    },
  },
  {
    id: 'ivory',
    label: '象牙',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f7f8f6',
      bgElevated: '#ffffff',
      bgSunken: '#ecefeb',
      bgHover: 'rgba(15, 23, 42, 0.04)',
      text: '#18202a',
      textSoft: '#4e5b68',
      textFaint: '#6b7885',
      line: 'rgba(15, 23, 42, 0.09)',
      accent: '#3568c9',
      accentSoft: 'rgba(53, 104, 201, 0.08)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(255, 255, 255, 0.93)',
      toolbarBg: 'rgba(247, 248, 246, 0.9)',
    },
  },
  {
    id: 'graphite',
    label: '石墨',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#181d22',
      bgElevated: '#222931',
      bgSunken: '#12171b',
      bgHover: 'rgba(226, 232, 240, 0.055)',
      text: '#e4e9ef',
      textSoft: '#9aa6b3',
      textFaint: '#7b8896',
      line: 'rgba(226, 232, 240, 0.11)',
      accent: '#6690d6',
      accentSoft: 'rgba(102, 144, 214, 0.13)',
      accentContrast: '#0d1217',
      sheetBg: 'rgba(34, 41, 49, 0.94)',
      toolbarBg: 'rgba(24, 29, 34, 0.92)',
    },
  },
  {
    id: 'ink',
    label: '墨蓝',
    tone: 'dark',
    builtin: true,
    tokens: {
      bg: '#0d121a',
      bgElevated: '#151d28',
      bgSunken: '#080c12',
      bgHover: 'rgba(226, 232, 240, 0.05)',
      text: '#e5ebf3',
      textSoft: '#94a2b5',
      textFaint: '#748398',
      line: 'rgba(226, 232, 240, 0.11)',
      accent: '#7986cb',
      accentSoft: 'rgba(121, 134, 203, 0.13)',
      accentContrast: '#080d16',
      sheetBg: 'rgba(21, 29, 40, 0.94)',
      toolbarBg: 'rgba(13, 18, 26, 0.92)',
    },
  },
  {
    id: 'terracotta',
    label: '银灰',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f0f3f6',
      bgElevated: '#fafbfd',
      bgSunken: '#e4e9ef',
      bgHover: 'rgba(15, 23, 42, 0.04)',
      text: '#17202b',
      textSoft: '#4f5c6b',
      textFaint: '#6d7a89',
      line: 'rgba(15, 23, 42, 0.09)',
      accent: '#3d70cc',
      accentSoft: 'rgba(61, 112, 204, 0.08)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(250, 251, 253, 0.93)',
      toolbarBg: 'rgba(240, 243, 246, 0.9)',
    },
  },
  {
    id: 'taupe',
    label: '冷银',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#eff1f4',
      bgElevated: '#fafbfc',
      bgSunken: '#e3e7ec',
      bgHover: 'rgba(15, 23, 42, 0.04)',
      text: '#19212c',
      textSoft: '#515e6c',
      textFaint: '#6f7c8a',
      line: 'rgba(15, 23, 42, 0.09)',
      accent: '#456fb8',
      accentSoft: 'rgba(69, 111, 184, 0.08)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(250, 251, 252, 0.93)',
      toolbarBg: 'rgba(239, 241, 244, 0.9)',
    },
  },
  {
    id: 'olive',
    label: '薄冰',
    tone: 'light',
    builtin: true,
    tokens: {
      bg: '#f1f4f6',
      bgElevated: '#fbfcfd',
      bgSunken: '#e6ebef',
      bgHover: 'rgba(15, 23, 42, 0.04)',
      text: '#18212b',
      textSoft: '#505e6b',
      textFaint: '#6e7b88',
      line: 'rgba(15, 23, 42, 0.09)',
      accent: '#3976b4',
      accentSoft: 'rgba(57, 118, 180, 0.08)',
      accentContrast: '#ffffff',
      sheetBg: 'rgba(251, 252, 253, 0.93)',
      toolbarBg: 'rgba(241, 244, 246, 0.9)',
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
    '--preview-bg': tokens.bg || '#f2f2f7',
    '--preview-elevated': tokens.bgElevated || tokens.bg || '#ffffff',
    '--preview-text': tokens.text || '#000000',
    '--preview-accent': tokens.accent || '#007aff',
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