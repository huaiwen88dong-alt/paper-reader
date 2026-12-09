import { loadPdfDocument } from './pdf'

const abstractStart = /^(?:abstract\b|摘\s*要)\s*[.:：—-]?\s*/i
const nextSection = /^(?:\d+(?:\.\d+)*[.)]?\s*)?(?:introduction\b|keywords\b|index terms\b|contents\b|引言|绪论|关键词)/i
const affiliation = /\b(?:university|universit[yé]|institute|department|school|college|research|laborator\w*|polytechnic|google|microsoft|facebook|center|centre|foundation|technolog\w*|inc|corp)\b/i
const personName = /^(?:\p{Lu}[\p{L}.'’\-]*)(?:\s+(?:\p{Lu}[\p{L}.'’\-]*|de|del|da|van|von|la)){1,4}$/u

function cleanText(value, limit) {
  if (Array.isArray(value)) value = value.join(', ')
  if (typeof value !== 'string') return ''
  return value.replace(/\s+/g, ' ').trim().slice(0, limit).trim()
}

function findTitleRows(tokens, pageHeight) {
  const rows = []
  for (const item of tokens) {
    if (item.y < pageHeight * .53) continue
    let row = rows.find((entry) => Math.abs(entry.y - item.y) < 2)
    if (!row) {
      row = { y: item.y, size: item.height, parts: [] }
      rows.push(row)
    }
    row.size = Math.max(row.size, item.height)
    row.parts.push(item)
  }
  rows.sort((a, b) => b.y - a.y)
  const largest = Math.max(...rows.map((row) => row.size))
  if (largest < 12) return []
  const first = rows.findIndex((row) => row.size >= largest * .95)
  if (first < 0) return []
  const title = [rows[first]]
  for (const row of rows.slice(first + 1)) {
    if (title.length === 4 || row.size < largest * .9 || title.at(-1).y - row.y > largest * 1.6) break
    title.push(row)
  }
  return title
}

function joinTitleRow(row) {
  const parts = row.parts.sort((a, b) => a.x - b.x)
  let text = ''
  let right = 0
  for (const item of parts) {
    if (text && item.x - right > item.height * .17 && !/^[:;,]/.test(item.text)) text += ' '
    text += item.text
    right = item.x + item.width
  }
  return text
}

function firstPageFields(content, pageHeight) {
  const tokens = content.items
    .filter((item) => item.str?.trim() && Math.abs(item.transform[1]) < 1)
    .map((item) => ({
      text: item.str.trim(), x: item.transform[4], y: item.transform[5], height: item.height, width: item.width,
    }))
  const abstractIndex = tokens.findIndex((item) => abstractStart.test(item.text))
  const head = abstractIndex < 0 ? tokens : tokens.slice(0, abstractIndex)
  const titleRows = findTitleRows(head, pageHeight)
  const title = cleanText(titleRows.map(joinTitleRow).join(' '), 300)
  const names = new Set()
  if (titleRows.length && abstractIndex >= 0) {
    const titleBottom = titleRows.at(-1).y
    const abstractY = tokens[abstractIndex].y
    const affiliationRows = head.filter((item) => affiliation.test(item.text)).map((item) => item.y)
    for (const item of head) {
      if (item.y >= titleBottom - 3 || item.y <= abstractY + 3) continue
      if (affiliationRows.some((y) => Math.abs(y - item.y) < 2)) continue
      for (const part of item.text.split(/[,;、，]/)) {
        const name = part.trim()
        if (personName.test(name) || /^\p{Script=Han}{2,4}$/u.test(name) || /^[A-Za-z]+-[A-Z]+$/.test(name)) names.add(name)
      }
    }
  }

  const abstract = []
  if (abstractIndex >= 0) {
    const marker = tokens[abstractIndex]
    abstract.push(marker.text.replace(abstractStart, ''))
    let previous = marker
    for (const item of tokens.slice(abstractIndex + 1)) {
      if (nextSection.test(item.text) || previous.y - item.y > Math.max(45, previous.height * 4)) break
      if (/^\d+[.)]?$/.test(item.text)) continue
      abstract.push(item.text)
      previous = item
    }
  }

  return {
    title,
    authors: cleanText([...names], 500),
    abstractText: cleanText(abstract.join(' ').replace(/(\p{L})-\s+(?=\p{Ll})/gu, '$1'), 10000),
  }
}

export async function extractPaperMetadata(file, signal) {
  const bytes = await file.arrayBuffer()
  signal.throwIfAborted()
  const task = loadPdfDocument(bytes)
  let cleanup

  function release() {
    if (!cleanup) {
      cleanup = task.destroy().catch(() => {
        console.warn('无法释放论文信息提取所用的 PDF 资源。')
      })
    }
    return cleanup
  }

  function abort() {
    release()
  }

  signal.addEventListener('abort', abort, { once: true })
  try {
    const pdf = await task.promise
    const [{ info, metadata }, firstPage] = await Promise.all([pdf.getMetadata(), pdf.getPage(1)])
    const content = await firstPage.getTextContent()
    const fallback = firstPageFields(content, firstPage.getViewport({ scale: 1 }).height)
    const title = cleanText(metadata?.get('dc:title') || info.Title, 300)
    const authors = cleanText(metadata?.get('dc:creator') || info.Author, 500)
    const description = cleanText(metadata?.get('dc:description') || info.Subject, 10000)
    return {
      title: title && !/^(?:untitled|unknown|microsoft word)\b/i.test(title) ? title : fallback.title,
      authors: authors && !/^(?:unknown|anonymous|author)$/i.test(authors) ? authors : fallback.authors,
      abstractText: fallback.abstractText || (description.length >= 60 ? description : ''),
    }
  } finally {
    signal.removeEventListener('abort', abort)
    await release()
  }
}
