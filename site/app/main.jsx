import { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import FluidShowcase from './fluid-showcase.jsx';
import './fluid/motion-theme.css';
import './styles.css';

const releasesUrl = 'https://api.github.com/repos/flulwh/folio/releases?per_page=30';
const fallbackReleases = 'https://github.com/flulwh/folio/releases';

function BookStage() {
  const canvasRef = useRef(null);
  useEffect(() => {
    if (!canvasRef.current) return undefined;
    let active = true;
    let stage;
    import('../scene.js').then(({ mountBookStage }) => {
      if (!active || !canvasRef.current) return;
      stage = mountBookStage(canvasRef.current, {
        title: 'FOLIO',
        kicker: 'LOCAL FIRST READING SYSTEM',
        tagline: 'Read anywhere · sync locally',
        author: 'FLULWH',
        year: 'MMXXVI',
        record: 'Edition 01',
        cover: '#18324d',
        accent: '#aabbd0',
      });
    }).catch(() => {});
    return () => { active = false; stage?.destroy?.(); };
  }, []);
  return <div className="book-stage"><canvas ref={canvasRef} aria-hidden="true" /><div className="book-stage__fallback" aria-hidden="true"><div className="book-mock"><span>FOLIO</span><small>LOCAL EDITION · 2026</small></div></div><span className="book-stage__orbit">THE LOCAL READING SYSTEM<br />VOL. 01 / 2026</span></div>;
}

function Header() {
  const [open, setOpen] = useState(false);
  const links = [['理念', '#manifesto'], ['同步', '#sync'], ['体验', '#experience'], ['界面', '#interface'], ['下载', '#download']];
  return <header className={`site-header ${open ? 'is-open' : ''}`}><a className="wordmark" href="#top" aria-label="Folio 首页"><span className="wordmark__glyph">F</span><span>Folio<small>READING, KEPT PERSONAL</small></span></a><nav className="site-nav" id="site-nav" aria-label="主导航">{links.map(([label, href], index) => <a key={href} href={href}><i>{String(index + 1).padStart(2, '0')}</i>{label}</a>)}</nav><div className="header-actions"><a className="header-author" href="https://flulwh.github.io/">作者主页 <span aria-hidden="true">↗</span></a><a className="header-github" href="https://github.com/flulwh/folio" target="_blank" rel="noreferrer">GitHub <span aria-hidden="true">↗</span></a></div><button className="nav-toggle" type="button" aria-label={open ? '关闭导航' : '打开导航'} aria-expanded={open} aria-controls="site-nav" onClick={() => setOpen((value) => !value)}><span /><span /></button></header>;
}

function App() {
  const [releases, setReleases] = useState({ desktop: null, android: null });
  const [font, setFont] = useState('serif');
  const [fontSize, setFontSize] = useState(19);
  const [leading, setLeading] = useState(1.8);
  const [night, setNight] = useState(false);
  const year = new Date().getFullYear();

  useEffect(() => {
    const controller = new AbortController();
    fetch(releasesUrl, { signal: controller.signal })
      .then((response) => response.ok ? response.json() : Promise.reject(new Error('Release API unavailable')))
      .then((list) => {
        if (!Array.isArray(list)) return;
        const desktop = list.find((release) => !release.draft && /^v\d/.test(release.tag_name));
        const android = list.find((release) => !release.draft && /^android-/.test(release.tag_name));
        setReleases({
          desktop: desktop ? { version: desktop.tag_name.slice(1), url: desktop.html_url } : null,
          android: android ? { version: android.tag_name.replace(/^android-/, ''), url: android.assets?.find((asset) => /\.apk$/i.test(asset.name))?.browser_download_url || android.html_url } : null,
        });
      }).catch(() => {});
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const nodes = document.querySelectorAll('[data-reveal]');
    const motionReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (motionReduced || !('IntersectionObserver' in window)) { nodes.forEach((node) => node.classList.add('is-visible')); return undefined; }
    const observer = new IntersectionObserver((entries) => entries.forEach((entry) => { if (entry.isIntersecting) { entry.target.classList.add('is-visible'); observer.unobserve(entry.target); } }), { threshold: 0.12 });
    nodes.forEach((node) => observer.observe(node));
    return () => observer.disconnect();
  }, []);

  const typeFace = font === 'serif' ? 'var(--font-reading)' : font === 'sans' ? 'var(--font-ui)' : 'var(--font-mono)';

  return <div className="folio-site">
    <a className="skip-link" href="#main">跳到主要内容</a>
    <Header />
    <main id="main">
      <section className="hero section-wrap" id="top">
        <div className="hero-copy" data-reveal>
          <p className="eyebrow"><span className="eyebrow__line" /> LOCAL READING SYSTEM <span>WINDOWS / ANDROID</span></p>
          <h1>读书，<br /><em>留在自己手里。</em></h1>
          <p className="hero-lede">Folio 是一套本地优先的双端阅读器。书架在你的硬盘，进度只在同一个 Wi-Fi 里交换。没有账号，也不需要云端。</p>
          <div className="hero-actions"><a className="button button--ink" href={releases.desktop?.url || fallbackReleases} id="dl-win"><span className="platform-mark">W</span><span>获取 Windows 版<small>{releases.desktop ? `v${releases.desktop.version} · Windows 10 / 11` : 'Windows 10 / 11'}</small></span><b aria-hidden="true">↗</b></a><a className="button button--outline" href={releases.android?.url || fallbackReleases} id="dl-android"><span className="platform-mark platform-mark--android">A</span><span>获取 Android 版<small>{releases.android ? `Android 8.0+ · ${releases.android.version}` : 'Android 8.0+'}</small></span><b aria-hidden="true">↗</b></a></div>
          <div className="hero-proof"><span>FREE &amp; OPEN SOURCE</span><span>MIT LICENSE</span><span>NO ACCOUNT</span></div>
        </div>
        <BookStage />
        <div className="hero-index"><span>01</span><span>PERSONAL LIBRARY<br />ON YOUR TERMS</span></div>
      </section>

      <section className="manifesto" id="manifesto"><div className="section-wrap manifesto-grid"><p className="section-kicker">00 / THE PRINCIPLE</p><div data-reveal><h2>书是你的。<br /><span>记录也是。</span></h2><p>不做信息流，不做推荐算法，也不把阅读变成一项订阅。打开 Folio 是书架，合上 Folio 还是书架。你的设置与阅读记录以本地文件保存，可以查看、备份、带走。</p></div><div className="manifesto-aside"><span>YOUR BOOKS</span><span>YOUR DEVICE</span><span>YOUR PACE</span></div></div></section>

      <section className="sync-section section-wrap" id="sync"><div className="section-heading" data-reveal><p className="section-kicker">01 / A PRIVATE CONNECTION</p><h2>同步，<br />不经过服务器。</h2><p>设备在同一个网络里，阅读进度就能找到彼此。</p></div><div className="sync-content"><div className="sync-visual" data-reveal><div className="sync-device sync-device--desktop"><span className="device-label">DESKTOP / WINDOWS</span><span className="device-icon">F</span><strong>本地书架</strong><small>你的书 · 你的磁盘</small><span className="device-meta">128 BOOKS / OFFLINE</span></div><div className="sync-link"><span className="sync-link__pulse" /><span>同一 Wi-Fi</span><i>────────↗</i></div><div className="sync-device sync-device--phone"><span className="device-label">MOBILE / ANDROID</span><span className="device-icon device-icon--phone">F</span><strong>独立阅读</strong><small>书籍 · 笔记 · 进度</small><span className="device-meta">DIRECT / ENCRYPTED CODE</span></div></div><div className="sync-steps"><p>设置一次，之后设备连上同一个网络就会自动对齐。</p><ol><li><b>01</b><span><strong>开启局域网面板</strong><small>桌面端生成一个访问地址和一次性访问码。</small></span></li><li><b>02</b><span><strong>在手机端连接</strong><small>填入地址与访问码，或搜索同一网络的桌面端。</small></span></li><li><b>03</b><span><strong>继续读下去</strong><small>同步书架、进度、书签和阅读痕迹；书籍可选传输。</small></span></li></ol></div></div></section>

      <section className="features-section" id="features"><div className="section-wrap"><div className="section-heading section-heading--row" data-reveal><div><p className="section-kicker">02 / MADE TO READ</p><h2>让阅读回到<br />它该有的样子。</h2></div><p>一个安静的书架、一套可靠的阅读工具。你决定书从哪里来、数据留在哪里。</p></div><div className="feature-grid"><article className="feature feature--large" data-reveal><span>01 / LOCAL FIRST</span><div className="feature-symbol feature-symbol--shelf"><i /><i /><i /><i /></div><h3>本地优先</h3><p>书籍和阅读记录存在本地。断网时，依然可以打开、阅读、标记和整理。</p><b>BOOKS ON DISK</b></article><article className="feature" data-reveal><span>02 / TYPE</span><div className="feature-type">Aa<span>字</span></div><h3>字体与纸色</h3><p>自选字体、字号、行距和纸色，让长时间阅读更舒服。</p></article><article className="feature" data-reveal><span>03 / NATIVE</span><div className="feature-symbol feature-symbol--device"><i /><i /></div><h3>双端独立</h3><p>Windows 与 Android 都能单独导入、管理和阅读。</p></article><article className="feature" data-reveal><span>04 / SANDBOX</span><div className="feature-symbol feature-symbol--shield">◇</div><h3>书源隔离运行</h3><p>书源在独立进程解析，失败时不会拖垮主界面。</p></article><article className="feature feature--wide" data-reveal><span>05 / COMICS &amp; TEXT</span><div className="feature-comic"><i /><i /><i /><i /></div><h3>文字与漫画都能读</h3><p>EPUB、PDF、TXT、CBZ。竖向或横向阅读，进度各自记住。</p></article><article className="feature" data-reveal><span>06 / NO ACCOUNT</span><div className="feature-symbol feature-symbol--zero">0</div><h3>没有账号</h3><p>无订阅、无埋点、无云端依赖。MIT 开源，免费使用。</p></article></div></div></section>

      <section className="fluid-section" id="experience"><div className="section-wrap"><div className="section-heading section-heading--row" data-reveal><div><p className="section-kicker">03 / MOTION STUDIES</p><h2>细节会回应。<br /><em>不会打扰。</em></h2></div><p>把 Fluid 的形态过渡、春动控制与数据图形用在真正有反馈价值的地方。点开每一格，亲自试试。</p></div><FluidShowcase /><p className="fluid-credit">INTERACTION MATERIALS BY FLUID UI · MIT LICENSE</p></div></section>

      <section className="interface-section section-wrap" id="interface"><div className="section-heading section-heading--row" data-reveal><div><p className="section-kicker">04 / THE INTERFACE</p><h2>实际运行的界面。</h2></div><p>桌面阅读、书架和安卓阅读界面。截图来自 Folio 本身。</p></div><div className="screens-grid"><figure className="screen screen--reader" data-reveal><img src="/folio/assets/reader.png" width="1583" height="922" loading="lazy" decoding="async" alt="Folio 桌面端阅读界面，纸色页面展示中文正文" /><figcaption><b>沉浸阅读</b><span>WINDOWS / READER</span></figcaption></figure><figure className="screen screen--shelf" data-reveal><img src="/folio/assets/bookshelf.png" width="1544" height="988" loading="lazy" decoding="async" alt="Folio 桌面端本地书架界面" /><figcaption><b>本地书架</b><span>WINDOWS / LIBRARY</span></figcaption></figure><figure className="screen screen--android" data-reveal><img src="/folio/assets/android-reader.png" width="1080" height="2160" loading="lazy" decoding="async" alt="Folio 安卓端阅读界面" /><figcaption><b>安卓阅读</b><span>ANDROID / READER</span></figcaption></figure><figure className="screen screen--theme" data-reveal><img src="/folio/assets/themes-appearance.png" width="1600" height="1000" loading="lazy" decoding="async" alt="Folio 外观设置中的字体与纸色选项" /><figcaption><b>阅读偏好</b><span>TYPE / APPEARANCE</span></figcaption></figure></div></section>

      <section className="type-section" id="type"><div className="section-wrap type-layout"><div className="section-heading" data-reveal><p className="section-kicker">05 / YOUR READING SURFACE</p><h2>读起来，<br />要像你的。</h2><p>试着调整字号、行距和字形。纸色与夜间模式也可以即时切换。</p><div className="type-controls"><div className="type-control-group" role="group" aria-label="字体选择">{[['serif', '宋 / Serif'], ['sans', '黑 / Sans'], ['mono', '等宽 / Mono']].map(([key, label]) => <button key={key} className={font === key ? 'is-active' : ''} type="button" aria-pressed={font === key} onClick={() => setFont(key)}>{label}</button>)}</div><label>字号 <strong>{fontSize}px</strong><input type="range" min="16" max="27" value={fontSize} onChange={(event) => setFontSize(Number(event.target.value))} /></label><label>行距 <strong>{leading}</strong><input type="range" min="1.5" max="2.2" step="0.1" value={leading} onChange={(event) => setLeading(Number(event.target.value))} /></label><button className="type-night" type="button" aria-pressed={night} onClick={() => setNight((value) => !value)}>{night ? '切换纸色' : '切换夜间'}</button></div></div><article className={`reading-sample ${night ? 'is-night' : ''}`} style={{ '--sample-font': typeFace, '--sample-size': `${fontSize}px`, '--sample-leading': leading }} data-reveal><div className="reading-sample__top"><span>FOLIO / TYPE SPECIMEN</span><span>01 — 04</span></div><h3>读书，是把时间<br />交还给自己。</h3><p>页边有光，字句有呼吸。你可以慢一点，把一段话读两遍，也可以在它旁边留下一道记号。阅读没有进度表，只有你此刻愿意停留的地方。</p><div className="reading-sample__bottom"><span>字号 {fontSize}px</span><span>行距 {leading}</span><span>{night ? 'NIGHT' : 'PAPER'}</span></div></article></div></section>

      <section className="download-section section-wrap" id="download"><div className="download-panel" data-reveal><div className="download-copy"><p className="section-kicker">06 / TAKE YOUR LIBRARY WITH YOU</p><h2>书架，<br /><em>从你这里开始。</em></h2><p>免费、开源、没有账号。选择你正在使用的设备，直接从 GitHub Releases 获取。</p><div className="download-meta"><span>Windows 10 / 11</span><span>Android 8.0+</span><span>MIT License</span></div></div><div className="download-actions"><a className="download-link download-link--primary" href={releases.desktop?.url || fallbackReleases}><span><small>DESKTOP / WINDOWS</small><b>下载桌面版</b><em>{releases.desktop ? `v${releases.desktop.version} · 安装包 / 便携版 / ZIP` : '安装包 / 便携版 / ZIP'}</em></span><i aria-hidden="true">↗</i></a><a className="download-link" href={releases.android?.url || fallbackReleases}><span><small>MOBILE / ANDROID</small><b>下载 Android 版</b><em>{releases.android ? `${releases.android.version} · 直接安装 APK` : '直接安装 APK'}</em></span><i aria-hidden="true">↗</i></a><a className="release-note" href="https://github.com/flulwh/folio/releases" target="_blank" rel="noreferrer">查看所有版本与更新说明 <span aria-hidden="true">→</span></a></div></div></section>
    </main>
    <footer className="site-footer"><div className="section-wrap footer-main"><a className="wordmark wordmark--footer" href="#top"><span className="wordmark__glyph">F</span><span>Folio<small>READING, KEPT PERSONAL</small></span></a><p>一本书，一个安静的地方。<br />你的数据始终由你掌握。</p><nav aria-label="页脚"><a href="https://github.com/flulwh/folio">GitHub</a><a href="https://flulwh.github.io/">作者主页</a><a href="https://github.com/flulwh/folio/releases">更新日志</a><a href="https://github.com/flulwh/folio/blob/main/LICENSE">MIT License</a></nav></div><div className="section-wrap footer-bottom"><span>© {year} FOLIO CONTRIBUTORS</span><span>LOCAL BY DESIGN · OPEN BY DEFAULT</span><a href="#top">回到顶部 ↑</a></div></footer>
  </div>;
}

createRoot(document.getElementById('root')).render(<App />);
