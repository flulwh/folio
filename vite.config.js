import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const rootDir = path.dirname(fileURLToPath(import.meta.url));
// 版本号只认 package.json 一个来源：Electron 的 app.getVersion() 也读它，
// UI 里的回显通过 define 内联，避免各处硬编码的版本号随发版漂移。
const pkg = JSON.parse(readFileSync(path.join(rootDir, 'package.json'), 'utf8'));

// 手动分包（rollup manualChunks）。
// 出发点来自社区里成熟的做法：把「几乎不变的重依赖」拆成独立 chunk，
// 让首屏 HTML 只拉必需的代码，其余走 HTTP 缓存；并且多个 chunk 可以并行下载。
//
// 之前只有一个 427KB 的 index-*.js，任何一次改动都会让整包缓存失效。
// 拆成 react / motion / vendor 三块之后：
//   - react + react-dom 几乎不变，长期命中缓存
//   - framer-motion 单独成块，动效相关的改动不会牵连 react
//   - 其余第三方库归入 vendor，业务代码改动只让主 chunk 失效
// 生产构建注入的 CSP。
// 只加在 build 产物上：开发模式下 Vite 会内联 react-refresh 预置脚本，
// 严格的 script-src 会把 HMR 打断，所以 dev 不注入。
// file: 是生产页面的加载方式（loadFile），Chromium 对 file:// 的 'self'
// 判定不可靠，必须显式列出；folio-cover / folio-font 是本地封面与字体协议，
// 对应 registerSchemesAsPrivileged 里已经去掉的 bypassCSP。
//
// blob: 是给 EPUB 阅读器留的口子：foliate-js 把每一节正文和插图都转成
// blob URL，塞进 <iframe src="blob:…">；不放开 frame-src，整本书会是空白。
// 只放开 blob:，不放开 http(s)，书的远程资源仍然进不来。
const CSP = [
  "default-src 'self' file:",
  "script-src 'self' file:",
  "style-src 'self' 'unsafe-inline' file: blob:",
  "font-src 'self' file: data: blob: folio-font:",
  "img-src 'self' file: data: blob: https: folio-cover:",
  "media-src 'self' file: data: blob:",
  "connect-src 'self' file:",
  "frame-src 'self' file: blob:",
  "object-src 'none'",
  "base-uri 'none'",
  "form-action 'none'",
].join('; ');

function cspPlugin() {
  return {
    name: 'folio-csp',
    apply: 'build',
    transformIndexHtml() {
      return [
        {
          tag: 'meta',
          attrs: { 'http-equiv': 'Content-Security-Policy', content: CSP },
          injectTo: 'head-prepend',
        },
      ];
    },
  };
}

export default defineConfig({
  plugins: [react(), cspPlugin()],
  base: './',
  root: '.',
  define: {
    __APP_VERSION__: JSON.stringify(pkg.version),
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    // Electron 45 = Chromium 140。写死 target 可以让构建器少做一层降级转译，
    // 产物更小、解析更快（默认还会留一部分兼容代码）。
    target: 'chrome140',
    // 拆包后单块变小，把告警阈值调高以免刷屏
    chunkSizeWarningLimit: 600,
    sourcemap: false,
    cssCodeSplit: true,
    rolldownOptions: {
      output: {
        // Vite 8 底层换成 Rolldown：手动分包从 manualChunks 迁到 codeSplitting.groups。
        // 语义与旧 manualChunks 一致：顺序即优先级，先判更具体的（react-dom 路径里也含 react）。
        codeSplitting: {
          groups: [
            { name: 'react', test: /node_modules[\\/](react-dom|react|scheduler)[\\/]/ },
            { name: 'motion', test: /node_modules[\\/](framer-motion|motion-dom|motion-utils|motion)[\\/]/ },
            // PDF / EPUB 引擎只在打开对应格式时才 import。分开成块：
            // 读 EPUB 不会顺带下载 pdf.js，单块也小于 1MB。
            { name: 'pdf-reader', test: /node_modules[\\/]pdfjs-dist[\\/]/ },
            { name: 'epub-reader', test: /node_modules[\\/]foliate-js[\\/]/ },
            { name: 'vendor', test: /node_modules[\\/]/ },
          ],
        },
        entryFileNames: 'assets/[name]-[hash].js',
        chunkFileNames: 'assets/[name]-[hash].js',
        assetFileNames: 'assets/[name]-[hash][extname]',
      },
    },
  },
  resolve: {
    alias: {
      '@': path.resolve(rootDir, 'src'),
      // foliate-js（git 依赖 readest/foliate-js）内部用别名引 PDF.js；
      // Folio 的 PDF 走自研管线，用 stub 满足静态解析即可（见 src/vendor/pdfjs-stub.js）。
      '@pdfjs/pdf.min.mjs': path.resolve(rootDir, 'src/vendor/pdfjs-stub.js'),
    },
  },
  server: {
    // 截图/分析工具会在 .shots 等目录写文件，vite 的 fs watcher 不该盯着它们
    watch: {
      ignored: ['**/.shots/**', '**/.e2e-data/**', '**/.folio-test-data/**', '**/.logtest/**', '**/edge-prof*/**'],
    },
    // 必须显式绑 IPv4。Vite 的默认 host 是 'localhost'，在 Node 18+ 的 Windows 上
    // 会优先解析成 ::1（IPv6），只监听 IPv6 回环；而主进程 electron/main.js 加载的是
    // http://127.0.0.1:5173，dev:electron 的 wait-on 等的也是 127.0.0.1。
    // 结果就是 wait-on 永远等不到、Electron 起不来（或起来后白屏）。
    // 写死 127.0.0.1 让三者用同一个地址族。
    host: '127.0.0.1',
    port: 5173,
    strictPort: false,
  },
});
