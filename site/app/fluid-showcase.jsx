import { Suspense, lazy, useState } from 'react';

const pieces = [
  ['Shape Morph', '品牌形状柔性变形', lazy(() => import('./fluid/registry/shape-morph/demo.tsx')), 'Metamorph'],
  ['Icon Morph', '图标状态连续过渡', lazy(() => import('./fluid/registry/icon-morph/demo.tsx')), 'Metamorph'],
  ['Menu Morph', '菜单展开与收拢', lazy(() => import('./fluid/registry/menu-morph/demo.tsx')), 'Metamorph'],
  ['Morph Dialog', '从触发位置展开的对话框', lazy(() => import('./fluid/registry/morph-dialog/demo.tsx')), 'Metamorph'],
  ['Morph Button', '提交状态的弹性反馈', lazy(() => import('./fluid/registry/morph-button/demo.tsx')), 'Metamorph'],
  ['Copy Morph', '复制成功的形态反馈', lazy(() => import('./fluid/registry/copy-morph/demo.tsx')), 'Metamorph'],
  ['Morph Loader', '加载完成时变形收束', lazy(() => import('./fluid/registry/morph-loader/demo.tsx')), 'Metamorph'],
  ['Segmented Picker', '键盘可操作的选项切换', lazy(() => import('./fluid/registry/segmented-picker/demo.tsx')), 'Controls'],
  ['Pill Tabs', '连贯的胶囊式标签', lazy(() => import('./fluid/registry/pill-tabs/demo.tsx')), 'Controls'],
  ['Spring Switch', '带弹簧反馈的开关', lazy(() => import('./fluid/registry/spring-switch/demo.tsx')), 'Controls'],
  ['Spring Button', '轻量弹性按钮', lazy(() => import('./fluid/registry/spring-button/demo.tsx')), 'Controls'],
  ['Stat Counter', '数字递变', lazy(() => import('./fluid/registry/stat-counter/demo.tsx')), 'Data'],
  ['Spring Bars', '弹簧柱状图', lazy(() => import('./fluid/registry/spring-bars/demo.tsx')), 'Data'],
  ['Area Morph', '面积图形态切换', lazy(() => import('./fluid/registry/area-morph/demo.tsx')), 'Data'],
  ['Progress Ring', '进度环动画', lazy(() => import('./fluid/registry/progress-ring/demo.tsx')), 'Data'],
  ['Donut Morph', '环形图数据变化', lazy(() => import('./fluid/registry/donut-morph/demo.tsx')), 'Data'],
];

function PieceCard({ piece, index }) {
  const [open, setOpen] = useState(false);
  const [name, description, Demo, family] = piece;
  return (
    <article className={`piece-card ${open ? 'is-open' : ''}`}>
      <div className="piece-card__top">
        <span className="piece-card__index">{String(index + 1).padStart(2, '0')}</span>
        <span className="piece-card__family">{family}</span>
      </div>
      <h3>{name}</h3>
      <p>{description}</p>
      <div className="piece-card__stage" aria-live="polite">
        {open ? <Suspense fallback={<span className="piece-card__loading">载入交互…</span>}><Demo /></Suspense> : <span className="piece-card__ghost" aria-hidden="true">↗</span>}
      </div>
      <button className="piece-card__try" type="button" aria-expanded={open} onClick={() => setOpen((value) => !value)}>
        {open ? '收起交互' : '试一下'} <span aria-hidden="true">{open ? '−' : '+'}</span>
      </button>
    </article>
  );
}

export default function FluidShowcase() {
  return (
    <div className="piece-grid">
      {pieces.map((piece, index) => <PieceCard key={piece[0]} piece={piece} index={index} />)}
    </div>
  );
}
