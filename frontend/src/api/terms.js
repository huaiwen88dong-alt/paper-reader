import { request } from './client'

/** @typedef {{id: string, paperId: string, userId: string, term: string, definition: string, createdAt: string, updatedAt: string}} Term */

export function listTerms(paperId, params) {
  return request('get', '/papers/' + paperId + '/terms', { params })
}

export function createTerm(paperId, data) {
  return request('post', '/papers/' + paperId + '/terms', { data })
}

export function updateTerm(id, data) {
  return request('patch', '/terms/' + id, { data })
}

export function deleteTerm(id) {
  return request('delete', '/terms/' + id)
}
