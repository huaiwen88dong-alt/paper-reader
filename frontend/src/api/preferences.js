import { request } from './client'

/** @typedef {{paperId: string, favorite: boolean, tags: string[]}} Preference */

export function getPreference(paperId) {
  return request('get', '/papers/' + paperId + '/preference')
}

export function savePreference(paperId, data) {
  return request('put', '/papers/' + paperId + '/preference', { data })
}
