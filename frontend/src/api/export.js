import { request } from './client'

// 将标题转换为安全的下载文件名，替换 Windows 保留字符并限制长度。
export function readingExportFilename(title) {
  const cleaned = String(title || '')
    .replace(/[\\/:*?"<>|]/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80)
  return (cleaned || '论文') + '.md'
}

export async function exportReading(paperId, title) {
  const buffer = await request('get', '/papers/' + paperId + '/reading-export', { responseType: 'arraybuffer' })
  const url = URL.createObjectURL(new Blob([buffer], { type: 'text/markdown;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = readingExportFilename(title)
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
