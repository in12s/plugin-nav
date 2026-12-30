/** 浏览器端图片读取辅助：把本地图片转成 data URI（由调用方先做类型与大小校验）。 */
export function readImageData(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ""));
    reader.onerror = () => reject(new Error("图片读取失败"));
    reader.readAsDataURL(file);
  });
}

/** 与旧后台提示一致的文件大小（向上取整，至少 1KB）。 */
export function fileSizeKb(bytes: number): number {
  return Math.max(1, Math.round(Number(bytes || 0) / 1024));
}

export interface CompressOptions {
  /** 压缩后最长边（像素）。默认 256。 */
  maxSize?: number;
  /** 输出格式；默认 image/webp（浏览器不支持时回退 PNG）。 */
  type?: string;
  /** 有损质量 0~1，默认 0.86。 */
  quality?: number;
}

/** 保持比例缩放后的宽高；不放大（小图保持原尺寸）。 */
export function fitImageSize(width: number, height: number, maxSize: number): { width: number; height: number } {
  const w = Math.max(0, Math.round(Number(width) || 0));
  const h = Math.max(0, Math.round(Number(height) || 0));
  const limit = Math.max(1, Math.round(Number(maxSize) || 256));
  if (w <= 0 || h <= 0 || (w <= limit && h <= limit)) {
    return { width: Math.max(1, w), height: Math.max(1, h) };
  }
  const scale = limit / Math.max(w, h);
  return { width: Math.max(1, Math.round(w * scale)), height: Math.max(1, Math.round(h * scale)) };
}

/** data URI 的字节数（解码前估算：base64 部分长度 × 3 / 4）。 */
export function dataUriBytes(dataUri: string): number {
  const s = String(dataUri || "");
  const comma = s.indexOf(",");
  if (comma < 0) return s.length;
  const head = s.slice(0, comma);
  const body = s.slice(comma + 1);
  if (!/;base64/i.test(head)) return body.length;
  const padding = body.endsWith("==") ? 2 : body.endsWith("=") ? 1 : 0;
  return Math.max(0, Math.floor((body.length * 3) / 4) - padding);
}

/**
 * 把上传的图片压缩成小尺寸 data URI（Logo 建议 ≤256px、站点图标 ≤64px）。
 * 任何一步失败（解码失败、无 canvas、压缩后反而更大）都回退到原文件读取结果，保证可用。
 */
export async function compressImage(file: File, opts: CompressOptions = {}): Promise<string> {
  const original = await readImageData(file);
  // GIF 可能带动画，压缩成静态图会丢失动画，直接使用原文件
  if (String(file.type || "").toLowerCase() === "image/gif") return original;
  try {
    const maxSize = opts.maxSize ?? 256;
    const quality = opts.quality ?? 0.86;
    const bitmap = await loadImage(file);
    const size = fitImageSize(bitmap.width, bitmap.height, maxSize);
    const canvas = document.createElement("canvas");
    canvas.width = size.width;
    canvas.height = size.height;
    const ctx = canvas.getContext("2d");
    if (!ctx) return original;
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = "high";
    ctx.drawImage(bitmap.source, 0, 0, size.width, size.height);
    if (bitmap.close) bitmap.close();

    // 优先 WebP（体积最小且支持透明）；浏览器不支持编码 WebP 时会返回 PNG 的 data URI
    let out = canvas.toDataURL("image/webp", quality);
    if (!out.startsWith("data:image/webp")) {
      out = canvas.toDataURL("image/png");
    }
    // 压缩后反而比原图大（例如本来就是很小的图标）就保留原图
    return dataUriBytes(out) < dataUriBytes(original) ? out : original;
  } catch {
    return original;
  }
}

interface LoadedImage {
  source: CanvasImageSource;
  width: number;
  height: number;
  close?: () => void;
}

async function loadImage(file: File): Promise<LoadedImage> {
  // Chromium 等支持 createImageBitmap（解码在后台线程进行）
  if (typeof createImageBitmap === "function") {
    try {
      const bmp = await createImageBitmap(file);
      return { source: bmp, width: bmp.width, height: bmp.height, close: () => bmp.close() };
    } catch {
      // 回退到 <img> 解码
    }
  }
  const url = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error("图片解码失败"));
      el.src = url;
    });
    return { source: img, width: img.naturalWidth, height: img.naturalHeight };
  } finally {
    URL.revokeObjectURL(url);
  }
}
