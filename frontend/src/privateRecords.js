import { mockEnabled, session } from './api/client'

const demoRecords = new Map()

function storageKey(userId) {
  return 'paperlark-private-records-' + userId
}

export function privateRecordLinks() {
  const userId = session.value?.user.id
  if (!userId) return []
  if (mockEnabled) return demoRecords.get(userId) || []
  return JSON.parse(localStorage.getItem(storageKey(userId)) || '[]')
}

export function rememberPrivateRecord(paperId, title, conversationId) {
  const userId = session.value?.user.id
  if (!userId) return
  const records = privateRecordLinks()
  const previous = records.find((record) => record.paperId === paperId)
  const current = { paperId, title, conversationId: conversationId || previous?.conversationId || '' }
  const next = [current, ...records.filter((record) => record.paperId !== paperId)]
  if (mockEnabled) demoRecords.set(userId, next)
  else localStorage.setItem(storageKey(userId), JSON.stringify(next))
}
