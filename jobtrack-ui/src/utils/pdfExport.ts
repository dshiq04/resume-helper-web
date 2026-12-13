/** A4 横向页面尺寸，单位为 PDF 点（1pt = 1/72in）。 */
export const A4_LANDSCAPE = { width: 841.89, height: 595.28 };

/** 单页位图：宽高为像素尺寸，data 为 JPEG 字节。 */
export interface PdfPageImage {
  data: ArrayBuffer;
  width: number;
  height: number;
}

interface PdfOptions {
  width: number;
  height: number;
  title?: string;
  creator?: string;
}

function toLatin1(text: string): Uint8Array {
  const bytes = new Uint8Array(text.length);
  for (let index = 0; index < text.length; index += 1) {
    bytes[index] = text.charCodeAt(index) & 0xff;
  }
  return bytes;
}

/** PDF 文本串：ASCII 直接写括号字面量，其余按 UTF-16BE 十六进制写入。 */
function encodeText(text: string): string {
  if (/^[\x20-\x7e]*$/.test(text)) {
    return `(${text.replace(/\\/g, "\\\\").replace(/\(/g, "\\(").replace(/\)/g, "\\)")})`;
  }
  let hex = "FEFF";
  for (let index = 0; index < text.length; index += 1) {
    hex += text.charCodeAt(index).toString(16).padStart(4, "0").toUpperCase();
  }
  return `<${hex}>`;
}

function encodeDate(value: Date): string {
  const pad = (input: number) => String(input).padStart(2, "0");
  return (
    `D:${value.getFullYear()}${pad(value.getMonth() + 1)}${pad(value.getDate())}` +
    `${pad(value.getHours())}${pad(value.getMinutes())}${pad(value.getSeconds())}`
  );
}

/**
 * 用每页一张 JPEG 拼出 PDF。
 *
 * <p>与一次性渲染整张长图再切页不同，这里逐页写入对象流：
 * 页面在导出过程中随时可以被垃圾回收，记录数再多也不会撑爆内存。</p>
 */
export function buildImagePdf(pages: PdfPageImage[], options: PdfOptions): Blob {
  const parts: Uint8Array[] = [];
  const offsets: number[] = [];
  let size = 0;

  const write = (chunk: Uint8Array | string) => {
    const bytes = typeof chunk === "string" ? toLatin1(chunk) : chunk;
    parts.push(bytes);
    size += bytes.length;
  };
  const beginObject = (id: number) => {
    offsets[id] = size;
    write(`${id} 0 obj\n`);
  };
  const endObject = () => write("endobj\n");

  write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");

  beginObject(1);
  write("<< /Type /Catalog /Pages 2 0 R >>\n");
  endObject();

  const kids = pages.map((_, index) => `${4 + index * 3} 0 R`).join(" ");
  beginObject(2);
  write(`<< /Type /Pages /Kids [${kids}] /Count ${pages.length} >>\n`);
  endObject();

  const info = ["/Producer (ResumeTrail)"];
  if (options.title) info.unshift(`/Title ${encodeText(options.title)}`);
  if (options.creator) info.push(`/Creator ${encodeText(options.creator)}`);
  info.push(`/CreationDate (${encodeDate(new Date())})`);
  beginObject(3);
  write(`<< ${info.join(" ")} >>\n`);
  endObject();

  const pageWidth = Number(options.width.toFixed(2));
  const pageHeight = Number(options.height.toFixed(2));

  pages.forEach((page, index) => {
    const pageId = 4 + index * 3;
    const contentId = pageId + 1;
    const imageId = pageId + 2;

    beginObject(pageId);
    write(
      `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidth} ${pageHeight}] ` +
        `/Contents ${contentId} 0 R ` +
        `/Resources << /XObject << /Im${index} ${imageId} 0 R >> >> >>\n`,
    );
    endObject();

    const content = `q ${pageWidth} 0 0 ${pageHeight} 0 0 cm /Im${index} Do Q`;
    beginObject(contentId);
    write(`<< /Length ${content.length} >>\nstream\n${content}\nendstream\n`);
    endObject();

    beginObject(imageId);
    write(
      `<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} ` +
        `/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${page.data.byteLength} >>\nstream\n`,
    );
    write(new Uint8Array(page.data));
    write("\nendstream\n");
    endObject();
  });

  const objectCount = 3 + pages.length * 3;
  const xrefOffset = size;
  let xref = `xref\n0 ${objectCount + 1}\n0000000000 65535 f \n`;
  for (let id = 1; id <= objectCount; id += 1) {
    xref += `${String(offsets[id] ?? 0).padStart(10, "0")} 00000 n \n`;
  }
  write(xref);
  write(
    `trailer\n<< /Size ${objectCount + 1} /Root 1 0 R /Info 3 0 R >>\n` +
      `startxref\n${xrefOffset}\n%%EOF\n`,
  );

  return new Blob(parts as BlobPart[], { type: "application/pdf" });
}

