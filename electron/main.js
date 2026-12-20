// Electron 的内置模块是 CJS，ESM 下无法静态解析具名导出，必须走 default import。
import electron from 'electron';
import path from 'path';
import fs from 'fs';
import crypto from 'crypto';
import { pathToFileURL } from 'url';
import { domainToUnicode } from 'url';
import { createCloudStore } from './cloudstore.js';
import { createLogger, redactSecrets } from './logger.js';
import { createDegrade } from './degrade.js';
import { createSourceHost } from './source-host.js';
import { createLanService, lanAddresses } from './lan.js';
import { createBooksStore } from './lan-books.js';
import { createDeviceStore } from './devicestore.js';
import { createComicService, MAX_IMAGE as COMIC_MAX_IMAGE } from './lan-comic.js';
import { configureBookFile } from './bookfile.js';
import { normalizeRange } from './bookrange.js';
import { pageCount as comicPageCount, readPage as readComicPage, forgetComic } from './cbz.js';
import { createJsonStore } from './json-store.js';
import { isInside, samePath } from './paths.js';
import { readFontMeta as readFontMetaFile, readFontCoverage as readFontCoverageFile, familyFromFilename } from './fontmeta.js';
import { createFontStore } from './font-store.js';
import { checkForUpdates, fetchNotices } from './update.js';

const { app, BrowserWindow, Menu, ipcMain, dialog, shell, protocol, net, clipboard } = electron;

/* ------------------------------------------------------------------ */
/*  重模块懒加载                                                       */
/*  ------------------------------------------------------------------ */
/*  sources.js(111KB) + html.js(15KB) + xpath.js(12KB) + jsengine.js(47KB) */
/*  + replace.js + repo.js 合计约 300KB。主进程只保留纯函数部分            */
/*  （书源规范化、类型识别）；真正抓取/解析的引擎在 source-worker.js 里，    */
/*  跑在独立 utilityProcess。                                            */
/*                                                                      */
/*  之前是顶层静态 import：应用一启动就得把这 300KB 全部解析执行，        */
/*  白白拖慢开机。现在改成用到时才动态 import —— 启动只付 main.js 自身     */
/*  的解析成本。                                                          */
/*                                                                      */
/*  第一个用到它们的 IPC 会有一次加载延迟（几十毫秒），从体验上察觉不到。  */
/* ------------------------------------------------------------------ */

/** 动态 import 的结果缓存，避免同一模块重复加载。 */
function lazyModule(loader) {
  let promise = null;
  return () => {
    if (!promise) {
      promise = loader().catch((err) => {
        // 失败要清掉缓存，否则一次偶发失败会永久卡住后续调用
        promise = null;
        throw err;
      });
    }
    return promise;
  };
}

const loadSources = lazyModule(() => import('./sources.js'));
// replace.js 只用 normalizeRule / detectPayloadKind 这两个纯函数；
// applyRules（可能含 @js:）已经交给书源子进程执行。
const loadReplace = lazyModule(() => import('./replace.js'));
const loadRepo = lazyModule(() => import('./repo.js'));

// V8 编译缓存：把主进程模块的编译结果写到磁盘，下次启动直接反序列化，
// 冷启动解析成本明显下降。API 缺失（旧 Node）或磁盘只读时静默跳过。
try {
  module.enableCompileCache?.();
} catch {}

// 沉浸式阅读不需要菜单栏：Windows / Linux 直接移除，macOS 保留（复制粘贴等系统快捷键依赖它）。
// 不必等 app ready —— 菜单在窗口创建前就该消失，否则启动头几百毫秒还带着默认菜单。
if (process.platform !== 'darwin') Menu.setApplicationMenu(null);

// 有些 Windows 环境（受限账户、安全软件、缺少 AppContainer 支持）里 Chromium 的
// 沙箱初始化会直接失败，进程一秒都活不到主进程 JS 跑完，表现就是「双击 exe 毫无反应」。
// FOLIO_NO_SANDBOX=1 或命令行带 --no-sandbox 时在这里兜底关掉沙箱。
if (process.env.FOLIO_NO_SANDBOX === '1' || process.argv.includes('--no-sandbox')) {
  app.commandLine.appendSwitch('no-sandbox');
  app.commandLine.appendSwitch('disable-gpu-sandbox');
}

const isDev = process.env.NODE_ENV === 'development';

// 便携模式：FOLIO_DATA_DIR 可把数据目录（books/、progress.json…）指到任意位置，
// 既不污染 %APPDATA%，也方便把书和进度放在 U 盘 / 同步盘里。
// 另外做一次真实写入探测：某些受限环境（沙箱化的 Electron、只读用户目录）里
// %APPDATA% 会返回 EPERM，这时自动退到一个可写的备用目录，避免一启动就崩。
function isWritableDir(dir) {
  try {
    fs.mkdirSync(dir, { recursive: true });
    const probe = path.join(dir, `.write-probe-${process.pid}`);
    fs.writeFileSync(probe, 'ok', 'utf-8');
    fs.rmSync(probe, { force: true });
    return true;
  } catch {
    return false;
  }
}

function resolveDataDir() {
  const preferred = process.env.FOLIO_DATA_DIR
    ? path.resolve(process.env.FOLIO_DATA_DIR)
    : path.join(app.getPath('userData'), 'ImmersiveReader');
  if (isWritableDir(preferred)) return { dir: preferred, fallback: false, preferred };
  const candidates = [
    path.join(app.getPath('temp'), 'Folio-data'),
    path.join(path.dirname(process.execPath), 'Folio-data'),
  ];
  for (const dir of candidates) {
    if (dir !== preferred && isWritableDir(dir)) return { dir, fallback: true, preferred };
  }
  return { dir: preferred, fallback: false, preferred };
}

const dataDirInfo = resolveDataDir();
const dataDir = dataDirInfo.dir;
const files = {
  books: path.join(dataDir, 'books.json'),
  progress: path.join(dataDir, 'progress.json'),
  settings: path.join(dataDir, 'settings.json'),
  sources: path.join(dataDir, 'sources.json'),
  rules: path.join(dataDir, 'rules.json'),
  // 书签 / 划线 / 笔记：结构 { 书 id: [mark, ...] }，字段与 Android ReaderMark 对齐
  marks: path.join(dataDir, 'marks.json'),
};
// 书的内容放在这里（每本一个 .txt 副本），books.json 只存元数据。
// 这样书架文件恒定是几十 KB，删掉 json 也不会丢正文，用户还能直接用编辑器打开看。
const booksDir = path.join(dataDir, 'books');

/**
 * 本地漫画副本：只认 books.json 里 format === 'cbz' 且路径落在 books/ 内的书。
 * 渲染层的 folio-comic:// 协议与页数 IPC 共用这一处校验，避免任意路径被读。
 */
function localComicFile(book) {
  if (!book || book.format !== 'cbz') return null;
  const file = String(book.filePath || '');
  if (!file) return null;
  const target = path.resolve(file);
  if (!isInside(booksDir, target)) return null;
  return fs.existsSync(target) ? target : null;
}

function findLocalComic(bookId) {
  const id = String(bookId || '');
  if (!id) return null;
  const book = ensureBooksStore().list().find((item) => item?.id === id) || null;
  const file = localComicFile(book);
  return file ? { book, file } : null;
}

// 云端书的封面缓存：按 URL 的 sha1 命名，一次下载长期复用，断网也能显示。
const coversDir = path.join(dataDir, 'covers');
// 用户安装的字体：字体文件本体放 fonts/，元信息（族名、格式、大小）放 fonts.json。
const fontsDir = path.join(dataDir, 'fonts');
const cloudStore = createCloudStore(path.join(dataDir, 'cloud'));

// 统一日志：写 dataDir/logs/<日期>.log，同时留在内存里给「日志」面板看。
// 出问题时让用户点「导出日志」，比让他复述操作快得多。
const log = createLogger({ dir: dataDir, level: process.env.FOLIO_LOG_LEVEL || 'info' });
// 降级留痕：空 catch 的默认值仍在调用点给，这里只负责按 scope+code 每分钟采样记一条 debug。
const degrade = createDegrade((scope, message, meta) => log.debug(scope, message, meta));
// 书源引擎跑在独立 utilityProcess 里：同步 curl、HTML/XPath 解析与 @js: 规则都在那边，
// 主进程只转发调用。抓一章书最多要等十几秒，留在主进程会把 IPC 和局域网一起卡住。
const sourceHost = createSourceHost({ workerPath: path.join(import.meta.dirname, 'source-worker.js'), log });
// 字体商店：目录缓存 + 流式下载。走 Electron 的 net.fetch，能吃到系统代理。
const fontStore = createFontStore({
  dataDir,
  fontsDir,
  log,
  fetchImpl: (url, init) => net.fetch(url, init),
});
// 书源子进程的日志通过 source-host.js 转成主进程的 logger 落盘（见上面的 createSourceHost）。

function broadcast(channel, payload) {
  for (const win of BrowserWindow.getAllWindows()) {
    try {
      win.webContents.send(channel, payload);
    } catch {
      /* 窗口可能正在关闭 */
    }
  }
}

/* ---------------------- IPC 统一日志 ---------------------- */
// 给所有 ipcMain.handle 包一层：记参数摘要 + 耗时 + 错误。
// 参数只挑关键字段、长字符串截断，避免把整本书/整页 HTML 写进日志。
const rawIpcHandle = ipcMain.handle.bind(ipcMain);
const IPC_LOG_SKIP = new Set(['store:get-progress']);
const SUMMARY_KEYS = [
  'id', 'ids', 'sourceId', 'sourceIds', 'bookUrl', 'chapterUrl', 'keyword', 'url', 'filePath',
  'index', 'page', 'pageSize', 'mode', 'from', 'to', 'collectionId', 'type', 'enabled', 'limit', 'refresh',
];

function clip(value) {
  if (typeof value !== 'string') return value;
  // 摘要会原样进日志：先把 key/token/sign/auth/password 这些查询参数的值换成 ***
  const safe = redactSecrets(value);
  return safe.length > 120 ? `${safe.slice(0, 120)}…(${safe.length})` : safe;
}

function summarizeArgs(args) {
  const list = Array.isArray(args) ? args : [args];
  const mapped = list.map((value) => {
    if (value === null || value === undefined) return value;
    if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') return clip(value);
    if (Array.isArray(value)) return { count: value.length };
    if (typeof value === 'object') {
      const picked = {};
      for (const key of SUMMARY_KEYS) {
        if (value[key] !== undefined) picked[key] = Array.isArray(value[key]) ? `[${value[key].length}]` : clip(value[key]);
      }
      if (!Object.keys(picked).length) return `{${Object.keys(value).length} keys}`;
      return picked;
    }
    return typeof value;
  });
  return mapped.length ? (mapped.length === 1 ? mapped[0] : mapped) : undefined;
}

ipcMain.handle = (channel, listener) => {
  // 日志通道自己不打日志，否则面板轮询会把日志刷满
  if (IPC_LOG_SKIP.has(channel) || channel.startsWith('log:')) return rawIpcHandle(channel, listener);
  return rawIpcHandle(channel, async (event, ...args) => {
    const span = log.span('ipc', channel, summarizeArgs(args));
    try {
      const result = await listener(event, ...args);
      return span.end(result);
    } catch (err) {
      span.fail(err);
      throw err;
    }
  });
};

// 自定义协议：渲染进程用 folio-cover://cover/<file> 直接显示本地缓存的封面，
// 这样既不受 file:// 限制（dev 下页面是 http://localhost），也不用把图片转成 base64。
protocol.registerSchemesAsPrivileged([
  {
    scheme: 'folio-cover',
    privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true },
  },
  // 用户安装的字体：渲染进程用 folio-font://font/<文件名> 引用，
  // 这样 @font-face 就能直接吃到本地字体文件，不用转 base64。
  {
    scheme: 'folio-font',
    privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true },
  },
  // 本地漫画：folio-comic://page/<书 id>/<页号>，只读 books/ 里的 CBZ 副本。
  {
    scheme: 'folio-comic',
    privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true },
  },
]);

/* ---------- helpers ---------- */

// 渲染层里出现的 http(s) 链接才交给系统浏览器；file: / javascript: / 自定义协议
// 一律忽略，避免书源正文或日志里的脏链接被当成命令执行。
const EXTERNAL_PROTOCOLS = new Set(['http:', 'https:', 'mailto:']);

function openSafeExternal(rawUrl) {
  try {
    const { protocol } = new URL(String(rawUrl));
    if (!EXTERNAL_PROTOCOLS.has(protocol)) return false;
    shell.openExternal(String(rawUrl));
    return true;
  } catch {
    return false;
  }
}

function ensureDataDir() {
  if (!fs.existsSync(dataDir)) fs.mkdirSync(dataDir, { recursive: true });
}

function readJsonFile(file, fallback) {
  ensureDataDir();
  // books.json / progress.json 读坏时不能拦启动，但至少要留一条 debug 痕迹；
  // 文件名用 basename，别把整条本机路径写进日志。
  const value = degrade(
    'readJson',
    () => {
      if (!fs.existsSync(file)) return fallback;
      const raw = fs.readFileSync(file, 'utf-8');
      return raw.trim() ? JSON.parse(raw) : fallback;
    },
    { file: path.basename(file) },
  );
  return value === undefined ? fallback : value;
}

function describeFsError(error, file) {
  const code = error?.code || '';
  const dir = path.dirname(file);
  if (code === 'EPERM' || code === 'EACCES') {
    return `没有写入权限（${code}）：${dir}\n如果这个目录被安全软件或系统策略保护，可以设置环境变量 FOLIO_DATA_DIR 指向一个可写目录后重启。`;
  }
  if (code === 'ENOSPC') return `磁盘空间不足，写不进 ${dir}`;
  if (code === 'EROFS') return `目标目录是只读的：${dir}`;
  return `${code || '写入失败'}：${error?.message || error}`;
}

let lastWriteError = null;
let writeWarned = false;

/**
 * 原子写 JSON。写盘失败不应该让整个应用挂掉（以前这里直接抛 EPERM，
 * 被 uncaughtException 抓住弹「启动出错」），所以：
 * 1. tmp+rename 失败 → 清掉半截 tmp，直接写目标文件再试一次；
 * 2. 还是失败 → 记下来、通知用户一次，返回 {ok:false}，内存里的状态照旧。
 */
function writeJsonFile(file, data) {
  const payload = JSON.stringify(data);
  const tmp = `${file}.tmp`;
  try {
    ensureDataDir();
  } catch (error) {
    lastWriteError = { file, message: describeFsError(error, file) };
    return { ok: false, error: lastWriteError.message };
  }
  try {
    backupIfShrinking(file, payload);
    fs.writeFileSync(tmp, payload, 'utf-8');
    fs.renameSync(tmp, file);
    lastWriteError = null;
    return { ok: true };
  } catch (error) {
    try {
      fs.rmSync(tmp, { force: true });
    } catch {
      /* ignore */
    }
    try {
      fs.writeFileSync(file, payload, 'utf-8');
      lastWriteError = null;
      return { ok: true, fallback: true };
    } catch (error2) {
      lastWriteError = { file, message: describeFsError(error2, file) };
      warnWriteFailure(lastWriteError);
      return { ok: false, error: lastWriteError.message };
    }
  }
}

/**
 * 每个 JSON 文件一个 lowdb 实例；读写细节仍是下面那套容错实现。
 * 统一从这里进出，避免同一个文件被两个实例各写一半。
 */
const jsonStores = new Map();

function storeFor(file, fallback) {
  let store = jsonStores.get(file);
  if (!store) {
    store = createJsonStore({ file, fallback, read: readJsonFile, write: writeJsonFile });
    jsonStores.set(file, store);
  }
  return store;
}

function readJson(file, fallback) {
  return storeFor(file, fallback).read(fallback);
}

function writeJson(file, data) {
  return storeFor(file, data ?? null).write(data);
}

/**
 * 写之前先看一眼旧文件：如果旧内容明显更大而这次要写的短得离谱（典型场景是
 * 启动时内存里还是空的默认值，把整架书当成 [] 盖回去），先留一份 .bak 再写。
 * 这类「空数据覆盖真实数据」的坑代价太高，备份便宜得多。
 */
