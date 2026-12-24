/**
 * Local reading insights derived from persisted progress. Read time is only
 * counted while a reading surface is visible; no server-side telemetry.
 */
export function dayKey(ts) {
  const d = new Date(ts);
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${m}-${day}`;
}

export function buildReadingInsights(books, progress, now = Date.now()) {
  const totalSeconds = books.reduce((sum, book) => sum + Math.max(0, Number(progress[book.id]?.totalSeconds) || 0), 0);
  const finished = books.filter((book) => (Number(progress[book.id]?.percent) || 0) >= 99.5).length;
  const reading = books.filter((book) => {
    const p = Number(progress[book.id]?.percent) || 0;
    return p > 0 && p < 99.5;
  }).length;
  const average = books.length
    ? Math.round(books.reduce((sum, book) => sum + Math.max(0, Number(progress[book.id]?.percent) || 0), 0) / books.length)
    : 0;
  const days = Array.from({ length: 7 }, (_, offset) => {
    const ts = now - (6 - offset) * 86400000;
    return { date: dayKey(ts), seconds: 0 };
  });
  const byDay = new Map(days.map((item) => [item.date, item]));
  for (const book of books) {
    const daily = progress[book.id]?.dailySeconds;
    if (!daily || typeof daily !== 'object') continue;
    for (const [key, value] of Object.entries(daily)) {
      const item = byDay.get(key);
      if (item) item.seconds += Math.max(0, Number(value) || 0);
    }
  }
  let streak = 0;
  for (let offset = 0; offset < 365; offset += 1) {
    const key = dayKey(now - offset * 86400000);
    let seconds = 0;
    for (const book of books) seconds += Math.max(0, Number(progress[book.id]?.dailySeconds?.[key]) || 0);
    if (seconds <= 0) break;
    streak += 1;
  }
  const weekSeconds = days.reduce((sum, item) => sum + item.seconds, 0);
  const recent = books
    .map((book) => ({
      id: book.id,
      name: book.name,
      percent: Math.round(Math.max(0, Math.min(100, Number(progress[book.id]?.percent) || 0))),
      updatedAt: Number(progress[book.id]?.updatedAt) || 0,
    }))
    .filter((item) => item.updatedAt > 0)
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .slice(0, 3);
  return { totalSeconds, finished, reading, average, streak, weekSeconds, week: days, recent };
}

/** Add active reading seconds to one book without losing older daily buckets. */
export function recordReadingTime(progress, bookId, seconds, key = dayKey(Date.now())) {
  const add = Math.max(0, Math.floor(Number(seconds) || 0));
  if (!bookId || !add) return progress;
  const prev = progress?.[bookId];
  return {
    ...progress,
    [bookId]: {
      ...(prev || {}),
      totalSeconds: Math.max(0, Number(prev?.totalSeconds) || 0) + add,
      dailySeconds: {
        ...(prev?.dailySeconds && typeof prev.dailySeconds === 'object' ? prev.dailySeconds : {}),
        [key]: Math.max(0, Number(prev?.dailySeconds?.[key]) || 0) + add,
      },
    },
  };
}

const LIBRARY_META_KEY = 'folio:library-meta';
const SHELF_ORDER_KEY = 'folio:shelf-order';

/** Persisted manual shelf order (book ids). Kept separate from books.json. */
export function readShelfOrder() {
  try {
    const raw = JSON.parse(localStorage.getItem(SHELF_ORDER_KEY) || '[]');
    return Array.isArray(raw) ? raw.filter((id) => typeof id === 'string') : [];
  } catch {
    return [];
  }
}

export function writeShelfOrder(ids) {
  const clean = Array.isArray(ids) ? ids.filter((id) => typeof id === 'string') : [];
  try {
    localStorage.setItem(SHELF_ORDER_KEY, JSON.stringify(clean));
  } catch {
    /* storage may be unavailable in private mode */
  }
  return clean;
}

export function readLibraryMeta() {
  try {
    const raw = JSON.parse(localStorage.getItem(LIBRARY_META_KEY) || '{}');
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return {};
    return raw;
  } catch {
    return {};
  }
}

export function libraryMetaFor(map, id) {
  const item = map?.[id];
  return {
    favorite: Boolean(item?.favorite),
    archived: Boolean(item?.archived),
    tags: Array.isArray(item?.tags)
      ? item.tags.filter((tag) => typeof tag === 'string' && tag.trim()).map((tag) => tag.trim()).slice(0, 8)
      : [],
  };
}

export function writeLibraryMeta(id, patch) {
  const all = readLibraryMeta();
  const next = { ...libraryMetaFor(all, id), ...(patch || {}) };
  if (!next.favorite && !next.archived && !(next.tags?.length)) delete all[id];
  else all[id] = next;
  try {
    localStorage.setItem(LIBRARY_META_KEY, JSON.stringify(all));
  } catch {
    /* storage may be unavailable in private mode */
  }
  return all;
}
