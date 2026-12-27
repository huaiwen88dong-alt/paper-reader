import { request } from './client'

export function listConversations(params) {
  return request('get', '/conversations', { params })
}

export function paperConversation(paperId) {
  return request('post', '/papers/' + paperId + '/conversation')
}

export function listMessages(conversationId, params) {
  return request('get', '/conversations/' + conversationId + '/messages', { params })
}

export function ask(conversationId, data) {
  return request('post', '/conversations/' + conversationId + '/messages', { data, timeout: 120000 })
}
