// foliate-js 的 pdf.js 通过别名 '@pdfjs/pdf.min.mjs' 引 PDF.js（Readest 自己的 vendor 约定）。
// Folio 的 PDF 走自研管线（DocumentReader.jsx + pdfjs-dist），永远不会让 foliate 打开 PDF，
// 这里给一个空模块保证构建可解析；运行时若真走到该分支会立刻抛错，便于发现误用。
throw new Error('Folio 不支持让 foliate-js 打开 PDF：请使用 DocumentReader 的 PDF 管线');
