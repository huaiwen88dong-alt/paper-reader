import { catalog } from './paperCatalog'

const createdAt = '2026-12-06T02:30:00Z'
const demoUser = { id: '1', username: 'demo', displayName: '演示读者', createdAt }
const student = { id: '2', username: 'demo_student', displayName: '演示学生', createdAt }
const accounts = [demoUser, student]
const passwords = new Map([['demo', 'demo-password'], ['demo_student', 'demo-password']])
const tokens = new Map([['paper-reader-demo', demoUser]])
const uploads = new Map()
const papers = [...catalog.values()].map((item, index) => ({
  id: item.id, ownerId: '1', title: item.title, authors: item.authors, pageCount: item.pageCount,
  publicationYear: item.publicationYear,
  abstractText: item.summary,
  keywords: item.keywords, originalFilename: item.arxiv + '.pdf',
  fileSize: item.size,
  parseStatus: 'READY', indexStatus: 'READY', parseError: null, indexError: null, indexVersion: 1,
  createdAt, updatedAt: `2026-12-0${8 - index}T03:24:00Z`,
}))

const groups = [{ id: '10', name: '论文阅读小组', description: '组内分享论文和阅读反馈。', createdAt }]
const memberships = [{ groupId: '10', ...demoUser, role: 'MENTOR' }, { groupId: '10', ...student, role: 'STUDENT' }]
const publications = [{ groupId: '10', paperId: '101', publishedBy: '1', publishedAt: createdAt }]
const comments = []
const feedback = []
const conversations = []
const notes = []
const progress = new Map()
const preferences = new Map()
const questions = []
const annotations = []
const terms = []
const notifications = []
const answers = new Map()
let nextId = 1000

export function demoSession() {
  return { token: 'paper-reader-demo', expiresIn: 28800, user: demoUser }
}

function makeId() {
  nextId += 1
  return String(nextId)
}

function fail(message, status = 400) {
  throw Object.assign(new Error(message), { status })
}

function find(items, predicate) {
  const item = items.find(predicate)
  if (!item) fail('资源不存在或你无权访问。', 404)
  return item
}

function page(items, { page = 1, pageSize = 20 }) {
  const start = (page - 1) * pageSize
  return { items: items.slice(start, start + Number(pageSize)), page: Number(page), pageSize: Number(pageSize), total: items.length }
}

function matchPaper(paper, search = '') {
  const query = search.trim().toLowerCase()
  if (!query) return true
  return [paper.title, paper.authors, paper.abstractText, paper.keywords]
    .some((value) => value && value.toLowerCase().includes(query))
}

function membership(groupId, userId) {
  return memberships.find((item) => item.groupId === groupId && item.id === userId)
}

function paperAccess(paper, userId) {
  return paper.ownerId === userId
    || publications.some((item) => item.paperId === paper.id && !item.withdrawn && membership(item.groupId, userId))
}

function getPaper(id) {
  return find(papers, (item) => item.id === id)
}

function publication(groupId, paperId) {
  return find(publications, (item) => item.groupId === groupId && item.paperId === paperId && !item.withdrawn)
}

function mentor(member) {
  if (member.role !== 'MENTOR') fail('该操作需要导师权限。', 403)
}

function memberData(member) {
  return {
    userId: member.id, username: member.username, displayName: member.displayName,
    role: member.role, joinedAt: member.joinedAt || createdAt,
  }
}

function publicPaper(item) {
  return { groupId: item.groupId, paper: getPaper(item.paperId), publishedBy: item.publishedBy, publishedAt: item.publishedAt }
}

function personalItems(resource) {
  if (resource === 'questions') return questions
  if (resource === 'terms') return terms
  if (resource === 'annotations') return annotations
}