function backupIfShrinking(file, payload) {
  try {
    const existing = fs.readFileSync(file, 'utf-8');
    if (existing.length < 80) return;
    if (payload.length >= existing.length * 0.5) return;
    if (payload.length > 400) return;
    fs.writeFileSync(`${file}.bak`, existing, 'utf-8');
    // 有了 .bak 就清掉「用户主动清空」的标记：下一次写空才可能是真事故
    fs.rmSync(`${file}.cleared`, { force: true });
  } catch {
    /* 读不到旧文件就不用备份 */
  }
}

/**
 * 用户主动把书架/进度/书源清空时留个指纹：下次启动看到它，就不该用 .bak 复活数据。
 * （否则「删掉最后一本书 → 重启 → 书又回来了」）
 */
function markExplicitlyCleared(file) {
  try {
    // 只留指纹，不删 .bak：万一这次「清空」其实是 bug 写出来的，备份还在磁盘上能人工救回
    fs.writeFileSync(`${file}.cleared`, String(Date.now()), 'utf-8');
  } catch {
    /* ignore */
  }
}

/** 写盘失败只提示一次，避免刷屏，也避免把整个应用拦在启动弹窗上。 */
function warnWriteFailure(info) {
  logCrash(`数据写入失败：${info.message}`);
  if (writeWarned) return;
  writeWarned = true;
  if (!app.isReady() || !mainWindow) return;
  try {
    dialog.showMessageBox(mainWindow, {
      type: 'warning',
      title: 'Folio',
      message: '这次修改没能保存到磁盘',
      detail: `${info.message}\n\n应用还能继续用，但重启后这次改动会丢。`,
      buttons: ['知道了'],
    });
  } catch {
    /* ignore */
  }
}

/**
 * Decode a text file buffer smartly:
 * UTF-8 BOM -> utf-8; valid utf-8 -> utf-8; otherwise try GBK (common for Chinese txt).
 */
function decodeText(buffer) {
  // UTF-16 BOM：中文 txt 常见（Windows 记事本「Unicode」编码）
  if (buffer.length >= 2 && buffer[0] === 0xff && buffer[1] === 0xfe) {
    return new TextDecoder('utf-16le').decode(buffer.subarray(2));
  }
  if (buffer.length >= 2 && buffer[0] === 0xfe && buffer[1] === 0xff) {
    const body = buffer.subarray(2);
    try {
      return new TextDecoder('utf-16be').decode(body);
    } catch {
      // 少数环境没有 utf-16be：字节对换后用 utf-16le 解
      const swapped = Buffer.from(body);
      swapped.swap16();
      return new TextDecoder('utf-16le').decode(swapped);
    }
  }
  if (buffer.length >= 3 && buffer[0] === 0xef && buffer[1] === 0xbb && buffer[2] === 0xbf) {
    return new TextDecoder('utf-8').decode(buffer.subarray(3));
  }
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(buffer);
  } catch {
    try {
      return new TextDecoder('gbk').decode(buffer);
    } catch {
      return buffer.toString('utf-8');
    }
  }
}

const hasUtf16Bom = (buffer) =>
  buffer.length >= 2 &&
  ((buffer[0] === 0xff && buffer[1] === 0xfe) || (buffer[0] === 0xfe && buffer[1] === 0xff));

function isProbablyBinary(buffer) {
  // UTF-16 文本里有一半是 0x00，先按 BOM 放行，否则会被当成二进制拒绝
  if (hasUtf16Bom(buffer)) return false;
  // ZIP/EPUB magic or a high ratio of control bytes
  if (buffer.length > 4 && buffer[0] === 0x50 && buffer[1] === 0x4b) return true;
  const sample = buffer.subarray(0, Math.min(buffer.length, 4096));
  let control = 0;
  for (const byte of sample) {
    if (byte === 9 || byte === 10 || byte === 13) continue;
    if (byte < 7) control += 1;
  }
  return sample.length > 0 && control / sample.length > 0.05;
}

function booksDirReady() {
  if (!fs.existsSync(booksDir)) fs.mkdirSync(booksDir, { recursive: true });
  return booksDir;
}

function safeBase(name) {
  return (
    String(name || '未命名')
      .replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 40) || '未命名'
  );
}

function shortHash(text) {
  const data = Buffer.isBuffer(text) ? text : String(text);
  return crypto.createHash('sha1').update(data).digest('hex').slice(0, 8);
}

/** 电子书格式：只认扩展名，避免把改名成 .epub 的 zip / 其他二进制误当书打开 */
function detectEbookFormat(filePath) {
  const ext = path.extname(String(filePath || '')).toLowerCase();
  if (ext === '.epub') return 'epub';
  if (ext === '.pdf') return 'pdf';
  if (ext === '.cbz' || ext === '.zip') return 'cbz';
  return 'text';
}

/** 把正文写到 books/ 下的副本，返回绝对路径（同名文件会带 hash 后缀，避免互相覆盖） */
function writeBookCopy(id, name, content) {
  booksDirReady();
  const base = safeBase(name);
  let target = path.join(booksDir, `${base}.txt`);
  if (fs.existsSync(target)) {
    const existing = (() => {
      try {
        return fs.readFileSync(target, 'utf-8');
      } catch {
        return null;
      }
    })();
    if (existing !== content) target = path.join(booksDir, `${base}-${shortHash(id || content)}.txt`);
  }
  const tmp = `${target}.tmp`;
  fs.writeFileSync(tmp, content, 'utf-8');
  fs.renameSync(tmp, target);
  return target;
}

/** EPUB / PDF 副本：二进制原样落盘，扩展名保留给阅读器分派用 */
function writeBinaryCopy(id, name, buffer, format) {
  booksDirReady();
  const base = safeBase(name);
  let target = path.join(booksDir, `${base}.${format}`);
  if (fs.existsSync(target)) {
    const same = (() => {
      try {
        return fs.readFileSync(target).equals(buffer);
      } catch {
        return false;
      }
    })();
    if (!same) target = path.join(booksDir, `${base}-${shortHash(id)}.${format}`);
  }
  const tmp = `${target}.tmp`;
  fs.writeFileSync(tmp, buffer);
  fs.renameSync(tmp, target);
  return target;
}

/** 二进制电子书的书架元数据：正文留在 books/ 副本里，json 只记格式与大小 */
function importBinaryBook({ id, name, buffer, format, sourcePath }) {
  if (!buffer?.length) return { error: '这本书是空的' };
  const storedPath = writeBinaryCopy(id, name, buffer, format);
  return {
    id,
    name,
    sourcePath: sourcePath || null,
    filePath: storedPath,
    size: buffer.length,
    addedAt: Date.now(),
    format,
    // 漫画：渲染层与局域网都靠 type === 2 认出「这是图片书」
    ...(format === 'cbz' ? { type: 2 } : {}),
  };
}

function readBookContent(filePath) {
  const buffer = fs.readFileSync(filePath);
  if (isProbablyBinary(buffer)) {
    return {
      error:
        '这个文件不是纯文本。EPUB / PDF 请用「导入电子书」加入书架，阅读器会按格式打开。',
    };
  }
  // 副本是我们自己写的 UTF-8，但老数据/手改过的文件仍按智能解码兜底
  const content = decodeText(buffer);
  return { content, size: buffer.length };
}

/** 从磁盘上的原文件导入：读一次 -> 判断格式/编码 -> 复制到 books/ -> 只回元数据 */
function importBookFromPath(filePath) {
  const buffer = fs.readFileSync(filePath);
  const stats = fs.statSync(filePath);
  const format = detectEbookFormat(filePath);
  const id = `${filePath}::${stats.mtimeMs}`;
  const name = path.basename(filePath, path.extname(filePath));
  if (format !== 'text') {
    return importBinaryBook({ id, name, buffer, format, sourcePath: filePath });
  }
  if (isProbablyBinary(buffer)) {
    return {
      error:
        '暂不支持该二进制格式。可以导入 TXT / Markdown，或 EPUB / PDF / CBZ 电子书。',
    };
  }
  const content = decodeText(buffer);
  if (!content.trim()) return { error: '这本书是空的' };
  const storedPath = writeBookCopy(id, name, content);
  return {
    id,
    name,
    sourcePath: filePath,
    filePath: storedPath,
    size: stats.size,
    addedAt: Date.now(),
  };
}

/** 拖拽 / 示例书：正文在渲染进程里，写到 books/ 后只回元数据 */
function importBookFromContent({ id, name, content }) {
  const text = String(content ?? '');
  if (!text.trim()) return { error: '这本书是空的' };
  const bookId = id || `${name || '未命名'}::${shortHash(text)}`;
  const storedPath = writeBookCopy(bookId, name, text);
  return {
    id: bookId,
    name: name || path.basename(storedPath, '.txt'),
    filePath: storedPath,
    size: Buffer.byteLength(text, 'utf-8'),
    addedAt: Date.now(),
  };
}

/**
 * 旧版本把整本正文内联在 books.json 里（书一多，启动解析要好几秒）。
 * 启动时把它们搬到 books/：有原文件就只丢 content，没有就用 content 生成副本。
 */
function migrateInlineBookContent() {
  const list = readJson(files.books, []);
  if (!Array.isArray(list) || !list.length) return;
  let changed = false;
  const next = list.map((book) => {
    if (!book || typeof book !== 'object') return book;
    if (typeof book.content !== 'string') return book;
    const content = book.content;
    const hasFile = Boolean(book.filePath && fs.existsSync(book.filePath));
    // 已有副本：只把字段删掉（哪怕 content 是空串，也别留在 json 里）
    if (hasFile) {
      changed = true;
      const rest = { ...book };
      delete rest.content;
      return rest;
    }
    if (!content) return book;
    changed = true;
    const rest = { ...book };
    delete rest.content;
    try {
      rest.filePath = writeBookCopy(rest.id, rest.name, content);
      if (rest.size === undefined) rest.size = Buffer.byteLength(content, 'utf-8');
    } catch {
      /* 写失败就先保留 content，下次启动再试 */
      return book;
    }
    return rest;
  });
  if (changed) writeJson(files.books, next);
}

/**
 * 启动自愈：如果某个 json 现在是空的（`[]` / `{}`），而旁边躺着同名的 `.bak` 且其中有内容，
 * 就把备份恢复回来。writeJson 只在「内容可能被误清空」时留 .bak，所以这里恢复是安全的。
 */
function restoreFromBackup() {
  let restored = 0;
  for (const file of Object.values(files)) {
    try {
      const bak = `${file}.bak`;
      // 用户主动清空过（删掉最后一本书等）就别复活，顺手清掉残留备份
      if (fs.existsSync(`${file}.cleared`)) {
        fs.rmSync(`${file}.cleared`, { force: true });
        fs.rmSync(bak, { force: true });
        continue;
      }
      if (!fs.existsSync(file) || !fs.existsSync(bak)) continue;
      const current = fs.readFileSync(file, 'utf-8').trim();
      const isEmpty = current === '[]' || current === '{}' || current === '';
      if (!isEmpty) continue;
      const saved = fs.readFileSync(bak, 'utf-8').trim();
      if (!saved || saved === '[]' || saved === '{}') continue;
      fs.writeFileSync(file, saved, 'utf-8');
      // 恢复只做一次：留着 .bak 会在用户下次清空时又被翻出来
      fs.rmSync(bak, { force: true });
      restored += 1;
      logCrash(`已从备份恢复 ${path.basename(file)}（${saved.length} 字节）`);
    } catch {
      /* 恢复不了就算了，继续用空数据启动 */
    }
  }
  return restored;
}

/* ---------- window ---------- */
let mainWindow = null;
let appReady = false;

/* ------------------------------------------------------------------ */
/*  macOS 风格边框                                                     */
/*  ------------------------------------------------------------------ */
/*  macOS 自带 traffic light（红黄绿三个圆点），Windows 没有。          */
/*  这里做一个跨平台开关：                                                */
/*   - 开启时，Windows 用 titleBarStyle:'hidden' 去掉原生标题栏，         */
/*     由渲染层自绘三个交通灯按钮（走 window:minimize / toggle / close）。 */
/*   - macOS 始终使用原生 traffic light（hiddenInset），行为最原生。      */
/*                                                                      */
/*  Windows 上必须保留 thickFrame:true —— 它给无边框窗口补回 WS_THICKFRAME， */
/*  否则窗口就没有阴影、也不能拖拽调整大小、也失去 Aero Snap。             */
/* ------------------------------------------------------------------ */

// 边框模式由渲染层的设置决定（macosFrame）。但窗口是在渲染层起来之前创建的，
// 所以这里从 settings.json 直接读一次盘上的值；渲染层起来后会再发一次
// 'window:set-frame' 校正，保证两边一致。
//
// 默认值必须和渲染层 AppStore 的 DEFAULT_SETTINGS.macosFrame 一致（都是 true），
// 否则两边默认值不同 → 渲染层一启动就要求切换 → 白白重建一次窗口。
function readFramePref() {
  const pref = degrade('readFramePref', () => {
    const raw = fs.readFileSync(files.settings, 'utf-8');
    const parsed = JSON.parse(raw);
    if (parsed && typeof parsed === 'object' && 'macosFrame' in parsed) {
      return parsed.macosFrame !== false;
    }
    return undefined;
  }, { file: 'settings.json' });
  return pref === undefined ? true : pref;
}

let macosFrameEnabled = readFramePref();

/** 待恢复的界面状态：切换边框要重建窗口，重建前把「当时看到哪」记下来。 */
let pendingUiState = null;

/** 正在重建窗口（用来挡住 window-all-closed 误退出）。 */
let isRebuilding = false;

/** 按当前模式算出 BrowserWindow 的边框相关选项。 */
function frameWindowOptions() {
  if (process.platform === 'darwin') {
    // macOS 用原生 inset 交通灯：位置贴近左上角，视觉上和自绘版本一致
    return {
      titleBarStyle: 'hiddenInset',
      trafficLightPosition: { x: 18, y: 20 },
      roundedCorners: true,
    };
  }
  if (macosFrameEnabled) {
    return {
      // hidden：去掉原生标题栏但保留窗口边框阴影
      titleBarStyle: 'hidden',
      // 无边框窗口在 Windows 上必须靠 WS_THICKFRAME 拿回阴影与可调整大小
      thickFrame: true,
      backgroundColor: '#f6f4ef',
    };
  }
  return {};
}

/**
 * 切换边框模式。
 *
 * titleBarStyle 不能热改，只能重建窗口。但重建有两个坑，这里都绕开了：
 *
 *  1) 窗口全部关掉会触发 'window-all-closed' → Windows 上 app.quit() → 应用直接退出。
 *     所以先建新窗口、显示它，再关旧窗口，全程至少有一个窗口活着。
 *
 *  2) 重建会丢内存里的界面状态（当前看的书、当前页面）。
 *     所以先把状态存进 pendingUiState，新窗口起来后由渲染层取回。
 *
 * macOS 不受这个开关影响（始终用原生交通灯），直接返回。
 */
function applyFrameMode(enabled, uiState) {
  const next = enabled !== false;
  if (process.platform === 'darwin') {
    macosFrameEnabled = true;
    return { applied: false, mode: macosFrameEnabled };
  }
  if (next === macosFrameEnabled) return { applied: false, mode: macosFrameEnabled };
  macosFrameEnabled = next;
  if (!mainWindow || mainWindow.isDestroyed()) return { applied: false, mode: macosFrameEnabled };

  const old = mainWindow;
  const bounds = old.getBounds();
  const wasMaximized = old.isMaximized();
  pendingUiState = uiState && typeof uiState === 'object' ? uiState : null;

  isRebuilding = true;
  const nextWin = createWindow({
    bounds: wasMaximized ? null : bounds,
    maximized: wasMaximized,
    // 新窗口显示之后才关旧的：中间永远有窗口活着，不会触发 window-all-closed
    onShown: () => {
      isRebuilding = false;
      if (!old.isDestroyed()) old.destroy();
    },
  });
  // 兜底：新窗口要是没能 show（渲染进程崩了），也别把旧窗口一直留着
  setTimeout(() => {
    isRebuilding = false;
    if (!nextWin.isDestroyed() && !nextWin.isVisible()) nextWin.show();
    if (!old.isDestroyed()) old.destroy();
  }, 4000);

  return { applied: true, mode: macosFrameEnabled };
}

