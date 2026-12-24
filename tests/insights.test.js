import { describe, expect, it } from 'vitest';
import { buildReadingInsights, dayKey, libraryMetaFor, recordReadingTime } from '../src/utils/insights.js';

describe('reading insights', () => {
  it('aggregates totals, completion and daily activity', () => {
    const now = new Date(2026, 11, 25, 12).getTime();
    const books = [{ id: 'a' }, { id: 'b' }, { id: 'c' }];
    const progress = {
      a: { percent: 100, totalSeconds: 120, dailySeconds: { [dayKey(now)]: 60 } },
      b: { percent: 40, totalSeconds: 300, dailySeconds: { [dayKey(now - 86400000)]: 120 } },
      c: { percent: 0, totalSeconds: 30 },
    };
    const result = buildReadingInsights(books, progress, now);
    expect(result.totalSeconds).toBe(450);
    expect(result.finished).toBe(1);
    expect(result.reading).toBe(1);
    expect(result.average).toBe(47);
    expect(result.weekSeconds).toBe(180);
    expect(result.streak).toBe(2);
    expect(result.week).toHaveLength(7);
    expect(result.week[6].seconds).toBe(60);
  });

  it('surfaces the most recently touched books', () => {
    const books = [{ id: 'a', name: 'A' }, { id: 'b', name: 'B' }];
    const progress = {
      a: { percent: 20, updatedAt: 100 },
      b: { percent: 120, updatedAt: 300 },
    };
    const result = buildReadingInsights(books, progress, Date.now());
    expect(result.recent[0]).toMatchObject({ id: 'b', name: 'B', percent: 100, updatedAt: 300 });
    expect(result.recent[1].id).toBe('a');
  });

  it('is empty and safe for new shelves', () => {
    const result = buildReadingInsights([], {}, Date.now());
    expect(result.totalSeconds).toBe(0);
    expect(result.average).toBe(0);
    expect(result.streak).toBe(0);
    expect(result.week.every((item) => item.seconds === 0)).toBe(true);
  });

  it('records seconds without discarding progress', () => {
    const next = recordReadingTime({ a: { percent: 40, dailySeconds: { old: 10 } } }, 'a', 35, 'today');
    expect(next.a.percent).toBe(40);
    expect(next.a.totalSeconds).toBe(35);
    expect(next.a.dailySeconds).toEqual({ old: 10, today: 35 });
    expect(recordReadingTime({ a: { percent: 40 } }, 'fresh', 35, 'today')).toMatchObject({
      a: { percent: 40 },
      fresh: { totalSeconds: 35, dailySeconds: { today: 35 } },
    });
  });

  it('normalizes optional library metadata', () => {
    expect(libraryMetaFor({}, 'x')).toEqual({ favorite: false, archived: false, tags: [] });
    expect(libraryMetaFor({ x: { favorite: 1, tags: [' 诗', '', 3] } }, 'x')).toEqual({ favorite: true, archived: false, tags: ['诗'] });
  });
});