function exportRecords(paper, userId) {
  const lines = ['# ' + paper.title, '## 私人笔记']
  const mine = (item) => item.userId === userId && item.paperId === paper.id
  for (const note of notes.filter(mine)) lines.push(note.content)
  lines.push('## 问题')
  for (const question of questions.filter(mine)) lines.push(question.content)
  lines.push('## 历史问答')
  for (const conversation of conversations.filter(mine)) {
    for (const message of conversation.messages) {
      lines.push(message.content)
      for (const citation of message.citations) lines.push('> 第 ' + citation.pageNo + ' 页 · ' + citation.excerpt)
    }
  }
  return new TextEncoder().encode(lines.join('\n\n')).buffer
}

export async function mockRequest(config) {
  const { method, url, data, params = {} } = config
  const now = new Date().toISOString()
  const [resource, id, action, parentId, groupAction] = url.split('/').slice(1)
  if (resource === 'auth') {
    const username = data.username.toLowerCase()
    if (id === 'register') {
      if (passwords.has(username)) fail('用户名已存在。', 409)
      const account = { id: makeId(), username, displayName: data.displayName, createdAt: now }
      accounts.push(account)
      passwords.set(username, data.password)
      return account
    }

    const account = accounts.find((item) => item.username === username)
    if (!account || passwords.get(username) !== data.password) fail('用户名或密码错误。', 401)
    // The demo account uses a stable token so refreshes can reopen the mock.
    const token = account.id === '1' ? 'paper-reader-demo' : crypto.randomUUID()
    tokens.set(token, account)
    return { token, expiresIn: 28800, user: account }
  }

  const token = config.headers.Authorization?.slice(7)
  const user = tokens.get(token)
  if (!user) fail('请重新登录。', 401)
  if (resource === 'users' && id === 'me') {
    if (method === 'put') {
      user.displayName = data.displayName
      for (const member of memberships) {
        if (member.id === user.id) member.displayName = data.displayName
      }
    }
    return user
  }

  if (resource === 'notifications') {
    const mine = notifications.filter((item) => item.userId === user.id)
    if (!id) return page(mine, params)
    if (id === 'unread-count') return { count: mine.filter((item) => !item.read).length }
    if (id === 'read-all') {
      for (const item of mine) item.read = true
      return null
    }
    const item = find(mine, (item) => item.id === id)
    item.read = true
    return item
  }

  const records = personalItems(resource)
  if (records) {
    const record = find(records, (item) => item.id === id && item.userId === user.id)
    if (method === 'delete') {
      records.splice(records.indexOf(record), 1)
      return null
    }
    Object.assign(record, data, { updatedAt: now })
    return { ...record }
  }

  if (resource === 'papers' && id === 'compare') {
    fail('本地演示不生成比较结果，请连接真实 AI 服务。', 503)
  }

  if (resource === 'papers' && !id) {
    if (method === 'get') {
      return page(papers.filter((paper) => {
        if (params.scope === 'owned' && paper.ownerId !== user.id) return false
        return paperAccess(paper, user.id) && matchPaper(paper, params.q)
      }), params)
    }

    const file = data.get('file')
    const buffer = await file.arrayBuffer()
    if (new TextDecoder().decode(buffer.slice(0, 5)) !== '%PDF-') fail('请选择有效的 PDF 文件。', 415)
    const paper = {
      id: makeId(), ownerId: user.id, title: data.get('title'),
      authors: data.get('authors'), abstractText: data.get('abstractText'), keywords: data.get('keywords'),
      originalFilename: file.name, fileSize: file.size, pageCount: null,
      parseStatus: 'FAILED', indexStatus: 'PENDING', indexVersion: 1,
      parseError: '本地演示仅提供文件阅读，解析与索引需连接服务端。', indexError: null,
      createdAt: now, updatedAt: now,
    }
    uploads.set(paper.id, buffer)
    papers.unshift(paper)
    return paper
  }

  if (resource === 'papers') {
    const paper = getPaper(id)
    if (action === 'notes' && method === 'get') {
      return page(notes.filter((note) => note.paperId === id && note.userId === user.id), params)
    }
    if (!paperAccess(paper, user.id)) fail('你无权阅读该论文。', 404)

    const key = user.id + ':' + id
    if (action === 'progress') {
      if (method === 'put') {
        if (data.lastPage < 1 || (paper.pageCount && data.lastPage > paper.pageCount)) fail('页码不合法。')
        progress.set(key, { paperId: id, ...data, updatedAt: now })
      }
      const saved = progress.get(key)
      if (saved) return { ...saved }
      return { paperId: id, lastPage: 1, status: 'UNREAD', updatedAt: null }
    }
    if (action === 'preference') {
      if (method === 'put') preferences.set(key, { paperId: id, ...data })
      return preferences.get(key) || { paperId: id, favorite: false, tags: [] }
    }
    if (action === 'reading-export') return exportRecords(paper, user.id)
    const items = personalItems(action)
    if (items) {
      if (method === 'get') {
        const mine = items.filter((item) => item.paperId === id && item.userId === user.id)
        if (action === 'terms' && params.q) {
          const q = params.q.toLowerCase()
          return page(mine.filter((item) => item.term.toLowerCase().includes(q)), params)
        }
        return page(mine, params)
      }
      if (data.pageNo && paper.pageCount && data.pageNo > paper.pageCount) fail('页码超出论文范围。')
      const item = { id: makeId(), userId: user.id, paperId: id, ...data, createdAt: now, updatedAt: now }
      if (action === 'questions') item.status = 'OPEN'
      items.unshift(item)
      return item
    }
    if (!action && method === 'get') return paper
    if (!action && (method === 'delete' || method === 'patch') && paper.ownerId !== user.id) fail('仅上传者可执行此操作。', 403)
    if (!action && method === 'delete') {
      if ([publications, notes, conversations].some((items) => items.some((item) => item.paperId === id))) {
        fail('论文存在组发布或个人记录，无法删除。', 409)
      }
      papers.splice(papers.indexOf(paper), 1)
      uploads.delete(id)
      return null
    }
    if (!action && method === 'patch') {
      Object.assign(paper, data, { updatedAt: now })
      return paper
    }
    if (action === 'file') {
      if (uploads.has(id)) return uploads.get(id).slice(0)
      const item = catalog.get(id)
      const url = new URL('./papers/' + item.arxiv + '.pdf', import.meta.url)
      const response = await fetch(url, { signal: config.signal })
      if (!response.ok || !response.headers.get('content-type')?.includes('application/pdf')) {
        fail('本地演示 PDF 缺失，请从 README 中的来源下载。', 404)
      }
      return response.arrayBuffer()
    }
    if (action === 'parse-status') {
      const { parseStatus, pageCount, parseError, indexStatus, indexError, indexVersion } = paper
      return { parseStatus, pageCount, parseError, indexStatus, indexError, indexVersion }
    }
    if (action === 'parse-retry' || action === 'index-retry') fail('请连接后端服务来重试处理。', 409)
    if (action === 'conversation' || action === 'conversations') {
      const mine = conversations.filter((item) => item.paperId === id && item.userId === user.id)
      if (method === 'get') return page(mine.map((item) => item.dto), params)
      if (action === 'conversation' && mine.length) return mine[0].dto
      const dto = { id: makeId(), paperId: id, userId: user.id, title: data?.title || null, createdAt: now, updatedAt: now }
      conversations.unshift({ ...dto, dto, messages: [] })
      return dto
    }
    if (action === 'notes' && method === 'post') {
      if (data.sourceMessageId) {
        const mine = conversations.filter((item) => item.paperId === id && item.userId === user.id)
        const messages = mine.flatMap((item) => item.messages)
        if (!messages.some((item) => item.id === data.sourceMessageId && item.role === 'ASSISTANT')) {
          fail('只能保存本论文中自己的助手回答。', 400)
        }
      }
      const note = {
        id: makeId(), paperId: id, userId: user.id, type: data.type || 'GENERAL', title: data.title || null,
        content: data.content, pageNo: data.pageNo || null, sourceMessageId: data.sourceMessageId || null, createdAt: now, updatedAt: now,
      }
      notes.unshift(note)
      return note
    }
  }

  if (resource === 'notes') {
    const note = find(notes, (item) => item.id === id && item.userId === user.id)
    if (method === 'delete') {
      notes.splice(notes.indexOf(note), 1)
      return null
    }
    Object.assign(note, data, { updatedAt: now })
    return note
  }

  if (resource === 'conversations' && !id && method === 'get') {
    return page(conversations.filter((item) => item.userId === user.id).map((item) => item.dto), params)
  }

  if (resource === 'conversations' && id && !action) {
    const item = find(conversations, (item) => item.id === id && item.userId === user.id)
    if (method === 'delete') {
      conversations.splice(conversations.indexOf(item), 1)
      return null
    }
    Object.assign(item.dto, data, { updatedAt: now })
    return item.dto
  }

  if (resource === 'conversations' && action === 'messages') {
    const conversation = find(conversations, (item) => item.id === id && item.userId === user.id)
    if (method === 'get') return page(conversation.messages, params)
    const paper = getPaper(conversation.paperId)
    if (!paperAccess(paper, user.id)) fail('当前没有论文访问权限。', 403)
    if (paper.parseStatus !== 'READY' || paper.indexStatus !== 'READY') fail('论文尚未完成解析和索引。', 409)
    const requestKey = id + ':' + data.clientRequestId
    const previous = answers.get(requestKey)
    if (previous) {
      if (previous.input !== JSON.stringify(data)) fail('同一请求编号的输入必须一致。', 409)
      return previous.result
    }
    const prompts = { METHOD: '提炼核心方法', INNOVATION: '归纳创新点', PREREQUISITES: '整理前置知识', OVERVIEW: '生成论文概览' }
    const message = { mode: data.mode, conversationId: id, createdAt: now }
    const userMessage = {
      ...message, id: makeId(), role: 'USER', content: data.question || data.selectedText || prompts[data.mode], citations: [], evidenceStatus: null,
    }
    const item = catalog.get(paper.id)
    const supported = data.mode === 'OVERVIEW' && Boolean(item)
    let content = '本地演示提供预先整理的论文概览。连接后端后可进行自由问答。'
    const citations = []
    if (supported) {
      content = '### 论文概览\n' + item.summary + ' [1]'
      citations.push({
        id: makeId(), chunkId: paper.id, pageNo: item.pageNo, excerpt: item.excerpt, citationNo: 1,
      })
    }
    const assistantMessage = {
      ...message, id: makeId(), role: 'ASSISTANT', content,
      citations, evidenceStatus: supported ? 'SUPPORTED' : 'INSUFFICIENT',
    }
    conversation.messages.push(userMessage, assistantMessage)
    conversation.dto.updatedAt = now
    const result = { userMessage, assistantMessage }
    answers.set(requestKey, { input: JSON.stringify(data), result })
    return result
  }

  if (resource === 'comments' && method === 'delete') {
    const comment = find(comments, (item) => item.id === id)
    const member = membership(comment.groupId, user.id)
    publication(comment.groupId, comment.paperId)
    if (!member || (member.role !== 'MENTOR' && comment.authorId !== user.id)) fail('你无权删除该评论。', 403)
    comment.deleted = true
    comment.content = ''
    return null
  }

  if (resource === 'groups') {
    if (!id && method === 'get') {
      return page(groups.filter((item) => membership(item.id, user.id))
        .map((group) => ({ ...group, myRole: membership(group.id, user.id).role })), params)
    }
    if (!id && method === 'post') {
      const group = { id: makeId(), name: data.name, description: data.description || null, createdAt: now }
      groups.unshift(group)
      memberships.push({ ...user, groupId: group.id, role: 'MENTOR', joinedAt: now })
      return { ...group, myRole: 'MENTOR' }
    }

    const member = membership(id, user.id)
    if (!member) fail('你无权访问该课题组。', 404)
    if (action === 'reading-list') {
      const list = []
      for (const entry of publications) {
        if (entry.groupId !== id || entry.withdrawn) continue
        const members = []
        for (const person of memberships) {
          if (person.groupId !== id) continue
          const state = progress.get(person.id + ':' + entry.paperId)
          members.push({
            userId: person.id, displayName: person.displayName,
            status: state?.status || 'UNREAD', lastPage: state?.lastPage || 1,
          })
        }
        list.push({ paperId: entry.paperId, title: getPaper(entry.paperId).title, members })
      }
      return page(list, params)
    }
    if (!action) {
      return { ...find(groups, (item) => item.id === id), myRole: member.role }
    }
    if (action === 'members' && method === 'get') {
      return page(memberships.filter((item) => item.groupId === id).map(memberData), params)
    }
    if (action === 'members' && method === 'post') {
      mentor(member)
      const account = find(accounts, (item) => item.username === data.username.toLowerCase())
      if (membership(id, account.id)) fail('该用户已加入小组。', 409)
      const newMember = { ...account, groupId: id, role: 'STUDENT', joinedAt: now }
      memberships.push(newMember)
      return memberData(newMember)
    }
    if (action === 'papers' && !parentId && method === 'get') {
      const items = publications.filter((item) => item.groupId === id && !item.withdrawn && matchPaper(getPaper(item.paperId), params.q))
      return page(items.map(publicPaper), params)
    }
    if (action === 'papers' && !parentId && method === 'post') {
      mentor(member)
      const paper = getPaper(data.paperId)
      if (paper.ownerId !== user.id) fail('仅能发布本人上传的论文。', 403)
      const existing = publications.find((item) => item.groupId === id && item.paperId === paper.id)
      if (existing && !existing.withdrawn) fail('论文已发布。', 409)
      const item = { groupId: id, paperId: paper.id, publishedBy: user.id, publishedAt: now, withdrawn: false }
      if (existing) Object.assign(existing, item)
      else publications.unshift(item)
      return publicPaper(item)
    }
    if (action === 'papers' && parentId) {
      const active = publication(id, parentId)
      if (method === 'delete' && !groupAction) {
        mentor(member)
        active.withdrawn = true
        return null
      }
      const samePaper = (item) => item.groupId === id && item.paperId === parentId
      if (groupAction === 'comments') {
        if (method === 'get') return page(comments.filter(samePaper), params)
        if (data.parentId) find(comments, (item) => samePaper(item) && item.id === data.parentId && !item.deleted)
        const comment = {
          id: makeId(), groupId: id, paperId: parentId, authorId: user.id, authorName: user.displayName,
          parentId: data.parentId || null, content: data.content, deleted: false, createdAt: now,
        }
        comments.push(comment)
        const mentions = data.content.match(/@[\w-]+/g) || []
        for (const person of memberships) {
          if (person.groupId !== id || person.id === user.id || !mentions.includes('@' + person.username)) continue
          notifications.unshift({
            id: makeId(), userId: person.id, kind: 'MENTION', sourceType: 'COMMENT', sourceId: comment.id,
            content: user.displayName + ' 提到了你：' + data.content, read: false, createdAt: now,
          })
        }
        return comment
      }
      if (groupAction === 'feedback') {
        if (method === 'get') {
          return page(feedback.filter((item) => samePaper(item) && (member.role === 'MENTOR' || item.userId === user.id)), params)
        }
        const entry = {
          id: makeId(), groupId: id, paperId: parentId, userId: user.id,
          displayName: user.displayName, content: data.content, createdAt: now,
        }
        feedback.push(entry)
        return entry
      }
    }
  }

  fail('演示接口未找到。', 404)
}