// 启动打点：如果双击后 crash.log 里连这一行都没有，说明 Electron 进程根本没跑到 JS
// （通常是沙箱/权限被拦，需要 --no-sandbox 兼容模式启动）。
logCrash(`boot v${app.getVersion()} dev=${isDev} dataDir=${dataDir} argv=${process.argv.slice(1).join(' ')}`, 'info');

function createWindow(options = {}) {
  const win = new BrowserWindow({
    width: 1320,
    height: 860,
    minWidth: 920,
    minHeight: 620,
    show: false,
    backgroundColor: '#f6f4ef',
    icon: path.join(app.getAppPath(), 'electron', 'icon.png'),
    // macOS 用原生 inset 交通灯；Windows 上可切成自绘的 macOS 风格边框。
    ...frameWindowOptions(),
    webPreferences: {
      preload: path.join(import.meta.dirname, '..', 'preload', 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: false,
      // 渲染进程代码缓存：让 Chromium 把编译后的 JS 存到磁盘，
      // 第二次启动解析同一份 JS 会快一截（配合下面的手动分包收益更明显）。
      v8CacheOptions: 'code',
      // 窗口在后台 / 被遮挡时不要把渲染帧降频。
      // 默认 true 会让 Chromium 把这类窗口的 requestAnimationFrame 压到 ~1Hz 甚至 0，
      // 而 framer-motion 的入场动画全靠 rAF 推进：挂载瞬间写下的首帧 opacity:0
      // 之后就再也没有下一帧，表现是「内容都在、整屏透明」的白屏，
      // 直到用户点了窗口（visibility 变回 visible）才突然亮起来。实测 hidden 状态下
      // rAF 为 0 帧/秒、窗口前置后恢复到 ~145 帧/秒。
      // 代价是后台也保留少量定时器开销，对一个本地阅读器可以接受。
      backgroundThrottling: false,
    },
  });

  // 只有「真正成为主窗口」的那一个才赋给 mainWindow：
  // 切换边框时新旧窗口会短暂共存，mainWindow 必须始终指向新的那个。
  mainWindow = win;

  // 恢复上一窗口的位置（切换边框重建时用）
  if (options.bounds) {
    // 屏幕分辨率变了之类的极端情况恢复失败：位置用默认值即可，但留一条 debug。
    degrade('windowBounds', () => win.setBounds(options.bounds));
  }

  if (isDev) {
    win.loadURL(process.env.ELECTRON_RENDERER_URL || 'http://127.0.0.1:5173');
  } else {
    win.loadFile(path.join(import.meta.dirname, '..', 'renderer', 'index.html'));
  }

  // 双保险：ready-to-show 在渲染进程崩溃、GPU 初始化失败等情况下不会触发，
  // 窗口会永远藏着，看起来就是「双击没反应」。4 秒后强制显示。
  const reveal = () => {
    if (win.isDestroyed()) return;
    if (options.maximized) {
      try {
        win.maximize();
      } catch {
        /* ignore */
      }
    }
    win.show();
    try {
      options.onShown?.();
    } catch (err) {
      logCrash(`重建窗口回调失败：${err?.message || err}`, 'warn');
    }
  };

  win.once('ready-to-show', reveal);
  setTimeout(() => {
    if (!win.isDestroyed() && !win.isVisible()) reveal();
  }, 4000);

  win.webContents.on('did-fail-load', (_event, code, description, url) => {
    logCrash(`页面加载失败 code=${code} desc=${description} url=${url}`);
    showFatal(`界面加载失败（${code} ${description}）。\n\n${url}`);
  });

  win.webContents.on('render-process-gone', (_event, details) => {
    logCrash(`渲染进程退出 reason=${details?.reason} exitCode=${details?.exitCode}`);
    showFatal(`界面进程异常退出（${details?.reason || 'unknown'}）。请重新打开应用。`);
  });

  win.webContents.setWindowOpenHandler(({ url }) => {
    openSafeExternal(url);
    return { action: 'deny' };
  });

  // 页面内的整页跳转只允许同源（dev 的 Vite、生产环境的 file: 资源）；
  // 其余一律拦下交给系统浏览器，防止书源内容把阅读器整页替换成任意站点。
  win.webContents.on('will-navigate', (event, url) => {
    const current = win.webContents.getURL();
    try {
      const next = new URL(url);
      const origin = current ? new URL(current).origin : null;
      if (origin && next.origin === origin) return;
    } catch {
      /* 非法 URL 走下面的拦截 */
    }
    logCrash(`拦截页面跳转 ${url}`, 'info');
    event.preventDefault();
    openSafeExternal(url);
  });

  return win;
}

/* ---------------------- 崩溃 / 异常落盘（便于用户反馈） ---------------------- */

function logCrash(message, level = 'warn') {
  try {
    fs.mkdirSync(dataDir, { recursive: true });
    fs.appendFileSync(path.join(dataDir, 'crash.log'), `[${new Date().toISOString()}] ${message}\n`, 'utf8');
  } catch {
    /* 写不进就算了，不能因为日志再崩一次 */
  }
  try {
    if (level === 'info') log.info('boot', String(message));
    else log.warn('crash', String(message));
  } catch {
    /* 日志器还没就绪 */
  }
  console.error('[folio]', message);
}

let fatalBoxShown = false;
function showFatal(message) {
  if (fatalBoxShown) return;
  fatalBoxShown = true;
  try {
    dialog.showErrorBox('Folio 启动出错', `${message}\n\n详细信息已写入：\n${path.join(dataDir, 'crash.log')}`);
  } catch {
    /* 无窗口时 dialog 也可能失败 */
  }
}

process.on('uncaughtException', (error) => {
  logCrash(`uncaughtException: ${error?.stack || error}`);
  // 启动阶段（窗口还没起来）才值得弹「启动出错」；
  // 应用已经在跑的时候，写盘之类的异常只记录 + 提示一次，不该把用户拦在弹窗前。
  if (!appReady) {
    showFatal(`主进程出错：${error?.message || error}`);
    return;
  }
  const code = error?.code || '';
  if (code === 'EPERM' || code === 'EACCES' || code === 'EBUSY' || code === 'ENOSPC') {
    warnWriteFailure({ file: error?.path || dataDir, message: describeFsError(error, error?.path || dataDir) });
    return;
  }
  warnWriteFailure({ file: error?.path || dataDir, message: error?.message || String(error) });
});

process.on('unhandledRejection', (reason) => {
  logCrash(`unhandledRejection: ${reason?.stack || reason}`);
});

// 单实例：两个进程同时持有 books/progress 全量快照互相覆盖，会丢书、进度回退。
// 注意不要用 app.requestSingleInstanceLock()：它把锁文件写在 userData 下，
// 在 %APPDATA% 写入受限的机器上会直接拿不到锁（Chromium 报 Lock file can not be created!
// Error code: 5），程序会在开窗前就退出。这里改用数据目录里的 pid 文件，天然跟着 FOLIO_DATA_DIR 走。
function acquireInstanceLock() {
  const lockFile = path.join(dataDir, 'instance.json');
  try {
    const info = JSON.parse(fs.readFileSync(lockFile, 'utf-8'));
    if (info && Number(info.pid) && Number(info.pid) !== process.pid) {
      try {
        process.kill(Number(info.pid), 0);
        return { ok: false, pid: Number(info.pid) };
      } catch (err) {
        // ESRCH / EPERM：原进程已经不在了，继续接管
        if (err?.code === 'EPERM') return { ok: false, pid: Number(info.pid) };
      }
    }
  } catch {}
  try {
    fs.mkdirSync(dataDir, { recursive: true });
    fs.writeFileSync(lockFile, JSON.stringify({ pid: process.pid, startedAt: Date.now() }), 'utf-8');
  } catch {}
  return { ok: true, lockFile };
}

const instanceLock = acquireInstanceLock();
const gotSingleInstanceLock = instanceLock.ok;
if (!gotSingleInstanceLock) {
  logCrash(`已有实例在运行（pid ${instanceLock.pid}），本次启动退出`);
  app.quit();
}

if (gotSingleInstanceLock) app.whenReady().then(() => {
  appReady = true;

  // 封面协议：只允许读 covers 目录下的单个文件名，防止路径穿越。
  protocol.handle('folio-cover', async (request) => {
    try {
      const { pathname } = new URL(request.url);
      const name = decodeURIComponent(pathname.replace(/^\/+/, ''));
      if (!name || name.includes('/') || name.includes('\\') || name.includes('..')) {
        return new Response('bad request', { status: 400 });
      }
      const file = path.join(coversDir, name);
      if (!fs.existsSync(file)) return new Response('not found', { status: 404 });
      return await net.fetch(pathToFileURL(file).toString());
    } catch {
      return new Response('error', { status: 500 });
    }
  });

  // 字体协议：只允许读 fonts 目录下的单个文件名，防止路径穿越。
  protocol.handle('folio-font', async (request) => {
    try {
      const { pathname } = new URL(request.url);
      const name = decodeURIComponent(pathname.replace(/^\/+/, ''));
      if (!name || name.includes('/') || name.includes('\\') || name.includes('..')) {
        return new Response('bad request', { status: 400 });
      }
      const file = path.join(fontsDir, name);
      if (!fs.existsSync(file)) return new Response('not found', { status: 404 });
      return await net.fetch(pathToFileURL(file).toString());
    } catch {
      return new Response('error', { status: 500 });
    }
  });

  // 本地漫画协议：每次只回一页图片字节，页面地址不落盘、不出机器。
  protocol.handle('folio-comic', async (request) => {
    try {
      const url = new URL(request.url);
      if (url.hostname !== 'page') return new Response('bad request', { status: 400 });
      const segments = url.pathname.replace(/^\/+/, '').split('/');
      if (segments.length !== 2) return new Response('bad request', { status: 400 });
      const bookId = decodeURIComponent(segments[0]);
      const index = Number(segments[1]);
      if (!Number.isInteger(index) || index < 0) return new Response('bad request', { status: 400 });
      const hit = findLocalComic(bookId);
      if (!hit) return new Response('not found', { status: 404 });
      const page = await readComicPage(hit.file, index);
      if (!page) return new Response('not found', { status: 404 });
      return new Response(new Uint8Array(page.buffer), {
        headers: { 'Content-Type': page.type, 'Cache-Control': 'no-cache' },
      });
    } catch {
      return new Response('error', { status: 500 });
    }
  });

  // 自愈与迁移失败都不影响启动，下次启动再试；失败原因走 debug 采样留痕。
  degrade('restoreBackup', restoreFromBackup);
  degrade('migrateInlineContent', migrateInlineBookContent);
  createWindow();

  // 封面缓存清理放到启动之后：等首帧和书架的封面请求先跑完，再扫盘删旧文件。
  setTimeout(() => {
    sweepCovers().catch((err) => log.debug('covers', '封面缓存清理失败', { error: err?.message || String(err) }));
  }, 8000);

  // 局域网面板：给冷启动让路，1.2 秒后再监听端口。
  // 服务起不来（端口被占、没权限）只记日志，不影响桌面端使用。
  setTimeout(() => {
    bootLanFromSettings().catch(() => {});
  }, 1200);

  // 老书架补齐 contentHash（手机端做 hash 差集的前提），再晚一点跑，彻底让开启动路径。
  backfillContentHashesLater();

  if (dataDirInfo.fallback) {
    logCrash(`数据目录不可写，已改用 ${dataDir}（原：${dataDirInfo.preferred}）`);
    setTimeout(() => {
      try {
        dialog.showMessageBox({
          type: 'info',
          title: 'Folio',
          message: '数据目录不可写，已改用备用位置',
          detail: `${dataDirInfo.preferred}\n写入被拒绝（EPERM / 权限不足）。\n\n本次改用：\n${dataDir}\n\n如果要固定位置，可以设置环境变量 FOLIO_DATA_DIR 指向一个可写目录。`,
          buttons: ['知道了'],
        });
      } catch {
        /* ignore */
      }
    }, 1500);
  }
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  // 切换边框时新旧窗口短暂共存，这一刻不算「全部关闭」。
  // 不加这个判断，Windows 上会在重建窗口的瞬间直接退出应用。
  if (isRebuilding) return;
  if (process.platform !== 'darwin') app.quit();
});

// 书源写盘是 300 ms 防抖的，退出前补一次，别丢掉最后一次试搜 / 启停的结果
app.on('will-quit', () => {
  try {
    if (instanceLock.lockFile) fs.rmSync(instanceLock.lockFile, { force: true });
  } catch {
    /* 锁文件删不掉也不影响下次启动 */
  }
  try {
    flushSources();
  } catch {
    /* 退出阶段写盘失败也无所谓 */
  }
});

/* ---------- 云端书封面缓存 ---------- */

const COVER_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
const COVER_EXT_BY_TYPE = {
  'image/jpeg': 'jpg',
  'image/jpg': 'jpg',
  'image/png': 'png',
  'image/webp': 'webp',
  'image/gif': 'gif',
  'image/avif': 'avif',
  'image/svg+xml': 'svg',
};
const COVER_EXTS = ['jpg', 'png', 'webp', 'gif', 'avif', 'svg'];
const COVER_MAX_BYTES = 8 * 1024 * 1024;
// 封面缓存上限：covers/ 以前只增不减，用久了能吃掉几个 GB。超过就按 mtime 从旧到新删。
const COVER_CACHE_MAX_BYTES = 64 * 1024 * 1024;
const COVER_CACHE_MAX_FILES = 2000;

function coverKey(url) {
  return crypto.createHash('sha1').update(String(url)).digest('hex').slice(0, 16);
}

function existingCoverFile(key) {
  for (const ext of COVER_EXTS) {
    const file = path.join(coversDir, `${key}.${ext}`);
    try {
      const stat = fs.statSync(file);
      if (stat.size > 0) {
        // 命中即 touch：sweepCovers 按 mtime 从旧到新删，常用封面不能被当冷数据清掉。
        // 一小时内的重复命中不再写盘，避免书架加载时打一串 utimes。
        const now = Date.now();
        if (now - stat.mtimeMs > 60 * 60 * 1000) {
          const when = new Date(now);
          degrade('coverTouch', () => fs.utimesSync(file, when, when), { key });
        }
        return file;
      }
    } catch {
      /* 不存在或读不到就跳过 */
    }
  }
  return null;
}

function coverUrlFor(fileName) {
  return `folio-cover://cover/${encodeURIComponent(fileName)}`;
}

/**
 * 封面缓存治理：总量 ≤ 64MB 且文件数 ≤ 2000，超出部分按 mtime 从旧到新删。
 * 用异步 fs，启动后 idle 跑一次，不在主线程上同步扫几千个文件。
 * 顺带清掉 `*.tmp`：写封面是 tmp+rename，进程被强杀会留下半截残片。
 */
async function sweepCovers() {
  let entries;
  try {
    entries = await fs.promises.readdir(coversDir, { withFileTypes: true });
  } catch {
    return { removed: 0, freed: 0, count: 0, total: 0 }; // 还没缓存过封面，正常
  }
  const files = [];
  let total = 0;
  let removed = 0;
  let freed = 0;

  for (const entry of entries) {
    if (!entry.isFile()) continue;
    const file = path.join(coversDir, entry.name);
    const stat = await fs.promises.stat(file).catch(() => null);
    if (!stat) continue;
    if (entry.name.endsWith('.tmp')) {
      const ok = await fs.promises.rm(file, { force: true }).then(() => true).catch(() => false);
      if (ok) {
        removed += 1;
        freed += stat.size;
      }
      continue;
    }
    files.push({ file, size: stat.size, mtimeMs: stat.mtimeMs });
    total += stat.size;
  }

  files.sort((a, b) => a.mtimeMs - b.mtimeMs);
  let count = files.length;
  for (const item of files) {
    if (total <= COVER_CACHE_MAX_BYTES && count <= COVER_CACHE_MAX_FILES) break;
    const ok = await fs.promises.rm(item.file, { force: true }).then(() => true).catch(() => false);
    if (!ok) continue;
    total -= item.size;
    count -= 1;
    removed += 1;
    freed += item.size;
  }

  if (removed) {
    log.debug('covers', `封面缓存已清理 ${removed} 个文件（${Math.round(freed / 1024)}KB），当前 ${count} 个 / ${Math.round(total / 1024 / 1024)}MB`);
  }
  return { removed, freed, count, total };
}

/**
 * 把远端封面下载到 dataDir/covers 并返回可用的本地地址。
 * 命中缓存直接返回，不再发请求；失败返回 null（界面继续用生成的纯色封面）。
 */
async function fetchCoverResponse(url, { referer, retries = 2, timeout = 15000, signal } = {}) {
  for (let attempt = 0; attempt <= retries; attempt += 1) {
    if (signal?.aborted) return null;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeout);
    const onAbort = () => controller.abort();
    signal?.addEventListener?.('abort', onAbort, { once: true });
    try {
      const headers = { 'User-Agent': COVER_UA, Accept: 'image/*,*/*;q=0.8' };
      let resolvedReferer = referer;
      if (!resolvedReferer) {
        try {
          resolvedReferer = new URL(url).origin + '/';
        } catch {
          resolvedReferer = '';
        }
      }
      if (resolvedReferer) headers.Referer = resolvedReferer;
      return await fetch(url, { headers, redirect: 'follow', signal: controller.signal });
    } catch (err) {
      if (signal?.aborted) return null;
      // 弱网下偶发超时/断流，退避重试一两次比直接放弃快
      if (attempt < retries) await new Promise((resolve) => setTimeout(resolve, 400 * (attempt + 1)));
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener?.('abort', onAbort);
    }
  }
  return null;
}