/**
 * 收集打印模板用到的样式规则（.lp-* 与 .ledger-print-*）。
 *
 * <p>光栅化时把规则整段塞进 SVG，就不必像 html-to-image 那样逐节点读取
 * 计算样式；后者在几十页的台账上每页要花掉近一秒。</p>
 */
export function collectPrintStyles(): string {
  const rules: string[] = [];
  const visit = (list: CSSRuleList) => {
    for (const rule of Array.from(list)) {
      if (rule instanceof CSSStyleRule) {
        if (/\.(lp-|ledger-print)/.test(rule.selectorText)) rules.push(rule.cssText);
      } else if (rule instanceof CSSMediaRule) {
        visit(rule.cssRules);
      }
    }
  };
  for (const sheet of Array.from(document.styleSheets)) {
    try {
      if (sheet.cssRules) visit(sheet.cssRules);
    } catch {
      // 跨域样式表读不到规则，跳过即可（打印模板的样式都在同源样式表里）。
    }
  }
  return rules.join("\n");
}

function loadImage(source: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error("Failed to render page"));
    image.src = source;
  });
}

/**
 * 把一页 DOM 渲染成 JPEG 位图。
 *
 * <p>页面标记加上整段打印样式生成 SVG foreignObject，一次画到画布上；
 * 每页只处理自己这一个节点，记录多少都不会让单页变慢。</p>
 */
export async function rasterizePage(
  element: HTMLElement,
  options: { pixelRatio?: number; styles: string },
): Promise<PdfPageImage> {
  const width = element.offsetWidth;
  const height = element.offsetHeight;
  const ratio = options.pixelRatio ?? 2;
  const markup = new XMLSerializer().serializeToString(element);
  const html = `<div xmlns="http://www.w3.org/1999/xhtml"><style>${options.styles}</style>${markup}</div>`;
  const svg =
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" ` +
    `viewBox="0 0 ${width} ${height}"><foreignObject x="0" y="0" width="${width}" height="${height}">` +
    `${html}</foreignObject></svg>`;
  const image = await loadImage(`data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`);

  const canvas = document.createElement("canvas");
  canvas.width = Math.round(width * ratio);
  canvas.height = Math.round(height * ratio);
  const context = canvas.getContext("2d");
  if (!context) throw new Error("Canvas is not available");
  context.fillStyle = "#ffffff";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(image, 0, 0, canvas.width, canvas.height);

  // 同步编码：导出循环里 canvas.toBlob 的回调会被排在渲染任务之后，
  // 记录多时单页要等好几秒；toDataURL 让每页的耗时稳定且可预期。
  const dataUrl = canvas.toDataURL("image/jpeg", 0.92);
  const base64 = dataUrl.slice(dataUrl.indexOf(",") + 1);
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index += 1) {
    bytes[index] = binary.charCodeAt(index);
  }
  return { data: bytes.buffer, width: canvas.width, height: canvas.height };
}

/** 触发浏览器下载，并在下载开始后释放对象 URL。 */
export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  // 大文件的下载由浏览器异步复制，过早 revoke 会得到 0 字节的文件。
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
