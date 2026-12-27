import { request } from './client'

/**
 * 多论文比较。paperIds 需 2-5 篇且均 READY，question 最长 4000 字符。
 * @param {{clientRequestId: string, paperIds: string[], question: string}} data
 * @returns {Promise<{answer: string, evidenceStatus: string, citations: Array<{citationNo: number, paperId: string, title: string, pageNo: number, excerpt: string}>}>}
 */
export function comparePapers(data) {
  return request('post', '/papers/compare', { data, timeout: 120000 })
}
