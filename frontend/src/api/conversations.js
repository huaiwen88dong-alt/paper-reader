import { request } from './client'

/** @typedef {{id: string, paperId: string, userId: string, title: string|null, createdAt: string, updatedAt: string}} Conversation */

export function listPaperConversations(paperId, params) {
  return request('get', '/papers/' + paperId + '/conversations', { params })
}

export function createConversation(paperId, data) {
  return request('post', '/papers/' + paperId + '/conversations', { data })
}

export function renameConversation(conversationId, data) {
  return request('patch', '/conversations/' + conversationId, { data })
}

export function deleteConversation(conversationId) {
  return request('delete', '/conversations/' + conversationId)
}
