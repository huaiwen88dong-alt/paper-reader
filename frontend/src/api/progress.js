import { request } from './client'

/** @typedef {{paperId: string, lastPage: number, status: string, updatedAt: string|null}} Progress */

export function getProgress(paperId) {
  return request('get', '/papers/' + paperId + '/progress')
}

export function saveProgress(paperId, data) {
  return request('put', '/papers/' + paperId + '/progress', { data })
}
