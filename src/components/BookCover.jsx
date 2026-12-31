import { cleanSourceName } from '../utils/text.js';
import { formatPercent } from '../utils/format.js';
import { IconCheck, IconCloud, IconHeart } from './Icons.jsx';

function hashHue(name) {
  let h = 0;
  for (let i = 0; i < name.length; i += 1) h = (h * 31 + name.charCodeAt(i)) % 360;
  return h;
}

const COVER_PALETTES = [
  { a: [231, 36, 80], b: [232, 30, 63], ink: [232, 38, 18] },
  { a: [216, 18, 82], b: [217, 15, 65], ink: [217, 22, 17] },
  { a: [158, 28, 78], b: [160, 24, 59], ink: [160, 32, 17] },
  { a: [345, 36, 84], b: [344, 30, 67], ink: [344, 36, 23] },
  { a: [36, 48, 81], b: [30, 42, 65], ink: [28, 44, 19] },
  { a: [268, 30, 82], b: [272, 26, 65], ink: [270, 32, 19] },
];

export function coverStyle(book) {
  const seed = book.hue ?? hashHue(book.name || 'book');
  const p = COVER_PALETTES[seed % COVER_PALETTES.length];
  return {
    '--cover-a': `hsl(${p.a[0]} ${p.a[1]}% ${p.a[2]}%)`,
    '--cover-b': `hsl(${p.b[0]} ${p.b[1]}% ${p.b[2]}%)`,
    '--cover-ink': `hsl(${p.ink[0]} ${p.ink[1]}% ${p.ink[2]}%)`,
  };
}

export default function BookCover({
  book, coverSrc, percent, finished, selecting, selected, favorite, archived, onOpen,
  interactive = true,
}) {
  const paletteSeed = Math.abs(book.hue ?? hashHue(book.name || 'book')) % COVER_PALETTES.length;
  const displayAuthor = (book.author || (book.kind === 'cloud' ? cleanSourceName(book.sourceName) : book.format || '本地')).trim();
  const edition = book.kind === 'cloud' ? '书源' : (book.format ? String(book.format).toUpperCase() : '本地');
  const titleLength = (book.name || '').length;
  // 角标（书源 / 进度）占据封面顶部两角，此时不再渲染排版版头，避免叠字
  const hasCornerBadges = book.kind === 'cloud' || (percent || 0) > 0;
  const Tag = interactive ? 'button' : 'span';
  return (
    <Tag
      className={`book-cover${coverSrc ? ' has-art' : ' has-generated'}${interactive ? '' : ' is-static'}`}
      style={coverStyle(book)}
      type={interactive ? 'button' : undefined}
      aria-hidden={interactive ? undefined : true}
      aria-label={interactive ? `打开《${book.name}》` : undefined}
      onClick={interactive ? (e) => {
        e.stopPropagation();
        onOpen?.(book);
      } : undefined}
    >
      <span className="cover-spine" />
      {coverSrc && (
        <span className="cover-art">
          <img
            src={coverSrc}
            alt=""
            loading="lazy"
            draggable={false}
            onError={(e) => {
              e.currentTarget.parentElement?.classList.remove('ready');
            }}
          />
        </span>
      )}
      <span className="cover-frame" />
      {coverSrc ? (
        <span className="cover-title">{book.name}</span>
      ) : (
        <span className={`cover-generated variant-${paletteSeed % 3}${titleLength > 12 ? ' is-long' : ''}`}>
          {!hasCornerBadges && (
            <span className="cover-generated-top">
              <span>{edition}</span>
              <span className="cover-generated-mark">F</span>
            </span>
          )}
          <span className="cover-generated-rule" aria-hidden="true" />
          <span className="cover-generated-title">{book.name}</span>
          <span className="cover-generated-author">{displayAuthor}</span>
        </span>
      )}
      <span className="cover-shine" />
      {selecting && selected && (
        <span className="cover-check" role="img" aria-label="已选中">
          <IconCheck size={13} />
        </span>
      )}
      {book.kind === 'cloud' && (
        <span className="cover-cloud" title={`来自书源：${cleanSourceName(book.sourceName)}`}>
          <IconCloud size={12} />
          书源
        </span>
      )}
      {percent > 0 && (
        <span className={`cover-badge${finished ? ' finished' : ''}`}>
          {finished ? '已读完' : formatPercent(percent)}
        </span>
      )}
      {favorite && <span className="cover-favorite" title="已收藏"><IconHeart size={12} /></span>}
      {archived && <span className="cover-archived">已归档</span>}
    </Tag>
  );
}
