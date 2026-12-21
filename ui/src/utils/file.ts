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
