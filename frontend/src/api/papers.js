import { request } from './client'

/** @typedef {{id: string, chunkId: string, pageNo: number, excerpt: string, citationNo: number}} Citation */
/** @typedef {{id: string, ownerId: string, title: string, authors: string|null, pageCount: number|null, parseStatus: string, indexStatus: string, updatedAt: string}} Paper */

export function listPapers(params) {
  return request('get', '/papers', { params })
}

export function uploadPaper(form) {
  const data = new FormData()
  for (const [name, value] of Object.entries(form)) {
    if (value) data.set(name, value)
  }
  return request('post', '/papers', { data, timeout: 120000 })
}

export function getPaper(id) {
  return request('get', '/papers/' + id)
}

export function paperFile(id, signal) {
  return request('get', '/papers/' + id + '/file', { responseType: 'arraybuffer', signal })
}

export function parseStatus(id) {
  return request('get', '/papers/' + id + '/parse-status')
}

export function retryStage(id, stage) {
  return request('post', '/papers/' + id + '/' + stage + '-retry')
}

export function updatePaper(id, data) {
  return request('patch', '/papers/' + id, { data })
}

export function deletePaper(id) {
  return request('delete', '/papers/' + id)
}

export function savePdf(buffer, filename) {
  const url = URL.createObjectURL(new Blob([buffer], { type: 'application/pdf' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