async function cacheCover(rawUrl, { referer, retries = 2, timeout = 15000, signal } = {}) {
  const url = String(rawUrl || '').trim();
  if (!/^https?:\/\//i.test(url)) return null;

  const key = coverKey(url);
  const hit = existingCoverFile(key);
  if (hit) return { url: coverUrlFor(path.basename(hit)), cached: true };

  try {
    const res = await fetchCoverResponse(url, { referer, retries, timeout, signal });
    if (!res?.ok) return null;

    const type = String(res.headers.get('content-type') || '')
      .split(';')[0]
      .trim()
      .toLowerCase();
    const fromName = (url.match(/\.(jpe?g|png|webp|gif|avif|svg)(?:\?|#|$)/i) || [])[1];
    const ext =
      COVER_EXT_BY_TYPE[type] ||
      (fromName ? fromName.toLowerCase().replace('jpeg', 'jpg') : '') ||
      'jpg';

    const buffer = Buffer.from(await res.arrayBuffer());
    if (!buffer.length || buffer.length > COVER_MAX_BYTES) return null;
    // 有些站点出错时返回 HTML，别把网页存成封面
    if (/^\s*<(!doctype|html)/i.test(buffer.subarray(0, 64).toString('utf8'))) return null;

    const fileName = `${key}.${ext}`;
    const target = path.join(coversDir, fileName);
    const tmp = `${target}.tmp`;
    // 写盘失败（磁盘满 / 权限）不该影响本次阅读，界面继续用纯色封面。
    const saved = degrade(
      'coverWrite',
      () => {
        fs.mkdirSync(coversDir, { recursive: true });
        fs.writeFileSync(tmp, buffer);
        fs.renameSync(tmp, target);
        return true;
      },
      { key },
    );
    if (!saved) return null;
    return { url: coverUrlFor(fileName), cached: false };
  } catch {
    return null;
  }
}

/** 批量：书架一次要几十张封面时减少往返。 */
async function cacheCovers(list) {
  const items = Array.isArray(list) ? list.slice(0, 80) : [];
  const out = {};
  const queue = [...items];
  const workers = Array.from({ length: Math.min(5, queue.length) }, async () => {
    while (queue.length) {
      const item = queue.shift();
      if (!item?.url) continue;
      const id = String(item.id || item.url);
      const result = await cacheCover(item.url, { referer: item.referer });
      if (result?.url) out[id] = result.url;
    }
  });
  await Promise.all(workers);
  return { covers: out };
}

/* ---------- 章节图片并发预取（弱网自适应） ---------- */

const IMAGE_PREFETCH_MAX = 600;
const imagePrefetchJobs = new Map();

/** 先测一张图估算链路速度：弱网自动降到 3 并发，避免把带宽全占满。 */
async function runImagePool({ key, sender, items, referer, concurrency, signal }) {
  const urls = {};
  let cursor = 0;
  let done = 0;
  let failed = 0;
  const total = items.length;
  const worker = async () => {
    while (!signal.aborted) {
      const index = cursor;
      cursor += 1;
      const item = items[index];
      if (!item) return;
      const result = await cacheCover(item.url, { referer: item.referer || referer, signal });
      if (signal.aborted) return;
      if (result?.url) urls[item.id] = result.url;
      else failed += 1;
      done += 1;
      try {
        sender?.send?.('cloud:image-progress', {
          key,
          id: item.id,
          url: result?.url || '',
          done,
          total,
        });
      } catch {
        /* 窗口已关闭 */
      }
    }
  };
  await Promise.all(Array.from({ length: Math.min(concurrency, items.length) }, () => worker()));
  return { urls, done, failed };
}

ipcMain.handle('cloud:prefetch-images', async (event, { key, items, referer, concurrency } = {}) => {
  const list = (Array.isArray(items) ? items : [])
    .filter((item) => item && /^https?:\/\//i.test(String(item.url || '')))
    .slice(0, IMAGE_PREFETCH_MAX)
    .map((item, i) => ({
      id: String(item.id ?? i),
      url: String(item.url),
      referer: item.referer || '',
    }));
  const jobKey = String(key || `${Date.now()}-${Math.random().toString(36).slice(2)}`);
  if (!list.length) return { key: jobKey, urls: {}, done: 0, failed: 0, slow: false };

  imagePrefetchJobs.get(jobKey)?.abort?.();
  const controller = new AbortController();
  imagePrefetchJobs.set(jobKey, controller);
  const sender = event.sender;
  try {
    const started = Date.now();
    const probe = await cacheCover(list[0].url, { referer: list[0].referer || referer, signal: controller.signal });
    const slow = Date.now() - started > 4000;
    if (probe?.url && sender) {
      try {
        sender.send('cloud:image-progress', { key: jobKey, id: list[0].id, url: probe.url, done: 1, total: list.length });
      } catch {
        /* ignore */
      }
    }
    const limit = slow ? 3 : Math.max(2, Math.min(Number(concurrency) || 8, 10));
    const rest = list.slice(1);
    const pooled = rest.length
      ? await runImagePool({ key: jobKey, sender, items: rest, referer, concurrency: limit, signal: controller.signal })
      : { urls: {}, done: 0, failed: 0 };
    const urls = probe?.url ? { [list[0].id]: probe.url, ...pooled.urls } : pooled.urls;
    return {
      key: jobKey,
      urls,
      done: pooled.done + (probe?.url ? 1 : 0),
      failed: pooled.failed + (probe?.url ? 0 : 1),
      slow,
    };
  } finally {
    if (imagePrefetchJobs.get(jobKey) === controller) imagePrefetchJobs.delete(jobKey);
  }
});

ipcMain.handle('cloud:prefetch-images-cancel', (_e, { key } = {}) => {
  const jobKey = String(key || '');
  const job = imagePrefetchJobs.get(jobKey);
  if (job) {
    try {
      job.abort();
    } catch {
      /* ignore */
    }
    imagePrefetchJobs.delete(jobKey);
  }
  return true;
});

/* ---------- 局域网面板 ---------- */

// 同一个 Wi-Fi 下，手机/平板用浏览器打开「http://<本机 IP>:<端口>/?t=<访问码>」
// 就能看到书架、读到哪了，还能接着往下读 —— 进度写回 progress.json，
// 桌面端通过 IPC 收到通知后合并进内存状态，两端始终是同一份数据。

const LAN_DEFAULT_PORT = 7788;

function normalizeLanConfig(raw) {
  const lan = raw && typeof raw === 'object' ? raw : {};
  const port = Number(lan.port);
  return {
    enabled: lan.enabled === true,
    port: Number.isFinite(port) ? Math.max(1024, Math.min(65535, Math.round(port))) : LAN_DEFAULT_PORT,
    token: String(lan.token || '').trim().slice(0, 32),
    allowWrite: lan.allowWrite !== false,
  };
}

let lanService = null;
let lanConfig = normalizeLanConfig(null);

function lanLog(level, message, meta) {
  const fn = log[level] || log.info;
  try {
    fn.call(log, 'lan', message, meta);
  } catch {
    /* 日志失败不能影响服务 */
  }
}

/**
 * books.json 的唯一写者与内存权威副本。
 *
 * 渲染层整份保存（store:set-books）与局域网上传增书都走这一份实例，
 * 各自带着自己读到的 revision；对不上就不写盘，把最新列表退回去让对方重放，
 * 避免「后写者把先写者的修改整份抹掉」。
 */
let booksStore = null;
function ensureBooksStore() {
  if (!booksStore) booksStore = createBooksStore({ files, readJson, writeJson });
  return booksStore;
}

/**
 * 启动时后台补齐 books.json 里缺失的 contentHash。
 *
 * 为什么放在后台：老书架可能有几百本、每本几 MB，同步算完要几秒，
 * 不能拦着窗口显示。补齐的意义是让手机第一次连上来就能直接做 hash 差集，
 * 而不是下载完整本再发现「其实我早就有这本」。
 */
function backfillContentHashesLater() {
  setTimeout(() => {
    try {
      const kit = configureBookFile({ booksDir, files, readJson, writeJson, log: lanLog });
      // 走共享 store：这次补齐也要占用一个 revision，渲染层下一次保存才会发现基版本过期
      const store = ensureBooksStore();
      const all = store.list();
      let changed = 0;
      for (const book of all) {
        if (!book || typeof book !== 'object') continue;
        if (book.kind !== 'local') continue;
        const before = String(book.contentHash || '');
        const after = kit.ensureContentHash(book, { persist: false });
        if (after && after !== before) changed += 1;
      }
      if (changed) {
        const saved = store.commit(all, 'hash-backfill');
        if (!saved.ok) lanLog('warn', `contentHash 批量写回失败：${saved.error}`);
        else lanLog('info', `已补齐 ${changed} 本书的 contentHash`);
      }
      // 没用完的上传残片（超过一天）顺手清掉，别让 books/.incoming 越攒越多
      const swept = kit.sweepIncoming();
      if (swept) lanLog('info', `已清理 ${swept} 个过期的上传残片`);
    } catch (err) {
      lanLog('warn', `补齐 contentHash 失败：${err?.message || err}`);
    }
  }, 3000);
}

/**
 * 设备记录/指令队列：整个进程只建一份，LAN 服务与后续 IPC 共用同一份内存态
 * （SSE 计数在内存里，多份实例会各算各的）。
 */
let deviceStore = null;
function ensureDeviceStore() {
  if (!deviceStore) deviceStore = createDeviceStore({ dataDir, readJson, writeJson });
  return deviceStore;
}

function ensureLanService() {
  if (lanService) return lanService;
  lanService = createLanService({
    files,
    booksDir,
    readJson,
    writeJson,
    log: lanLog,
    getVersion: () => app.getVersion(),
    // 与 IPC 共用同一份 books 权威副本：手机上传增书也会推进 revision，
    // 渲染层下一次整份保存就会被基版本校验挡下并重放自己的改动。
    booksStore: ensureBooksStore(),
    // 手机回退下载字体走这里：只开放桌面端已安装的字体，id 白名单 + 路径复核
    fonts: fontLibrary,
    // 封面：本地缓存里有就直接发文件，没有就 302 到源站 ——
    // 不在服务端代下封面，免得把桌面端的抓取队列搬到手机请求上。
    resolveCover: (book) => {
      const url = String(book?.cover || '').trim();
      if (!/^https?:\/\//i.test(url)) return null;
      const file = existingCoverFile(coverKey(url));
      return file ? { file, url } : { url };
    },
    // 手机读云端书：目录与正文都复用桌面端那套「缓存优先 + 抓取落盘」，
    // 面板不接触书源、不直连书源站，代理也沿用桌面端的设置。
    cloud: {
      toc: (book) => {
        const settings = readJson(files.settings, {}) || {};
        return loadCloudToc({
          sourceId: book?.sourceId,
          bookUrl: book?.bookUrl,
          book: { name: book?.name, author: book?.author, bookUrl: book?.bookUrl, cover: book?.cover },
          proxy: settings.proxy || '',
        });
      },
      chapter: (book, index) => {
        const settings = readJson(files.settings, {}) || {};
        return loadCloudChapter({
          sourceId: book?.sourceId,
          bookUrl: book?.bookUrl,
          index: Number(index) || 0,
          proxy: settings.proxy || '',
        });
      },
    },
    // 手机写进来的进度：落盘由 lan.js 做，这里把结果推给桌面窗口，
    // 正在看的书架 / 阅读器立刻跟上。
    onRemoteProgress: (progress, bookId) => {
      broadcast('lan:progress', { progress, bookId, at: Date.now() });
    },
    // 手机写回痕迹：marks.json 已经由 lan.js 合并落盘，这里只让渲染层跟上。
    onRemoteMarks: (marks, bookId) => {
      broadcast('lan:marks', { marks, bookId, at: Date.now() });
    },
    // 手机上传完一本：渲染层的书架要立刻出现这本新书，不用等用户手动刷新。
    // 带整份列表与 revision，渲染层按「本地未保存改动优先」合并，不必再读一次磁盘。
    onBooksChanged: (payload) => {
      const state = payload && Array.isArray(payload.books) ? payload : ensureBooksStore().state();
      broadcast('store:books-changed', {
        books: state.books,
        revision: state.revision,
        id: payload?.id,
        reason: payload?.reason || 'upload',
        at: Date.now(),
      });
      // 旧通道保留：老渲染层只认 lan:books
      broadcast('lan:books', { id: payload?.id, reason: 'upload', at: Date.now() });
    },
    // 漫画取图：清单复用 cloud:chapter-images 那条链路（书源规则 + 清单磁盘缓存），
    // 单页字节用 fetchCoverResponse 抓（带 Referer / 12s 超时 / 重试 1 次）。
    // 两档缓存都在 lan-comic.js 的内存里，退出即消失，不落盘。
    comic: createComicService({
      images: (book, index) => {
        const settings = readJson(files.settings, {}) || {};
        return loadCloudChapterImages({
          sourceId: book?.sourceId,
          bookUrl: book?.bookUrl,
          index: Number(index) || 0,
          book: { name: book?.name, author: book?.author, bookUrl: book?.bookUrl, raw: book?.raw },
          proxy: settings.proxy || '',
        });
      },
      fetchImage: (url, referer) => fetchComicImage(url, referer),
      log: (level, message, meta) => lanLog(level, message, meta),
    }),
    // 设备管理：SSE 连接/断开与 90s 活跃窗口共同决定在线态；
    // 变化时推给渲染层，设备页不用轮询。
    devices: ensureDeviceStore(),
    onDeviceChanged: (id, online) => {
      broadcast('lan:device', { id, online, at: Date.now() });
    },
    // 手机回执落盘（含 refresh-snapshot 带来的新快照）后让设备页重读一次。
    onCommandReceipt: (deviceId, commandId, state) => {
      broadcast('lan:command', { deviceId, commandId, state, at: Date.now() });
    },
  });
  return lanService;
}

async function applyLanConfig(raw) {
  lanConfig = normalizeLanConfig(raw);
  if (!lanConfig.enabled) {
    if (lanService?.running) await lanService.stop();
    return lanService ? lanService.status() : { running: false, port: 0, urls: [], token: lanConfig.token, clients: 0 };
  }
  const result = await ensureLanService().start(lanConfig);
  // 访问码由主进程兜底生成时（老版本设置里没有这个字段），先告诉渲染层，
  // 由设置页负责写回 settings.json —— 磁盘上的设置永远只有一个写入方。
  if (result.ok && !lanConfig.token) {
    broadcast('lan:token', { token: result.token });
  }
  return result;
}

/** 启动时按磁盘上的设置恢复服务；失败只记日志，绝不拦启动。 */
async function bootLanFromSettings() {
  let settings = {};
  try {
    settings = readJson(files.settings, {}) || {};
  } catch {
    return;
  }
  lanConfig = normalizeLanConfig(settings.lan);
  if (!lanConfig.enabled) return;
  try {
    await applyLanConfig(lanConfig);
  } catch (err) {
    lanLog('warn', `局域网面板自动启动失败：${err?.message || err}`);
  }
}

/* ---------- IPC ---------- */

ipcMain.handle('lan:start', (_e, config) => applyLanConfig(config));
ipcMain.handle('lan:stop', () => applyLanConfig({ ...lanConfig, enabled: false }));
ipcMain.handle('lan:status', () => {
  const base = {
    running: false,
    port: 0,
    urls: [],
    token: lanConfig.token,
    allowWrite: lanConfig.allowWrite,
    clients: 0,
    addresses: lanAddresses(),
  };
  if (!lanService) return base;
  return { ...base, ...lanService.status() };
});
/** 只放行 http(s) 外链：渲染层拿不到「用 url 执行任意协议」的能力。 */
async function openExternalUrl(url) {
  const target = String(url || '');
  if (!/^https?:\/\//i.test(target)) return { ok: false };
  try {
    await shell.openExternal(target);
    return { ok: true };
  } catch (err) {
    return { ok: false, error: err?.message || String(err) };
  }
}

ipcMain.handle('lan:open', (_e, url) => openExternalUrl(url));

/* ---------- 更新检查 / 公告 ---------- */
/* 两者都只读 GitHub 的静态资源，失败按「没查到」处理，不打扰用户。 */
ipcMain.handle('app:check-update', () => checkForUpdates(app.getVersion()));
ipcMain.handle('app:notices', () => fetchNotices());
ipcMain.handle('app:open-external', (_e, url) => openExternalUrl(url));

/* ---------- 设备管理（渲染层 IPC） ---------- */

/** devicestore 的异常 → IPC 结果，绝不让 "Error invoking remote method" 冒到渲染层。 */
function ipcDeviceError(err) {
  const code = err?.code === 'bad_type' ? 'unknown_type' : err?.code || 'devices_failed';
  return { ok: false, error: code, message: err?.message || String(err) };
}

function runDeviceAction(fn) {
  try {
    return fn();
  } catch (err) {
    return ipcDeviceError(err);
  }
}

/** 入队后：手机若开着 SSE 会立刻拉取；桌面渲染层也要刷队列计数。 */
function notifyDeviceCommand(deviceId, commandId) {
  const payload = { deviceId, commandId, at: Date.now() };
  try {
    if (lanService?.running) lanService.publish('command', payload);
  } catch {
    /* 推送失败不影响已落盘的队列 */
  }
  broadcast('lan:command', payload);
}

ipcMain.handle('devices:list', () =>
  runDeviceAction(() => ({ ok: true, devices: ensureDeviceStore().list() })),
);

ipcMain.handle('devices:rename', (_e, payload) =>
  runDeviceAction(() => {
    const device = ensureDeviceStore().rename(payload?.id, payload?.name);
    return { ok: true, device };
  }),
);

ipcMain.handle('devices:remove', (_e, payload) =>
  runDeviceAction(() => {
    ensureDeviceStore().remove(payload?.id);
    return { ok: true };
  }),
);

ipcMain.handle('devices:enqueue', (_e, payload) =>
  runDeviceAction(() => {
    const result = ensureDeviceStore().enqueue({
      deviceId: payload?.deviceId,
      type: payload?.type,
      payload: payload?.payload,
      batchId: payload?.batchId,
    });
    notifyDeviceCommand(payload?.deviceId, result.command.id);
    return { ok: true, command: result.command, duplicate: result.duplicate === true };
  }),
);

ipcMain.handle('devices:cancel', (_e, payload) =>
  runDeviceAction(() => {
    ensureDeviceStore().cancel(payload?.deviceId, payload?.commandId);
    return { ok: true };
  }),
);

ipcMain.handle('devices:clear', (_e, payload) =>
  runDeviceAction(() => {
    const result = ensureDeviceStore().clear(payload?.deviceId);
    return { ok: true, cleared: result.cleared };
  }),
);

ipcMain.handle('devices:retry', (_e, payload) =>
  runDeviceAction(() => {
    const result = ensureDeviceStore().retry(payload?.deviceId, payload?.commandId);
    return { ok: true, command: result.command };
  }),
);

ipcMain.handle('app:info', () => ({
  version: app.getVersion(),
  platform: process.platform,
  dataDir,
}));

/* ---------- 窗口控制（自绘的 macOS 风格交通灯用） ---------- */

// 自绘交通灯需要自己接管最小化 / 最大化 / 关闭。
// 这三个动作只在主进程做，渲染层通过 preload 的薄封装调用，
// 不给渲染层任何 Node 能力。
ipcMain.handle('window:minimize', () => {
  if (mainWindow && !mainWindow.isDestroyed()) mainWindow.minimize();
  return true;
});

ipcMain.handle('window:toggle-maximize', () => {
  if (!mainWindow || mainWindow.isDestroyed()) return false;
  if (mainWindow.isMaximized()) {
    mainWindow.unmaximize();
    return false;
  }
  mainWindow.maximize();
  return true;
});

ipcMain.handle('window:close', () => {
  if (mainWindow && !mainWindow.isDestroyed()) mainWindow.close();
  return true;
});

ipcMain.handle('window:is-maximized', () => {
  return Boolean(mainWindow && !mainWindow.isDestroyed() && mainWindow.isMaximized());
});

// 渲染层起来后会带着真实的设置值来校正边框模式。
// 第二个参数是「切换前用户在看什么」，重建窗口后要靠它把界面还原回去。
ipcMain.handle('window:set-frame', (_e, enabled, uiState) => applyFrameMode(enabled, uiState));

// 新窗口起来后问主进程要回「切换前的界面状态」。
// 只给一次，给完就清掉，避免下次启动又还原到上次的位置。
ipcMain.handle('window:get-ui-state', () => {
  const state = pendingUiState;
  pendingUiState = null;
  return state;
});

/* ---------- 日志 ---------- */

ipcMain.handle('log:tail', (_e, payload = {}) => log.tail(payload));
ipcMain.handle('log:files', () => log.files());
ipcMain.handle('log:level', (_e, name) => (name ? log.setLevel(name) : log.level));
ipcMain.handle('log:clear', () => log.clear());
ipcMain.handle('log:info', () => ({ dir: log.dir, level: log.level, files: log.files(), size: log.tail({ limit: 2000 }).length }));
ipcMain.handle('log:from-renderer', (_e, payload = {}) => {
  const level = ['error', 'warn', 'info', 'debug'].includes(payload.level) ? payload.level : 'error';
  log[level]('ui', String(payload.message || '').slice(0, 500), {
    stack: payload.stack ? String(payload.stack).split('\n').slice(0, 6).join(' | ') : undefined,
    ...(payload.extra && typeof payload.extra === 'object' ? { extra: payload.extra } : {}),
  });
  return { ok: true };
});
ipcMain.handle('log:open', async () => {
  if (!log.dir) return { ok: false, error: '日志目录不可用' };
  const err = await shell.openPath(log.dir);
  return err ? { ok: false, error: err } : { ok: true, dir: log.dir };
});
ipcMain.handle('log:export', async () => {
  const stampText = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  const { canceled, filePath } = await dialog.showSaveDialog(mainWindow, {
    title: '导出日志',
    defaultPath: path.join(app.getPath('downloads'), `folio-log-${stampText}.txt`),
    filters: [{ name: '文本', extensions: ['txt', 'log'] }],
  });
  if (canceled || !filePath) return { ok: false, canceled: true };
  const head = [
    `Folio ${app.getVersion()}`,
    `时间 ${new Date().toISOString()}`,
    `平台 ${process.platform} ${process.arch}`,
    `数据目录 ${dataDir}`,
    `Electron ${process.versions.electron} / Chromium ${process.versions.chrome} / Node ${process.versions.node}`,
    `参数 ${process.argv.slice(1).join(' ')}`,
    '',
  ].join('\n');
  const body = log.tail({ limit: 2000, level: 'debug' }).join('\n');
  try {
    fs.writeFileSync(filePath, `${head}\n${body}\n`, 'utf8');
    return { ok: true, filePath };
  } catch (err) {
    return { ok: false, error: err.message };
  }
});

ipcMain.handle('cover:cache', async (_e, payload = {}) => cacheCover(payload.url, { referer: payload.referer }));
ipcMain.handle('cover:cache-many', async (_e, payload = {}) => cacheCovers(payload.items));
ipcMain.handle('cover:clear', async () => {
  try {
    fs.rmSync(coversDir, { recursive: true, force: true });
  } catch {
    /* ignore */
  }
  return { ok: true };
});

ipcMain.handle('book:pick', async () => {
  const result = await dialog.showOpenDialog(mainWindow, {
    title: '导入电子书',
    properties: ['openFile', 'multiSelections'],
    filters: [
      { name: '电子书', extensions: ['epub', 'pdf', 'cbz', 'zip', 'txt', 'md', 'markdown', 'text'] },
      { name: '纯文本电子书', extensions: ['txt', 'md', 'markdown', 'text'] },
      { name: 'EPUB 电子书', extensions: ['epub'] },
      { name: 'PDF 文档', extensions: ['pdf'] },
      { name: '漫画压缩包', extensions: ['cbz', 'zip'] },
      { name: '所有文件', extensions: ['*'] },
    ],
  });
  if (result.canceled || !result.filePaths.length) return null;
  // 逐个导入：一个文件读失败不该让其余书都进不来
  const list = [];
  for (const filePath of result.filePaths) {
    try {
      list.push(importBookFromPath(filePath));
    } catch (err) {
      list.push({ error: `${path.basename(filePath)}：${err.message}` });
    }
  }
  const failed = list.filter((item) => item?.error);
  if (list.length === 1) return list[0];
  return { books: list.filter((item) => !item?.error), errors: failed.map((f) => f.error) };
});

ipcMain.handle('book:add-content', async (_e, payload) => {
  try {
    return importBookFromContent(payload || {});
  } catch (err) {
    return { error: err.message };
  }
});

ipcMain.handle('book:add-binary', async (_e, payload) => {
  try {
    const name = path.basename(String(payload?.name || '未命名'));
    const buffer = Buffer.from(payload?.data || []);
    const format = detectEbookFormat(name);
    if (format === 'text') return { error: '只支持导入 EPUB / PDF / CBZ 电子书' };
    if (!buffer.length) return { error: '这个文件是空的' };
    const id = `${name}::${buffer.length}::${shortHash(buffer)}`;
    return importBinaryBook({
      id,
      name: path.basename(name, path.extname(name)),
      buffer,
      format,
    });
  } catch (err) {
    return { error: err.message };
  }
});

/** 只允许读 books/ 里的副本，或 books.json 里登记过的 filePath（防渲染层读任意文件）。 */
function isKnownBookPath(filePath) {
  const target = path.resolve(String(filePath || ''));
  if (isInside(booksDir, target)) return true;
  const list = ensureBooksStore().list();
  return Array.isArray(list) && list.some((book) => {
    if (!book?.filePath) return false;
    // 同盘符比较要忽略大小写，Windows 上 C:\ 和 c:\ 是同一个目录
    return samePath(book.filePath, target);
  });
}

ipcMain.handle('book:read', async (_e, filePath) => {
  try {
    if (!isKnownBookPath(filePath)) {
      return { error: '这个文件不在书架目录里，拒绝读取' };
    }
    return readBookContent(filePath);
  } catch (err) {
    return { error: `读不到这本书的正文（${path.basename(String(filePath || ''))}）：${err.message}` };
  }
});

/** 本地漫画：先问总页数，每一页再走 folio-comic:// 协议，避免大块走 IPC。 */
ipcMain.handle('comic:local-pages', async (_e, bookId) => {
  const hit = findLocalComic(bookId);
  if (!hit) return { ok: false, error: '这本漫画不在书架目录里' };
  try {
    return { ok: true, total: await comicPageCount(hit.file) };
  } catch (err) {
    return { ok: false, error: err.message || '读不到这本漫画' };
  }
});

/**
 * EPUB / PDF：只回文件大小与格式，具体内容按范围读（见下面的 `book:read-range`）。
 * 整本 readFileSync 会把大 PDF 一次塞进主进程堆，再经 IPC 克隆一遍，
 * 打开一本 500MB 的画册就是 1GB 峰值内存。
 */
ipcMain.handle('book:stat-binary', async (_e, filePath) => {
  try {
    if (!isKnownBookPath(filePath)) {
      return { error: '这个文件不在书架目录里，拒绝读取' };
    }
    const stats = await fs.promises.stat(filePath);
    return { size: stats.size, format: detectEbookFormat(filePath) };
  } catch (err) {
    return { error: `读不到这本书（${path.basename(String(filePath || ''))}）：${err.message}` };
  }
});

/**
 * EPUB / PDF 分段读取：`[offset, offset + length)` 的字节。
 * 异步 fs.promises + 单次上限，既不阻塞主进程，也不给渲染层"一次要整本"的机会。
 */
ipcMain.handle('book:read-range', async (_e, filePath, rawOffset, rawLength) => {
  try {
    if (!isKnownBookPath(filePath)) {
      return { error: '这个文件不在书架目录里，拒绝读取' };
    }
    const stats = await fs.promises.stat(filePath);
    const range = normalizeRange(stats.size, rawOffset, rawLength);
    if (range.error) return { error: range.error };
    const handle = await fs.promises.open(filePath, 'r');
    try {
      const buffer = Buffer.allocUnsafe(range.length);
      let filled = 0;
      while (filled < range.length) {
        const { bytesRead } = await handle.read(
          buffer,
          filled,
          range.length - filled,
          range.offset + filled
        );
        if (bytesRead <= 0) break;
        filled += bytesRead;
      }
      return {
        data: filled === range.length ? buffer : buffer.subarray(0, filled),
        size: stats.size,
      };
    } finally {
      await handle.close();
    }
  } catch (err) {
    return { error: `读不到这本书（${path.basename(String(filePath || ''))}）：${err.message}` };
  }
});

ipcMain.handle('book:load-path', async (_e, filePath) => {
  try {
    return importBookFromPath(filePath);
  } catch (err) {
    return { error: err.message };
  }
});

ipcMain.handle('book:delete-file', async (_e, filePath) => {
  // 只删 books/ 里的副本，避免误删用户的原文件
  try {
    const target = path.resolve(String(filePath || ''));
    if (!isInside(booksDir, target)) return { ok: false, reason: 'not-in-books-dir' };
    if (fs.existsSync(target)) fs.unlinkSync(target);
    // 解析缓存按路径存：删了文件就一起清，重新导入同名文件时不会读到旧页序
    forgetComic(target);
    return { ok: true };
  } catch (err) {
    return { ok: false, reason: err.message };
  }
});

ipcMain.handle('book:show-in-folder', (_e, filePath) => {
  shell.showItemInFolder(filePath);
});

/* ---------- 字体 ---------- */

// 允许安装的字体扩展名。woff2 的族名解析成本高（见 fontmeta.js），但仍可安装，
// 只是列表里显示文件名而不是真实族名。
const FONT_EXTENSIONS = ['ttf', 'otf', 'ttc', 'woff', 'woff2', 'fon'];

function fontMetaPath() {
  return path.join(dataDir, 'fonts.json');
}

/** 读字体元信息列表；顺手剔除已经被手动删掉的字体文件。 */
function readFontMeta() {
  const list = readJson(fontMetaPath(), []);
  if (!Array.isArray(list)) return [];
  const kept = [];
  for (const item of list) {
    if (!item?.id || !item?.file) continue;
    const file = path.join(fontsDir, item.file);
    if (!fs.existsSync(file)) continue;
    kept.push(item);
  }
  if (kept.length !== list.length) writeJson(fontMetaPath(), kept);
  return kept;
}

/** 生成一个不会撞车的字体 id。 */
function makeFontId(fileName) {
  const base = path.basename(fileName, path.extname(fileName)).replace(/[^\w一-龥-]/g, '_');
  const stamp = Date.now().toString(36);
  return `${base || 'font'}-${stamp}`;
}

/**
 * 把一个字体文件收进 dataDir/fonts/ 并生成 fonts.json 记录。
 *
 * 本地导入与商店安装共用这一段：差别只在「id 由谁决定」——
 * 本地导入按文件名生成，商店安装直接用目录 id（两端要对得上）。
 *
 * @param {string} src 源文件绝对路径
 * @param {object} [opts]
 * @param {string} [opts.id] 指定字体 id
 * @param {string} [opts.fileName] 指定落盘文件名
 * @param {boolean} [opts.alreadyPlaced] src 已经在 fontsDir 里，不再复制
 * @param {object} [opts.extra] 额外写进记录（name / catalogId / version / sha256）
 */
function installFontFile(src, { id, fileName, alreadyPlaced = false, extra = {} } = {}) {
  const ext = path.extname(fileName || src).toLowerCase().replace('.', '');
  if (!FONT_EXTENSIONS.includes(ext)) {
    throw new Error(`不是受支持的字体格式（${FONT_EXTENSIONS.join(' / ')}）`);
  }
  fs.mkdirSync(fontsDir, { recursive: true });

  const fontId = id || makeFontId(src);
  const finalName = fileName || `${fontId}.${ext}`;
  const dest = path.join(fontsDir, finalName);
  if (!alreadyPlaced || !samePath(src, dest)) fs.copyFileSync(src, dest);

  const meta = readFontMetaFile(dest);
  // 记录字符覆盖情况，界面据此提前提示「这款不含中文」
  const coverage = readFontCoverageFile(dest);
  return {
    id: fontId,
    file: finalName,
    family: meta.family || familyFromFilename(src),
    format: ext,
    size: fs.statSync(dest).size,
    addedAt: Date.now(),
    hasCJK: coverage.hasCJK,
    cjkRatio: coverage.cjkRatio,
    hasLatin: coverage.hasLatin,
    ...extra,
  };
}

ipcMain.handle('font:list', () => readFontMeta());

ipcMain.handle('font:install', async () => {
  const result = await dialog.showOpenDialog(mainWindow, {
    title: '安装字体',
    properties: ['openFile', 'multiSelections'],
    filters: [
      { name: '字体文件', extensions: FONT_EXTENSIONS },
      { name: '所有文件', extensions: ['*'] },
    ],
  });
  if (result.canceled || !result.filePaths.length) return null;

  const installed = [];
  const errors = [];
  const list = readFontMeta();

  for (const src of result.filePaths) {
    const ext = path.extname(src).toLowerCase().replace('.', '');
    if (!FONT_EXTENSIONS.includes(ext)) {
      errors.push(`${path.basename(src)}：不是受支持的字体格式（${FONT_EXTENSIONS.join(' / ')}）`);
      continue;
    }
    try {
      const record = installFontFile(src);
      list.push(record);
      installed.push(record);
    } catch (err) {
      errors.push(`${path.basename(src)}：${err.message || '复制失败'}`);
    }
  }

  writeJson(fontMetaPath(), list);
  return { fonts: readFontMeta(), installed, errors };
});

ipcMain.handle('font:remove', (_e, id) => {
  const list = readFontMeta();
  const target = list.find((f) => f.id === id);
  if (!target) return { ok: false, error: '字体不存在' };
  try {
    const file = path.join(fontsDir, target.file);
    if (fs.existsSync(file)) fs.unlinkSync(file);
  } catch (err) {
    return { ok: false, error: err.message || '删除失败' };
  }
  writeJson(
    fontMetaPath(),
    list.filter((f) => f.id !== id)
  );
  return { ok: true, fonts: readFontMeta() };
});

ipcMain.handle('font:clear', () => {
  const list = readFontMeta();
  for (const item of list) {
    try {
      const file = path.join(fontsDir, item.file);
      if (fs.existsSync(file)) fs.unlinkSync(file);
    } catch {
      /* 单个文件删不掉不影响其余 */
    }
  }
  writeJson(fontMetaPath(), []);
  return { ok: true, fonts: [] };
});

ipcMain.handle('font:show-in-folder', (_e, id) => {
  const target = readFontMeta().find((f) => f.id === id);
  if (!target) return { ok: false };
  const file = path.join(fontsDir, target.file);
  if (!fs.existsSync(file)) return { ok: false };
  shell.showItemInFolder(file);
  return { ok: true };
});

/* ---------- 字体商店 ---------- */

/** 商店里「已安装」的判定：fonts.json 记录里带着同一个 catalogId。 */
function installedCatalogIds() {
  const map = new Map();
  for (const item of readFontMeta()) {
    if (item.catalogId) map.set(item.catalogId, item.id);
  }
  return map;
}

ipcMain.handle('font:store-catalog', async (_e, force) => {
  try {
    const result = await fontStore.getCatalog(Boolean(force));
    const installed = installedCatalogIds();
    return {
      ok: true,
      source: result.source,
      fetchedAt: result.fetchedAt,
      error: result.error || '',
      fonts: result.fonts.map((font) => ({
        ...font,
        installed: installed.has(font.id),
        installedId: installed.get(font.id) || '',
      })),
    };
  } catch (err) {
    return { ok: false, source: 'none', fetchedAt: 0, fonts: [], error: err?.message || '目录获取失败' };
  }
});

ipcMain.handle('font:store-install', async (_e, id) => {
  const catalogId = String(id || '');
  try {
    const existing = readFontMeta().find((item) => item.catalogId === catalogId);
    if (existing) return { ok: true, font: existing, fonts: readFontMeta(), already: true };

    const catalog = await fontStore.getCatalog(false);
    const entry = catalog.fonts.find((font) => font.id === catalogId);
    if (!entry) return { ok: false, error: '字体不在目录里' };

    const downloaded = await fontStore.download(catalogId, (progress) => {
      broadcast('font:store-progress', progress);
    });
    const record = installFontFile(downloaded.path, {
      id: entry.id,
      fileName: downloaded.file,
      alreadyPlaced: true,
      extra: {
        name: entry.name,
        catalogId: entry.id,
        version: entry.version,
        sha256: downloaded.sha256,
      },
    });
    // 同名 id 的旧记录先剔掉，避免 fonts.json 里出现两条同 id
    const list = readFontMeta().filter((item) => item.id !== record.id);
    list.push(record);
    writeJson(fontMetaPath(), list);
    log('info', `已安装商店字体：${entry.name}（${entry.id}）`);
    return { ok: true, font: record, fonts: readFontMeta() };
  } catch (err) {
    log('warn', `商店字体安装失败：${catalogId} ${err?.message || err}`);
    return { ok: false, error: err?.message || '安装失败' };
  }
});

/**
 * 局域网字体库：把桌面端已安装的字体开放给手机端。
 * 手机在 GitHub 直连失败时回退到这里下载，省一次「翻墙找镜像」。
 */
const fontLibrary = {
  list: () =>
    readFontMeta().map((item) => ({
      id: item.id,
      name: item.name || item.family,
      family: item.family,
      license: item.catalogId ? 'OFL-1.1' : '',
      size: item.size,
      sha256: item.sha256 || '',
      format: item.format,
    })),
  open: (id) => {
    if (!/^[a-zA-Z0-9._-]{1,64}$/.test(String(id || ''))) {
      return { ok: false, status: 400, error: '字体 id 不合法' };
    }
    const target = readFontMeta().find((item) => item.id === id);
    if (!target) return { ok: false, status: 404, error: '字体不存在' };
    const file = path.join(fontsDir, target.file);
    // fonts.json 里的 file 理论上只可能是文件名，仍然复核一次越界
    if (!isInside(fontsDir, file) || !fs.existsSync(file)) {
      return { ok: false, status: 404, error: '字体文件不存在' };
    }
    const stat = fs.statSync(file);
    if (!stat.size) return { ok: false, status: 404, error: '字体文件为空' };
    if (stat.size > 48 * 1024 * 1024) return { ok: false, status: 413, error: '字体超过 48MB 上限' };
    return {
      ok: true,
      file,
      size: stat.size,
      sha256: target.sha256 || '',
      format: target.format,
      name: target.name || target.family,
    };
  },
};

ipcMain.handle('store:get-books', () => ensureBooksStore().state().books);
ipcMain.handle('store:get-books-state', () => ensureBooksStore().state());
ipcMain.handle('store:set-books', (_e, books, baseRevision) => {
  const store = ensureBooksStore();
  const result = store.set(books, baseRevision);
  // 基版本过期：不写盘，把最新列表交回去让渲染层重放自己的改动
  if (result.stale) return result;
  if (result.ok) {
    if (!result.books.length) markExplicitlyCleared(files.books);
    // 书架变了就通知局域网面板重拉一次（新增/移出书都会走到这里）
    if (lanService?.running) {
      try {
        lanService.publish('books', { at: Date.now(), count: result.books.length });
      } catch {
        /* 推送失败不影响落盘 */
      }
    }
  }
  return result;
});
ipcMain.handle('store:get-progress', () => readJson(files.progress, {}));
ipcMain.handle('store:set-progress', (_e, progress) => {
  const safe = progress && typeof progress === 'object' ? progress : {};
  const result = writeJson(files.progress, safe);
  if (!Object.keys(safe).length) markExplicitlyCleared(files.progress);
  // 桌面端读完一段，手机上正开着的那一页也要更新
  if (lanService?.running) {
    try {
      lanService.publish('progress', { progress: safe, origin: 'desktop', at: Date.now() });
    } catch {
      /* 推送失败不影响落盘 */
    }
  }
  return result;
});
ipcMain.handle('store:get-marks', () => readJson(files.marks, {}));
ipcMain.handle('store:set-marks', (_e, marks) => {
  const safe = marks && typeof marks === 'object' ? marks : {};
  const result = writeJson(files.marks, safe);
  if (!Object.keys(safe).length) markExplicitlyCleared(files.marks);
  return result;
});
ipcMain.handle('store:get-settings', () => readJson(files.settings, null));
ipcMain.handle('store:set-settings', (_e, settings) => {
  const result = writeJson(files.settings, settings);
  // 网络配置变了（开关 / 端口 / 访问码 / 只读）就立刻生效，不用重启应用。
  // 放到 setImmediate 里做：起停服务要几十毫秒，不能拖慢设置本身的保存。
  const next = normalizeLanConfig(settings?.lan);
  if (JSON.stringify(next) !== JSON.stringify(lanConfig)) {
    setImmediate(() => {
      applyLanConfig(next).catch((err) => lanLog('warn', `应用网络配置失败：${err?.message || err}`));
    });
  }
  return result;
});

/* ---------- 书源 ---------- */

// sources.json 里有上万个书源时单个文件能到 1.6 MB，读一次要 20~40 ms。
// 渲染进程的很多 IPC（试搜、导入、云端搜索…）都会回带 sources，所以把解析结果缓存在内存里，
// 只在真正写盘时更新缓存 + 用 300 ms 防抖合并连续写入（批量试搜会连续回写 stat）。
let sourcesCache = null;
let sourcesFlushTimer = null;
let slimCache = null;
let slimCacheOf = null;

const readSources = () => {
  if (sourcesCache) return sourcesCache;
  const list = readJson(files.sources, []);
  sourcesCache = Array.isArray(list) ? list : [];
  return sourcesCache;
};

function flushSources() {
  if (sourcesFlushTimer) {
    clearTimeout(sourcesFlushTimer);
    sourcesFlushTimer = null;
  }
  if (sourcesCache) writeJson(files.sources, sourcesCache);
  slimCache = null;
  slimCacheOf = null;
}

function writeSources(list) {
  sourcesCache = Array.isArray(list) ? list : [];
  slimCache = null;
  slimCacheOf = null;
  if (sourcesFlushTimer) clearTimeout(sourcesFlushTimer);
  sourcesFlushTimer = setTimeout(() => {
    sourcesFlushTimer = null;
    if (sourcesCache) writeJson(files.sources, sourcesCache);
  }, 300);
  return sourcesCache;
}

/**
 * 列表页只需要"看得见"的字段：去掉 jsLib / exploreUrl / 各套规则，
 * 否则 1000+ 书源的 payload 会有好几 MB（单个 jsLib 可达 24 KB）。
 */
function slimSource(item) {
  const host = (() => {
    try {
      return domainToUnicode(new URL(item.baseUrl).host);
    } catch {
      return '';
    }
  })();
  return {
    id: item.id,
    name: item.name,
    baseUrl: item.baseUrl,
    host,
    group: item.group || '',
    charset: item.charset || '',
    enabled: item.enabled !== false,
    type: item.type ?? 0,
    typeLabel: item.typeLabel || '文本',
    dialect: item.dialect || 'legado',
    weight: item.weight || 0,
    hasSearch: Boolean(item.search?.url),
    stat: item.stat || null,
    unsupported: item.unsupported || [],
  };
}

const slimSources = () => {
  const list = readSources();
  if (slimCache && slimCacheOf === list) return slimCache;
  slimCache = list.map(slimSource);
  slimCacheOf = list;
  return slimCache;
};

async function parseSourcePayload(payload) {
  // 兼容两种调用方式：直接传字符串，或传 { text } / { content } 对象
  const raw = payload && typeof payload === 'object'
    ? (payload.text ?? payload.content ?? payload.body ?? payload)
    : payload;
  const text = String(raw ?? '').trim();
  if (!text) return { error: '内容为空' };

  // 粘错东西是最常见的失败：网页、导入协议链接、GitHub 页面地址
  if (/^legado:\/\//i.test(text) || /^yuedu:\/\//i.test(text)) {
    return {
      error: '这是「阅读」的导入链接（legado://），不是书源 JSON。把它填到上面的「订阅链接」输入框，或改成 http(s) 开头的地址。',
    };
  }
  if (/^\s*(?:<!doctype\s+html|<html[\s>]|<head[\s>]|<\?xml)/i.test(text) || /<body[\s>]/i.test(text.slice(0, 4000))) {
    return {
      error:
        '这段内容是网页（HTML），不是书源 JSON。请改用网页上的「订阅链接 / 一键导入」地址：GitHub 要用 raw 或 jsDelivr 的 .json 地址，别用仓库网页地址。',
    };
  }
  if (/^https?:\/\/\S+$/i.test(text) && !/\n/.test(text)) {
    return { error: '这是一条网址，不是书源 JSON。请把它填到上面的「订阅链接」输入框。' };
  }

  let data;
  try {
    data = JSON.parse(text);
  } catch (err) {
    const preview = text.slice(0, 32).replace(/\s+/g, ' ');
    const hint = /^\s*\[?\s*\{/.test(text) ? '（括号没闭合或多了逗号）' : '';
    return { error: `JSON 解析失败${hint}：${err.message}。内容开头是「${preview}…」` };
  }
  const items = Array.isArray(data) ? data : [data];
  if (!items.length) return { error: '没有可导入的内容' };
  // GitHub API / 站点接口的错误对象，直接说清楚
  if (!Array.isArray(data) && typeof data === 'object' && data.message && !data.bookSourceName && !data.bookSourceUrl && !data.name) {
    return { error: `地址返回的是错误信息：${data.message}。检查一下链接是不是 404 或需要登录。` };
  }
  // looksLikeFeedIndex 在 sources.js，detectPayloadKind 在 replace.js —— 两个都是懒加载的模块
  const { looksLikeFeedIndex } = await loadSources();
  const { detectPayloadKind } = await loadReplace();
  if (looksLikeFeedIndex(items)) {
    return { items, kind: 'feeds', feeds: items.filter((item) => item && typeof item.url === 'string') };
  }
  return { items, kind: detectPayloadKind(items) };
}

/* ---------- 替换规则（净化） ---------- */

const readRules = () => {
  const list = readJson(files.rules, []);
  return Array.isArray(list) ? list : [];
};

async function importRules(items) {
  const existing = readRules();
  const byId = new Map(existing.map((item) => [item.id, item]));
  const errors = [];
  let added = 0;
  let updated = 0;
  const { normalizeRule } = await loadReplace();

  items.forEach((item, index) => {
    const normalized = normalizeRule(item, index);
    if (normalized.error) {
      errors.push({ index, name: item?.name || `#${index + 1}`, message: normalized.error });
      return;
    }
    if (byId.has(normalized.id)) {
      const previous = byId.get(normalized.id);
      byId.set(normalized.id, { ...normalized, enabled: previous.enabled !== false });
      updated += 1;
    } else {
      byId.set(normalized.id, normalized);
      added += 1;
    }
  });

  const merged = [...byId.values()].sort((a, b) => (a.order || 0) - (b.order || 0));
  writeJson(files.rules, merged);
  return { rules: merged, errors, added, updated };
}

/** 把已启用的规则套到正文/标题上。 */
async function cleanText(text, scope) {
  const raw = String(text ?? '');
  if (!raw) return raw;
  const enabled = readRules().filter((rule) => rule.enabled !== false);
  let cleaned = raw;
  if (enabled.length) {
    // 规则里的 @js: 和书源脚本同源，一并交给书源子进程执行；子进程挂了也不能把正文弄丢
    try {
      cleaned = await sourceHost.clean(raw, enabled, { scope, cacheRoot: dataDir });
    } catch (err) {
      log.warn('rules', `净化规则执行失败，按原文显示：${err?.message || err}`);
    }
  }
  if (scope !== 'title') return cleaned;
  // 目录标题里常混着「免费」之类的角标和换行，压平成一行
  return String(cleaned).replace(/\s*\n+\s*/g, ' ').replace(/\s{2,}/g, ' ').trim();
}

ipcMain.handle('rules:list', () => readRules());

ipcMain.handle('rules:save', (_e, list) => {
  const safe = Array.isArray(list) ? list : [];
  writeJson(files.rules, safe);
  if (!safe.length) markExplicitlyCleared(files.rules);
  return safe;
});

ipcMain.handle('rules:import-text', async (_e, payload) => {
  const parsed = await parseSourcePayload(payload);
  if (parsed.error) return { error: parsed.error, rules: readRules(), errors: [] };
  return importRules(parsed.items);
});

ipcMain.handle('rules:import-file', async () => {
  const result = await dialog.showOpenDialog(mainWindow, {
    title: '导入净化规则',
    properties: ['openFile'],
    filters: [
      { name: '规则 JSON', extensions: ['json', 'txt'] },
      { name: '所有文件', extensions: ['*'] },
    ],
  });
  if (result.canceled || !result.filePaths.length) return null;
  try {
    const payload = decodeText(fs.readFileSync(result.filePaths[0]));
    const parsed = await parseSourcePayload(payload);
    if (parsed.error) return { error: parsed.error, rules: readRules(), errors: [] };
    return { ...(await importRules(parsed.items)), fileName: path.basename(result.filePaths[0]) };
  } catch (err) {
    return { error: err.message || '读取失败', rules: readRules(), errors: [] };
  }
});

ipcMain.handle('rules:remove', (_e, id) => {
  const next = readRules().filter((rule) => rule.id !== id);
  writeJson(files.rules, next);
  return next;
});

ipcMain.handle('rules:clear', () => {
  writeJson(files.rules, []);
  return [];
});

async function importSources(items) {
  const existing = readSources();
  const byId = new Map(existing.map((item) => [item.id, item]));
  const errors = [];
  let added = 0;
  let updated = 0;
  const touchIds = new Set();
  const { normalizeSource } = await loadSources();

  items.forEach((item, index) => {
    let normalized;
    try {
      normalized = normalizeSource(item);
    } catch (err) {
      // 一条坏源不该拖垮整批导入
      normalized = { error: err?.message || '这条书源无法解析' };
    }
    if (normalized.error) {
      errors.push({ index, name: item?.name || item?.bookSourceName || `#${index + 1}`, message: normalized.error });
      return;
    }
    touchIds.add(normalized.id);
    if (byId.has(normalized.id)) {
      const previous = byId.get(normalized.id);
      byId.set(normalized.id, { ...normalized, enabled: previous.enabled !== false });
      updated += 1;
    } else {
      byId.set(normalized.id, { ...normalized, enabled: normalized.enabled !== false });
      added += 1;
    }
  });

  const merged = [...byId.values()];
  writeSources(merged);
  // 覆盖导入的源要把旧运行时丢掉，否则改好的 jsLib/headers 不生效
  if (touchIds.size) await sourceHost.disposeRuntimes([...touchIds]);
  return { sources: merged, errors, added, updated };
}

/** 订阅索引（`[{title,url,home_page,tags}]`）：逐个下载里面的书源文件再合并。 */
async function importFeeds(feeds, indexUrl = '') {
  const resolve = (value) => {
    const raw = String(value || '').trim();
    if (!raw) return '';
    if (/^https?:\/\//i.test(raw)) return raw;
    if (!indexUrl) return '';
    try {
      return new URL(raw, indexUrl).toString();
    } catch {
      return '';
    }
  };
  const list = (Array.isArray(feeds) ? feeds : [])
    .map((feed) => (feed ? { ...feed, url: resolve(feed.url) } : null))
    .filter((feed) => feed && /^https?:\/\//i.test(String(feed.url || '').trim()))
    .slice(0, 8);
  const report = [];
  let added = 0;
  let updated = 0;

  for (const feed of list) {
    const rawUrl = String(feed.url).trim();
    const title = String(feed.title || '').trim() || rawUrl;
    try {
      let payload = null;
      let used = rawUrl;
      const failures = [];
      for (const candidate of [rawUrl, ...deriveMirrors(rawUrl)]) {
        try {
          const body = await downloadText(candidate, 20000);
          const text = String(body || '').trim();
          if (!text) throw new Error('内容为空');
          if (text.startsWith('<')) throw new Error('返回的是网页而不是 JSON');
          payload = text;
          used = candidate;
          break;
        } catch (err) {
          failures.push(err?.name === 'AbortError' ? '请求超时' : err?.message || '网络错误');
        }
      }
      if (!payload) throw new Error(failures.join('；') || '下载失败');

      const parsed = await parseSourcePayload(payload);
      if (parsed.error) throw new Error(parsed.error);
      if (parsed.kind === 'feeds') throw new Error('订阅里套订阅，暂不支持');
      if (parsed.kind === 'rules') {
        const ruleResult = await importRules(parsed.items);
        report.push({ title, url: used, rules: ruleResult.rules.length, added: ruleResult.added });
        continue;
      }
      const result = await importSources(parsed.items);
      added += result.added;
      updated += result.updated;
      report.push({
        title,
        url: used,
        added: result.added,
        updated: result.updated,
        failed: result.errors.length,
        error: result.errors.length ? result.errors[0].message : '',
      });
    } catch (err) {
      report.push({ title, url: rawUrl, error: String(err?.message || err).slice(0, 120) });
    }
  }

  return { feeds: report, added, updated, asFeeds: true, sources: slimSources() };
}

ipcMain.handle('source:list', () => slimSources());

ipcMain.handle('source:save', (_e, list) => {
  const safe = Array.isArray(list) ? list : [];
  writeSources(safe);
  if (!safe.length) markExplicitlyCleared(files.sources);
  return safe;
});

/** 列表页只改启用状态 / 删除，都按 id 在主进程改，避免把瘦身后的对象写回磁盘。 */
ipcMain.handle('source:set-enabled', (_e, ids, enabled) => {
  const wanted = new Set(Array.isArray(ids) ? ids : [ids]);
  const list = readSources().map((item) =>
    wanted.has(item.id) ? { ...item, enabled: enabled !== false } : item,
  );
  writeSources(list);
  return slimSources();
});

ipcMain.handle('source:remove', async (_e, ids) => {
  const wanted = new Set(Array.isArray(ids) ? ids : [ids]);
  const list = readSources().filter((item) => !wanted.has(item.id));
  writeSources(list);
  // 删掉的源不必再留着 JS 运行时和它的 vars/cache
  if (wanted.size) await sourceHost.disposeRuntimes([...wanted]);
  return slimSources();
});

ipcMain.handle('source:import-text', async (_e, payload) => {
  const parsed = await parseSourcePayload(payload);
  if (parsed.error) return { error: parsed.error, sources: slimSources(), errors: [] };
  if (parsed.kind === 'rules') {
    const result = await importRules(parsed.items);
    return { ...result, asRules: true, sources: slimSources() };
  }
  if (parsed.kind === 'feeds') return importFeeds(parsed.feeds);
  return importSources(parsed.items);
});

ipcMain.handle('source:import-file', async () => {
  const result = await dialog.showOpenDialog(mainWindow, {
    title: '导入书源',
    properties: ['openFile'],
    filters: [
      { name: '书源 JSON', extensions: ['json', 'txt'] },
      { name: '所有文件', extensions: ['*'] },
    ],
  });
  if (result.canceled || !result.filePaths.length) return null;
  try {
    const payload = decodeText(fs.readFileSync(result.filePaths[0]));
    const parsed = await parseSourcePayload(payload);
    if (parsed.error) return { error: parsed.error, sources: slimSources(), errors: [] };
    const fileName = path.basename(result.filePaths[0]);
    if (parsed.kind === 'rules') return { ...(await importRules(parsed.items)), asRules: true, fileName, sources: slimSources() };
    if (parsed.kind === 'feeds') return { ...(await importFeeds(parsed.feeds)), fileName };
    return { ...(await importSources(parsed.items)), fileName };
  } catch (err) {
    return { error: err.message, sources: slimSources(), errors: [] };
  }
});

const UA_DOWNLOAD =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36';

/** `legado://import/bookSource?src=https://…` 这类导入链接，取出真正的 JSON 地址。 */
function unwrapImportUrl(raw) {
  const text = String(raw || '').trim();
  if (!/^legado:\/\//i.test(text)) return text;
  try {
    const parsed = new URL(text);
    return parsed.searchParams.get('src') || parsed.searchParams.get('url') || text;
  } catch {
    const match = /[?&]src=([^&]+)/i.exec(text);
    return match ? decodeURIComponent(match[1]) : text;
  }
}

/** 从 GitHub 系地址推导可用镜像：raw → jsDelivr → api.github.com（base64）。 */
function deriveMirrors(url) {
  const mirrors = [];
  try {
    const parsed = new URL(url);
    let owner = '';
    let repo = '';
    let branch = '';
    let file = [];
    if (parsed.hostname === 'raw.githubusercontent.com') {
      const parts = parsed.pathname.split('/').filter(Boolean);
      [owner, repo, branch, ...file] = parts;
    } else if (parsed.hostname === 'github.com' && parsed.pathname.includes('/blob/')) {
      const parts = parsed.pathname.split('/').filter(Boolean);
      owner = parts[0];
      repo = parts[1];
      branch = parts[3];
      file = parts.slice(4);
    } else if (parsed.hostname === 'github.com' && /\/raw\//.test(parsed.pathname)) {
      // https://github.com/<o>/<r>/raw/<branch>/<path> 或 .../raw/refs/heads/<branch>/<path>
      const parts = parsed.pathname.split('/').filter(Boolean);
      owner = parts[0];
      repo = parts[1];
      let rest = parts.slice(3);
      if (rest[0] === 'refs' && rest[1] === 'heads') rest = rest.slice(2);
      branch = rest[0];
      file = rest.slice(1);
    } else if (parsed.hostname === 'cdn.jsdelivr.net' && parsed.pathname.startsWith('/gh/')) {
      const parts = parsed.pathname.split('/').filter(Boolean);
      owner = parts[1];
      const repoPart = parts[2] || '';
      const at = repoPart.indexOf('@');
      repo = at === -1 ? repoPart : repoPart.slice(0, at);
      branch = at === -1 ? 'main' : repoPart.slice(at + 1);
      file = parts.slice(3);
    }
    if (owner && repo && branch && file.length) {
      const filePath = file.join('/');
      mirrors.push(`https://cdn.jsdelivr.net/gh/${owner}/${repo}@${branch}/${filePath}`);
      mirrors.push(
        `https://api.github.com/repos/${owner}/${repo}/contents/${filePath}?ref=${encodeURIComponent(branch)}`,
      );
    }
  } catch {
    /* ignore */
  }
  return mirrors.filter((item) => item !== url);
}

async function downloadText(url, timeout = 20000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeout);
  try {
    const res = await fetch(url, {
      signal: controller.signal,
      headers: { 'User-Agent': UA_DOWNLOAD, Accept: '*/*' },
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const text = await res.text();
    // api.github.com 返回的是 base64 包裹的 JSON
    if (/^https:\/\/api\.github\.com\//i.test(url)) {
      try {
        const meta = JSON.parse(text);
        if (meta && meta.encoding === 'base64' && meta.content) {
          return Buffer.from(meta.content, 'base64').toString('utf8');
        }
      } catch {
        /* fall through */
      }
    }
    return text;
  } finally {
    clearTimeout(timer);
  }
}

ipcMain.handle('source:import-url', async (_e, rawUrl) => {
  const text = unwrapImportUrl(rawUrl);
  if (!/^https?:\/\//i.test(text)) {
    return { error: '请填写 http(s) 开头的书源订阅地址', sources: slimSources(), errors: [] };
  }

  const candidates = [text, ...deriveMirrors(text)];
  const failures = [];
  let payload = null;
  let usedUrl = text;

  for (const candidate of candidates) {
    try {
      const body = await downloadText(candidate);
      const trimmed = String(body || '').trim();
      if (!trimmed) throw new Error('内容为空');
      if (trimmed.startsWith('<') || /^\uFEFF?\s*</.test(trimmed)) throw new Error('返回的是网页而不是 JSON');
      payload = trimmed;
      usedUrl = candidate;
      break;
    } catch (err) {
      const reason = err?.name === 'AbortError' ? '请求超时' : err?.message || '网络错误';
      // 镜像地址来自字符串拼接，未必是合法 URL：解析失败就原样展示，别在错误分支里再抛一次
      let host = candidate;
      try {
        host = new URL(candidate).host || candidate;
      } catch {
        /* 保留原始地址 */
      }
      failures.push(`${host}：${reason}`);
    }
  }

  if (payload == null) {
    return {
      error: `下载书源失败：${failures.join('；')}。若地址在 GitHub 上，可尝试粘贴 jsDelivr 镜像地址。`,
      sources: slimSources(),
      errors: [],
    };
  }

  const parsed = await parseSourcePayload(payload);
  if (parsed.error) return { error: parsed.error, sources: slimSources(), errors: [] };

  const host = (() => {
    try {
      return new URL(usedUrl).host;
    } catch {
      return usedUrl;
    }
  })();
  const mirrorsUsed = usedUrl !== text;
  if (parsed.kind === 'rules') {
    return { ...(await importRules(parsed.items)), asRules: true, fromUrl: usedUrl, host, mirrorsUsed, sources: slimSources() };
  }
  if (parsed.kind === 'feeds') {
    return { ...(await importFeeds(parsed.feeds, usedUrl)), fromUrl: usedUrl, host, mirrorsUsed };
  }
  return { ...(await importSources(parsed.items)), fromUrl: usedUrl, host, mirrorsUsed };
});

/** 把试搜结果记到书源上（书源健康度），供书架/书源面板排序展示。 */
function recordSourceStat(sourceId, patch) {
  try {
    const list = readSources();
    const index = list.findIndex((item) => item.id === sourceId);
    if (index === -1) return null;
    const stat = { at: Date.now(), ...patch };
    list[index] = { ...list[index], stat };
    writeSources(list);
    return list[index];
  } catch {
    return null;
  }
}

async function runSourceTest(source, keyword, proxy) {
  try {
    const results = await sourceHost.search(source, keyword || '的', 1, { cacheRoot: dataDir, proxy });
    return {
      ok: true,
      count: results.length,
      sample: results.slice(0, 3).map((item) => ({ name: item.name, author: item.author })),
      message: results.length
        ? `搜索「${keyword || '的'}」命中 ${results.length} 条`
        : '请求成功，但没有解析到结果（可能是选择器不匹配）',
    };
  } catch (err) {
    return { ok: false, count: 0, message: err?.message || '请求失败' };
  }
}

ipcMain.handle('source:test', async (_e, sourceId, keyword, proxy) => {
  const source = readSources().find((item) => item.id === sourceId);
  if (!source) return { ok: false, message: '书源不存在' };
  const result = await runSourceTest(source, keyword, proxy);
  // ok 表示「请求打通了」，count 为 0 只是这个词没结果，不能当成书源坏了
  recordSourceStat(sourceId, { ok: result.ok, count: result.count, message: result.message });
  return { ...result, sources: slimSources() };
});

ipcMain.handle('source:test-all', async (_e, keyword, proxy, limit = 12) => {
  const pool = readSources().filter((item) => item.enabled !== false).slice(0, Math.max(1, Number(limit) || 12));
  const queue = [...pool];
  const done = [];
  const worker = async () => {
    while (queue.length) {
      const source = queue.shift();
      if (!source) break;
      const result = await runSourceTest(source, keyword, proxy);
      recordSourceStat(source.id, { ok: result.ok, count: result.count, message: result.message });
      done.push({ id: source.id, name: source.name, ...result });
    }
  };
  await Promise.all([worker(), worker(), worker()]);
  return { sources: slimSources(), results: done };
});

/* ---------- 书源仓库（Yiove） ---------- */

ipcMain.handle('repo:list', async (_e, payload = {}) => {
  try {
    const { listRepo } = await loadRepo();
    return await listRepo(payload);
  } catch (err) {
    return { ok: false, message: err?.message || '书源仓库读取失败', items: [], total: 0, page: 1, pages: 1, pageSize: 20 };
  }
});

ipcMain.handle('repo:import', async (_e, payload = {}) => {
  try {
    const { fetchRepoPayload } = await loadRepo();
    const { items } = await fetchRepoPayload(payload);
    const parsed = await parseSourcePayload(JSON.stringify(items));
    if (!parsed.items?.length) return { error: parsed.error || '仓库返回的内容无法识别（既不是书源也不是替换规则）', sources: slimSources() };
    const requested = items.length;
    if (parsed.kind === 'rules') {
      const res = await importRules(parsed.items);
      return { ...res, asRules: true, requested, sources: slimSources(), rules: readRules() };
    }
    const res = await importSources(parsed.items);
    return { ...res, requested, sources: slimSources() };
  } catch (err) {
    return { error: err?.message || '从书源仓库导入失败', sources: slimSources() };
  }
});

/* ---------- 云端书 ---------- */

const findSource = (sourceId) => readSources().find((item) => item.id === sourceId);

ipcMain.handle('cloud:search', async (_e, { keyword, sourceIds, page, proxy, limit } = {}) => {
  const pool = readSources().filter(
    (item) =>
      item.enabled !== false &&
      (!Array.isArray(sourceIds) || sourceIds.length === 0 || sourceIds.includes(item.id)),
  );
  if (!pool.length) {
    return {
      results: [],
      errors: [{ sourceId: '', sourceName: '', message: '还没有启用的书源' }],
      searched: 0,
      remaining: 0,
    };
  }

  // 按书源健康度排序并降权/跳过：最近试搜失败的源排最后，有活源时直接跳过它们。
  const hasSearch = (source) => Boolean(source.search?.url);
  const searchable = pool.filter(hasSearch);
  const noSearch = pool.filter((source) => !hasSearch(source));
  if (!searchable.length) {
    return {
      results: [],
      errors: [{ sourceId: '', sourceName: '', message: '启用的书源里没有搜索规则' }],
      searched: 0,
      remaining: 0,
      skipped: noSearch.map((source) => ({
        sourceId: source.id,
        sourceName: source.name,
        message: '该书源没有搜索规则（可能只支持发现/直链）',
      })),
    };
  }

  // 按书源健康度排序并降权/跳过：最近试搜失败的源排最后，有活源时直接跳过它们。
  const healthy = (source) => source.stat && source.stat.ok && source.stat.count > 0;
  const failed = (source) => source.stat && source.stat.ok === false;
  const rankOf = (source) => {
    if (healthy(source)) return 0;
    if (!source.stat) return 1;
    if (source.stat.ok) return 2;
    return 3;
  };
  const hasHealthy = searchable.some(healthy);
  const skipped = [
    ...noSearch.map((source) => ({
      ...source,
      stat: { ...(source.stat || {}), message: '该书源没有搜索规则（可能只支持发现/直链）' },
    })),
    ...(hasHealthy ? searchable.filter(failed) : []),
  ];
  const active = searchable
    .filter((source) => !(hasHealthy && failed(source)))
    .sort((a, b) => {
      const diff = rankOf(a) - rankOf(b);
      if (diff !== 0) return diff;
      return (b.stat?.count || 0) - (a.stat?.count || 0);
    });

  const settled = [];
  // 书源动辄上百个，一轮全搜既慢又打扰源站：默认只搜健康度最好的前 N 个。
  const cap = Number(limit) > 0 ? Math.floor(Number(limit)) : 0;
  const queue = cap ? active.slice(0, cap) : [...active];
  const planned = queue.length;
  const remaining = active.length - planned;
  const worker = async () => {
    while (queue.length) {
      const source = queue.shift();
      if (!source) break;
      try {
        const results = await sourceHost.search(source, keyword, page || 1, { cacheRoot: dataDir, proxy });
        settled.push({ status: 'fulfilled', source, results });
      } catch (error) {
        settled.push({ status: 'rejected', source, reason: error });
      }
    }
  };
  await Promise.all([worker(), worker(), worker()]);

  const results = [];
  const errors = [];
  settled.forEach((entry) => {
    const { source } = entry;
    if (entry.status === 'fulfilled') {
      results.push(...entry.results);
      recordSourceStat(source.id, {
        // 打通但 0 条 ≠ 书源坏了：保持 ok，排序时排到「成功但空」那档
        ok: true,
        count: entry.results.length,
        message: entry.results.length
          ? `搜索「${keyword}」命中 ${entry.results.length} 条`
          : '请求成功，但没有解析到结果',
      });
    } else {
      errors.push({ sourceId: source.id, sourceName: source.name, message: entry.reason?.message || '搜索失败' });
      recordSourceStat(source.id, { ok: false, count: 0, message: entry.reason?.message || '搜索失败' });
    }
  });

  return {
    results,
    errors,
    searched: planned,
    remaining,
    skipped: skipped.map((source) => ({
      sourceId: source.id,
      sourceName: source.name,
      message: source.stat?.message || '最近一次试搜失败',
    })),
  };
});

/**
 * 取云端书目录。
 *
 * 抽成独立函数是为了让局域网面板复用同一条链路：手机点开云端书时，
 * 目录同样走「磁盘缓存优先、不足 20 章就重抓」这套规则，面板自己不认识书源。
 */
async function loadCloudToc({ sourceId, bookUrl, book, refresh, proxy } = {}) {
  const source = findSource(sourceId);
  if (!source) return { error: '书源不存在或已删除' };

  if (!refresh) {
    const cached = cloudStore.readToc(sourceId, bookUrl);
    // 只有几章的缓存多半是当初只抓到「最新章节」：不用等用户点重试，直接重新解析一次
    const enough = Array.isArray(cached?.chapters) && cached.chapters.length >= 20;
    if (cached?.chapters?.length && enough) return { ...cached, fromCache: true };
  }

  try {
    // Legado 的书籍详情脚本（Pixiv 靠它拿 catalogUrl）
    let bookInfo = null;
    if (source.info?.init) {
      try {
        bookInfo = await sourceHost.bookInfo(source, bookUrl, { cacheRoot: dataDir, proxy });
      } catch {
        bookInfo = null;
      }
    }
    const toc = await sourceHost.toc(source, bookUrl, book || null, {
      cacheRoot: dataDir,
      proxy,
      bookInfo,
    });
    const { chapters } = toc;
    if (!chapters.length) {
      return {
        error: toc.message || '目录为空，可能是目录规则不匹配该页面',
        pages: toc.pages || [],
      };
    }
    const cleaned = await Promise.all(chapters.map(async (item) => ({ ...item, title: await cleanText(item.title, 'title') })));
    const payload = {
      chapters: cleaned,
      fetchedAt: Date.now(),
      sourceName: source.name,
      fallback: toc.fallback || null,
      info: toc.info || null,
    };
    cloudStore.writeToc(sourceId, bookUrl, payload);
    return { ...payload, fromCache: false };
  } catch (err) {
    const cached = cloudStore.readToc(sourceId, bookUrl);
    if (cached?.chapters?.length) return { ...cached, fromCache: true, warning: err.message };
    return { error: err?.message || '目录获取失败' };
  }
}

ipcMain.handle('cloud:toc', (_e, payload = {}) => loadCloudToc(payload));

/** 取云端书某一章正文：缓存命中直接返回，否则抓取并落盘。局域网面板同样走这里。 */
async function loadCloudChapter({ sourceId, bookUrl, index, url, chapter, book, proxy } = {}) {
  const source = findSource(sourceId);
  if (!source) return { error: '书源不存在或已删除' };

  const toc = cloudStore.readToc(sourceId, bookUrl);
  const entry = toc?.chapters?.[index] || null;
  const chapterUrl = url || entry?.url;
  if (!chapterUrl) return { error: '缺少章节地址' };

  const cached = cloudStore.readChapter(sourceId, bookUrl, index, chapterUrl);
  // 旧版本可能把「登录页/提示语」当正文落过盘：过短的缓存直接当未命中，重新抓一次
  if (cached && (cached.match(/[\u4e00-\u9fa5]/g) || []).length >= 30) {
    return { text: await cleanText(cached, 'content'), index, fromCache: true };
  }

  try {
    const { text, fallback, htmlLength } = await sourceHost.chapter(source, chapterUrl, bookUrl, chapter || entry || null, {
      cacheRoot: dataDir,
      proxy,
    });
    if (!text) {
      const kb = Math.max(1, Math.round((htmlLength || 0) / 1024));
      return { error: `正文为空（抓取了 ${chapterUrl} 共 ${kb} KB，规则与兜底都没取到）` };
    }
    // 登录页 / 验证页常常也是 200，只抓到几句提示语。这种短正文照常显示，
    // 但不写磁盘缓存——否则一次失败会被永久命中，以后怎么重试都是那几句话。
    const cjk = (String(text).match(/[\u4e00-\u9fa5]/g) || []).length;
    if (cjk < 30) {
      logLine('warn', 'cloud', `正文过短，不写缓存：${source.name} 第 ${index} 章 ${cjk} 字`, {
        chapterUrl,
        htmlLength,
      });
      return {
        text: await cleanText(text, 'content'),
        index,
        fromCache: false,
        warning: '这一章正文很短，书源可能需要登录，下次打开会重新抓取',
      };
    }
    cloudStore.writeChapter(sourceId, bookUrl, index, text, chapterUrl);
    return { text: await cleanText(text, 'content'), index, fromCache: false, fallback: fallback || null };
  } catch (err) {
    return { error: err?.message || '正文获取失败' };
  }
}

ipcMain.handle('cloud:chapter', (_e, payload = {}) => loadCloudChapter(payload));

/**
 * 取云端漫画某一话的图片地址清单。
 * 抽成函数是因为两条链路都要用：渲染层的 IPC（桌面端漫画阅读器），
 * 以及局域网面板的漫画代理（手机只拿 total，拿不到 URL）。
 */
async function loadCloudChapterImages({ sourceId, bookUrl, index, url, chapter, book, proxy } = {}) {
  const source = findSource(sourceId);
  if (!source) return { error: '书源不存在或已删除' };

  let toc = cloudStore.readToc(sourceId, bookUrl);
  let entry = toc?.chapters?.[index] || null;
  let chapterUrl = url || entry?.url;
  if (!chapterUrl) {
    // 手机可能在这本书还没被桌面端打开过时就请求某一话（目录还没落盘）：
    // 先补一次目录再取，否则漫画阅读器会直接卡在「这一话不存在」。
    try {
      const settings = readJson(files.settings, {}) || {};
      await loadCloudToc({
        sourceId,
        bookUrl,
        book: book || null,
        proxy: proxy || settings.proxy || '',
      });
      toc = cloudStore.readToc(sourceId, bookUrl);
      entry = toc?.chapters?.[index] || null;
      chapterUrl = url || entry?.url;
    } catch {
      /* 补不到就按原来的方式报错 */
    }
  }
  if (!chapterUrl) return { error: '缺少章节地址' };

  const cacheFile = path.join(
    dataDir,
    'cloud-images',
    `${crypto.createHash('sha1').update(`${sourceId}|${chapterUrl}`).digest('hex').slice(0, 20)}.json`,
  );
  try {
    const cached = JSON.parse(fs.readFileSync(cacheFile, 'utf-8'));
    if (Array.isArray(cached?.urls) && cached.urls.length) return { ...cached, fromCache: true, index };
  } catch {
    /* 没有缓存或缓存坏了：重新抓 */
  }

  try {
    const item = chapter || entry || null;
    // 番茄等源的章节地址是 https://…/page/<bid>#<itemId>，HTTP 请求会丢掉 # 片段，
    // 但正文/图片脚本要靠它取 itemId，所以规则里的 baseUrl 保留原始章节地址
    // （这段逻辑跟着解析一起放在书源子进程里，见 source-worker.js）。
    const { urls, referer: finalUrl } = await sourceHost.chapterImages(source, chapterUrl, { bookUrl }, {
      cacheRoot: dataDir,
      proxy,
      bookUrl,
      chapter: item,
    });
    if (!urls.length) return { error: '这一章没解析到图片（正文页可能不是图片，或规则取的是文字）', referer: finalUrl };
    const payload = { urls: urls.slice(0, 400), referer: finalUrl, index, total: urls.length };
    try {
      fs.mkdirSync(path.dirname(cacheFile), { recursive: true });
      fs.writeFileSync(cacheFile, JSON.stringify(payload), 'utf-8');
    } catch {
      /* 清单缓存失败不影响阅读 */
    }
    return payload;
  } catch (err) {
    return { error: err?.message || '图片列表获取失败' };
  }
}

ipcMain.handle('cloud:chapter-images', (_e, payload = {}) => loadCloudChapterImages(payload));

/**
 * 给局域网漫画代理取一页图。
 * 复用封面的抓取逻辑（12s 超时、重试 1 次、带 Referer），但**不**复用 cacheCover ——
 * 那会把漫画页写进 covers/ 缓存目录，既占磁盘又违反「漫画页不落盘」。
 *
 * @param {string} url 源站图片地址（只在主进程里存在，绝不外发）
 * @param {string} referer 源站要求的 Referer
 * @returns {Promise<{buffer:Buffer, type:string}|{tooLarge:true}|null>}
 */
async function fetchComicImage(url, referer) {
  const target = String(url || '').trim();
  if (!/^https?:\/\//i.test(target)) return null;
  const res = await fetchCoverResponse(target, { referer, timeout: 12000, retries: 1 });
  if (!res?.ok) return null;
  const declared = Number(res.headers.get('content-length'));
  if (Number.isFinite(declared) && declared > COMIC_MAX_IMAGE) return { tooLarge: true };
  const buffer = Buffer.from(await res.arrayBuffer());
  if (!buffer.length) return null;
  if (buffer.length > COMIC_MAX_IMAGE) return { tooLarge: true };
  // 源站出错时常返回一个 HTML 错误页，别把网页当图片发给手机
  if (/^\s*<(!doctype|html)/i.test(buffer.subarray(0, 64).toString('utf8'))) return null;
  const declaredType = String(res.headers.get('content-type') || '')
    .split(';')[0]
    .trim()
    .toLowerCase();
  if (declaredType.startsWith('image/')) return { buffer, type: declaredType };
  const fromName = (target.match(/\.(jpe?g|png|webp|gif|avif|bmp)(?:\?|#|$)/i) || [])[1];
  const ext = fromName ? fromName.toLowerCase() : 'jpg';
  const type = ext === 'jpg' || ext === 'jpeg' ? 'image/jpeg' : `image/${ext}`;
  return { buffer, type };
}

ipcMain.handle('cloud:cache-stats', (_e, { sourceId, bookUrl, total } = {}) => {
  const indexes = cloudStore.cachedIndexes(sourceId, bookUrl);
  const toc = cloudStore.readToc(sourceId, bookUrl);
  return {
    cached: indexes.length,
    total: total || 0,
    indexes,
    tocChapters: toc?.chapters?.length || 0,
    tocFetchedAt: toc?.fetchedAt || 0,
  };
});

ipcMain.handle('cloud:clear-cache', (_e, { sourceId, bookUrl } = {}) => {
  cloudStore.clear(sourceId, bookUrl);
  return true;
});
