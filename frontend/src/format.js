const date = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false,
})

export function formatDate(value) {
  return date.format(new Date(value))
}

export const statusText = {
  PENDING: '等待处理',
  PARSING: '正在解析',
  INDEXING: '正在索引',
  READY: '已完成',
  FAILED: '处理失败',
}
