import { request } from './client'

/** @typedef {{id: string, paperId: string, userId: string, content: string, status: string, pageNo: number|null, createdAt: string, updatedAt: string}} Question */

export function listQuestions(paperId, params) {
  return request('get', '/papers/' + paperId + '/questions', { params })
}

export function createQuestion(paperId, data) {
  return request('post', '/papers/' + paperId + '/questions', { data })
}

export function updateQuestion(questionId, data) {
  return request('patch', '/questions/' + questionId, { data })
}

export function deleteQuestion(questionId) {
  return request('delete', '/questions/' + questionId)
}
