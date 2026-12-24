import { describe, expect, it } from 'vitest';
import {
  buildCommandIndex,
  filterCommands,
  highlightSegments,
  tokenizeQuery,
} from '../src/utils/commands.js';

describe('tokenizeQuery', () => {
  it('拆分空白并转小写', () => {
    expect(tokenizeQuery('  Hello  WORLD ')).toEqual(['hello', 'world']);
  });

  it('空值返回空数组', () => {
    expect(tokenizeQuery(null)).toEqual([]);
    expect(tokenizeQuery('')).toEqual([]);
  });
});

describe('buildCommandIndex', () => {
  it('书籍带上作者、格式与阅读进度', () => {
    const index = buildCommandIndex(
      [{ id: 'a', name: '三体', author: '刘慈欣', format: 'epub' }],
      { a: { percent: 42.4, updatedAt: 100 } },
    );
    const book = index.find((item) => item.bookId === 'a');
    expect(book).toMatchObject({ label: '三体', hint: '刘慈欣 · EPUB · 已读 42%', recentAt: 100 });
  });

  it('忽略没有 id 的条目并保留内置导航与操作', () => {
    const index = buildCommandIndex([null, { name: '无 id' }]);
    expect(index.some((item) => item.kind === 'book')).toBe(false);
    expect(index.filter((item) => item.kind === 'nav')).toHaveLength(4);
    expect(index.filter((item) => item.kind === 'action')).toHaveLength(1);
  });
});

describe('filterCommands', () => {
  const index = buildCommandIndex(
    [
      { id: 'a', name: '百年孤独', author: '马尔克斯', addedAt: 10 },
      { id: 'b', name: '三体', author: '刘慈欣', addedAt: 20 },
    ],
    { a: { percent: 10, updatedAt: 500 }, b: { percent: 0, updatedAt: 100 } },
  );

  it('空查询按导航、最近书籍、操作排列', () => {
    const result = filterCommands(index, '');
    expect(result.slice(0, 4).every((item) => item.kind === 'nav')).toBe(true);
    expect(result.slice(4, 6).map((item) => item.bookId)).toEqual(['a', 'b']);
    expect(result.at(-1).kind).toBe('action');
  });

  it('多词元必须全部命中', () => {
    expect(filterCommands(index, '三体 刘慈欣')).toHaveLength(1);
    expect(filterCommands(index, '三体 马尔克斯')).toHaveLength(0);
  });

  it('标签前缀命中排在关键词与提示之前', () => {
    const result = filterCommands(index, '设置');
    expect(result[0]).toMatchObject({ view: 'settings' });
  });

  it('支持按关键词搜索导航与导入', () => {
    const result = filterCommands(index, '导入');
    expect(result.some((item) => item.action === 'import')).toBe(true);
  });
});

describe('highlightSegments', () => {
  it('大小写不敏感地切出命中片段', () => {
    expect(highlightSegments('Moon Reader', 'moon')).toEqual([
      { text: 'Moon', match: true },
      { text: ' Reader', match: false },
    ]);
  });

  it('合并重叠命中并保留原文', () => {
    expect(highlightSegments('Foobar', 'foo oob')).toEqual([
      { text: 'Foob', match: true },
      { text: 'ar', match: false },
    ]);
  });

  it('无词元时整段原样返回', () => {
    expect(highlightSegments('三体', '')).toEqual([{ text: '三体', match: false }]);
  });
});
