import { mockEnabled, request, session } from './client'

const demoLocations = new Map()

export function listPaperNotes(paperId, params) {
  return request('get', '/papers/' + paperId + '/notes', { params })
}

export async function loadPages(fetchPage) {
  const first = await fetchPage({ page: 1, pageSize: 100 })
  const items = [...first.items]
  for (let page = 2; page <= Math.ceil(first.total / first.pageSize); page += 1) {
    const result = await fetchPage({ page, pageSize: first.pageSize })
    items.push(...result.items)
  }
  return items
}

export function withLocation(note) {
  const location = noteLocation(note)
  return { ...note, location, pageNo: note.pageNo ?? location?.pageNo }
}

export function noteLocation(note) {
  const key = locationKey(note)
  if (mockEnabled) return demoLocations.get(key) || null
  try {
    return JSON.parse(localStorage.getItem(key) || 'null')
  } catch {
    console.warn('无法读取本地笔记定位，将使用服务端保存的页码。')
    return null
  }
}

function locationKey(note) {
  return 'paperlark-note-location-' + (note.userId || session.value?.user.id) + '-' + note.paperId + '-' + note.id
}

export async function saveNote(draft, data) {
  if (draft.id) return request('patch', '/notes/' + draft.id, { data: { ...data, type: draft.type || 'INSIGHT' } })
  const note = await request('post', '/papers/' + draft.paperId + '/notes', {
    data: { ...data, type: draft.type || 'INSIGHT', pageNo: draft.pageNo, sourceMessageId: draft.sourceMessageId },
  })
  if (draft.location) {
    const key = locationKey(note)
    if (mockEnabled) {
      demoLocations.set(key, draft.location)
    } else {
      try {
        localStorage.setItem(key, JSON.stringify(draft.location))
      } catch {
        console.warn('无法保存本地笔记定位，笔记及页码已保存至服务端。')
      }
    }
  }
  return note
}

export async function deleteNote(note) {
  await request('delete', '/notes/' + note.id)
  const key = locationKey(note)
  if (mockEnabled) {
    demoLocations.delete(key)
    return
  }

  try {
    localStorage.removeItem(key)
  } catch {
    console.warn('无法清除本地笔记定位，服务端笔记已删除。')
  }
}

export function noteKind(note, location) {
  if (note.type === 'QUESTION') return '问题笔记'
  if (note.type === 'READING_CARD') return '阅读卡片'
  if (note.sourceMessageId) return 'AI 总结'
  return location?.kind === 'excerpt' ? '阅读摘录' : '个人思考'
}
