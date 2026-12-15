import { mockEnabled, session } from './api/client'

function historyKey(userId) {
  const mode = mockEnabled ? 'demo' : 'account'
  return 'paper-reader-recent-' + mode + '-' + userId
}

export function recentPaperIds() {
  if (!session.value) return []
  const key = historyKey(session.value.user.id)
  return JSON.parse(localStorage.getItem(key) || '[]')
}

export function recordPaperOpened(id) {
  if (!session.value) return
  const ids = recentPaperIds().filter((item) => item !== id)
  localStorage.setItem(historyKey(session.value.user.id), JSON.stringify([id, ...ids].slice(0, 12)))
}
