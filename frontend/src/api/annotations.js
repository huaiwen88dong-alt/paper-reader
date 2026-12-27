import { request } from './client'

/** @typedef {{id: string, paperId: string, userId: string, pageNo: number, quote: string|null, color: string|null, content: string, createdAt: string, updatedAt: string}} Annotation */

export function listAnnotations(paperId, params) {
  return request('get', '/papers/' + paperId + '/annotations', { params })
}

export function createAnnotation(paperId, data) {
  return request('post', '/papers/' + paperId + '/annotations', { data })
}

export function updateAnnotation(id, data) {
  return request('patch', '/annotations/' + id, { data })
}

export function deleteAnnotation(id) {
  return request('delete', '/annotations/' + id)
}
