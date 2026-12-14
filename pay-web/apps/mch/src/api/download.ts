/** 把下载接口返回的 Blob 交给浏览器保存；文件名由调用方给出，避免用服务端未校验的字段拼路径。 */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.rel = 'noopener'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  // 立即释放会让部分浏览器取消下载，放到下一轮事件循环。
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}
