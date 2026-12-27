<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { AnnotationMode } from 'pdfjs-dist'
import { EventBus, PDFLinkService, PDFViewer } from 'pdfjs-dist/web/pdf_viewer.mjs'
import 'pdfjs-dist/web/pdf_viewer.css'
import { paperFile } from '../api/papers'
import { loadPdfDocument } from '../pdf'

const props = defineProps({ paperId: { type: String, required: true }, zoom: String })
const emit = defineEmits(['ready', 'page-change', 'outline-change', 'note-selection', 'selection-explain', 'annotation-selection'])

const container = ref(null)
const pages = ref(null)
const loading = ref(true)
const error = ref('')
const selected = ref(null)
let eventBus
let loadingTask
let controller
let viewer
let links
let resizeObserver
let citation
let highlightTimer

function clearHighlight() {
  window.CSS.highlights?.delete('paper-citation')
  window.clearTimeout(highlightTimer)
}

function highlightCitation(pageNo) {
  if (!citation || citation.pageNo !== pageNo || !window.Highlight || !window.CSS.highlights) return
  const layer = viewer.getPageView(pageNo - 1).div.querySelector('.textLayer')
  if (!layer) return

  const walker = layer.ownerDocument.createTreeWalker(layer, NodeFilter.SHOW_TEXT)
  const nodes = []
  let text = ''
  while (walker.nextNode()) {
    const node = walker.currentNode
    if (!node.length) continue
    nodes.push({ node, start: text.length })
    text += node.textContent + (citation.startOffset == null ? ' ' : '')
  }

  const excerpt = citation.excerpt.trim().replace(/\s+/g, ' ')
  const start = citation.startOffset ?? text.indexOf(excerpt)
  const end = citation.endOffset ?? start + excerpt.length
  if (!excerpt || start < 0 || end > text.length || start >= end) return
  if (citation.startOffset == null && text.indexOf(excerpt, start + 1) >= 0) return
  if (text.slice(start, end).trim().replace(/\s+/g, ' ') !== excerpt) return

  const first = nodes.findLast((item) => item.start <= start)
  const last = nodes.findLast((item) => item.start <= end - 1)
  const range = layer.ownerDocument.createRange()
  range.setStart(first.node, start - first.start)
  range.setEnd(last.node, end - last.start)
  clearHighlight()
  window.CSS.highlights.set('paper-citation', new Highlight(range))
  const paragraphTop = range.getBoundingClientRect().top
  const visible = container.value.getBoundingClientRect()
  if (paragraphTop < visible.top || paragraphTop >= visible.bottom - 36) {
    const behavior = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'
    container.value.scrollBy({ top: paragraphTop - visible.top - 40, behavior })
  }
  highlightTimer = window.setTimeout(clearHighlight, 1200)
  citation = null
}

function readSelection() {
  selected.value = null
  const selection = window.getSelection()
  if (!selection?.rangeCount || selection.isCollapsed) return
  const range = selection.getRangeAt(0)
  const startElement = range.startContainer.nodeType === Node.ELEMENT_NODE ? range.startContainer : range.startContainer.parentElement
  const endElement = range.endContainer.nodeType === Node.ELEMENT_NODE ? range.endContainer : range.endContainer.parentElement
  const start = startElement?.closest('.textLayer')
  const end = endElement?.closest('.textLayer')
  if (!start || start !== end || !pages.value?.contains(start)) return
  const text = range.toString()
  if (!text.trim()) return
  const before = range.cloneRange()
  before.selectNodeContents(start)
  before.setEnd(range.startContainer, range.startOffset)
  const startOffset = before.toString().length
  selected.value = {
    pageNo: Number(start.closest('.page').dataset.pageNumber),
    excerpt: text,
    startOffset,
    endOffset: startOffset + text.length,
  }
}

function useSelection(kind) {
  if (!selected.value) return
  emit('note-selection', { ...selected.value, kind })
  window.getSelection()?.removeAllRanges()
}

function explainSelection(mode) {
  if (!selected.value) return
  emit('selection-explain', { mode, pageNo: selected.value.pageNo, excerpt: selected.value.excerpt })
  window.getSelection()?.removeAllRanges()
}

function annotateSelection() {
  if (!selected.value) return
  emit('annotation-selection', { pageNo: selected.value.pageNo, quote: selected.value.excerpt })
  window.getSelection()?.removeAllRanges()
}

async function getOutline(pdf, items, prefix = '') {
  const outline = []
  for (const item of items) {
    if (!item.dest && !item.items.length) continue
    const id = prefix + String(outline.length + 1)
    const destination = typeof item.dest === 'string' ? await pdf.getDestination(item.dest) : item.dest
    let pageNo = null
    if (destination) {
      const pageReference = destination[0]
      const pageIndex = Number.isInteger(pageReference) ? pageReference : await pdf.getPageIndex(pageReference)
      pageNo = pageIndex + 1
    }
    outline.push({
      id, pageNo,
      title: item.title,
      destination,
      children: await getOutline(pdf, item.items, id + '.'),
    })
  }
  return outline
}

async function loadOutline(pdf, signal) {
  try {
    const items = await pdf.getOutline()
    if (signal.aborted || !items) return
    const outline = await getOutline(pdf, items)
    if (!signal.aborted) emit('outline-change', outline)
  } catch {
    if (!signal.aborted) console.warn('无法读取 PDF 目录，正文仍可阅读。')
  }
}

async function releasePdf() {
  if (!loadingTask) return
  const task = loadingTask
  loadingTask = null
  try {
    await task.destroy()
  } catch {
    console.warn('无法释放 PDF 阅读器资源。')
  }
}

async function load() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''
  emit('outline-change', [])
  try {
    const bytes = await paperFile(props.paperId, request.signal)
    if (request.signal.aborted) return
    loadingTask = loadPdfDocument(bytes)
    const pdf = await loadingTask.promise
    if (request.signal.aborted) return
    links.setDocument(pdf)
    viewer.setDocument(pdf)
    loadOutline(pdf, request.signal)
  } catch (failure) {
    if (request.signal.aborted) return
    error.value = failure.name === 'PasswordException' ? '此 PDF 需要密码。' : failure.message
    loading.value = false
    await releasePdf()
  }
}

function applyZoom() {
  if (viewer?.pagesCount) viewer.currentScaleValue = props.zoom === 'fit' ? 'page-width' : props.zoom
}

function goToCitation(target) {
  if (!viewer || target.pageNo < 1 || target.pageNo > viewer.pagesCount) return
  clearHighlight()
  citation = target.excerpt ? target : null
  viewer.scrollPageIntoView({ pageNumber: target.pageNo })
  highlightCitation(target.pageNo)
}

async function goToInitialCitation(target) {
  const signal = controller?.signal
  try {
    await viewer?.pagesPromise
    await new Promise((resolve) => requestAnimationFrame(resolve))
    if (!signal?.aborted) goToCitation(target)
  } catch {
    if (!signal?.aborted) console.warn('PDF 尚未成功初始化，无法跳到关联页。')
  }
}

async function goToDestination(destination) {
  if (!destination) return
  await links.goToDestination(destination)
}

defineExpose({ goToCitation, goToDestination, goToInitialCitation })
watch(() => props.zoom, applyZoom)

onMounted(async () => {
  await nextTick()
  eventBus = new EventBus()
  links = new PDFLinkService({ eventBus })
  viewer = new PDFViewer({
    container: container.value, viewer: pages.value, eventBus, linkService: links,
    annotationMode: AnnotationMode.DISABLE, supportsPinchToZoom: false,
  })
  links.setViewer(viewer)
  eventBus.on('pagesinit', () => {
    applyZoom()
    loading.value = false
    emit('ready', viewer.pagesCount)
  })
  eventBus.on('pagechanging', ({ pageNumber }) => emit('page-change', pageNumber))
  eventBus.on('textlayerrendered', ({ pageNumber }) => highlightCitation(pageNumber))
  resizeObserver = new ResizeObserver(() => {
    if (props.zoom === 'fit') applyZoom()
  })
  resizeObserver.observe(container.value)
  window.document.addEventListener('selectionchange', readSelection)
  load()
})

onBeforeUnmount(() => {
  controller?.abort()
  resizeObserver?.disconnect()
  window.document.removeEventListener('selectionchange', readSelection)
  clearHighlight()
  if (viewer) viewer.setDocument(null)
  releasePdf()
})
</script>

<template>
  <div class="pdf-area" aria-label="PDF 连续阅读">
    <div ref="container" class="pdf-scroll" tabindex="0" aria-label="PDF 滚动区域">
      <div ref="pages" class="pdfViewer"></div>
    </div>
    <div v-if="selected" class="selection-actions" @pointerdown.prevent>
      <button class="button" type="button" @click="useSelection('excerpt')">添加摘录</button>
      <button class="button" type="button" @click="useSelection('thought')">记录思考</button>
      <button class="button" type="button" @click="annotateSelection">添加批注</button>
      <button class="button" type="button" @click="explainSelection('EXPLAIN')">解释</button>
      <button class="button" type="button" @click="explainSelection('TRANSLATE')">翻译</button>
    </div>
    <div v-if="loading" class="pdf-state" role="status">正在打开 PDF…</div>
    <div v-else-if="error" class="pdf-state">
      <p class="error" role="alert">{{ error }}</p>
      <button class="button" @click="load">重新加载 PDF</button>
    </div>
  </div>
</template>

<style scoped>
.pdf-area { position: relative; min-height: 0; min-width: 0; border-radius: 14px; background: #e9e0d3; overflow: hidden; border: 1px solid #ded3c6; }
.pdf-scroll { position: absolute; inset: 0; overflow: auto; overscroll-behavior: contain; }
.pdfViewer { padding-block: 14px 3px; --page-margin: 0 auto 14px; --page-border: 1px solid #ddd3c5; }
:deep(.page) { box-shadow: 0 3px 11px #4c32161c; }
.pdf-state { position: absolute; inset: 0; display: flex; flex-direction: column; justify-content: center; align-items: center; background: #f6f0e8; padding: 18px; }
.selection-actions { position: absolute; z-index: 2; right: 12px; bottom: 12px; display: flex; gap: 7px; padding: 7px; border: 1px solid var(--line); border-radius: 12px; background: var(--paper); box-shadow: var(--shadow); }
.selection-actions .button { min-height: 33px; padding: 5px 10px; font-size: 13px; }
</style>

<style>
::highlight(paper-citation) { background-color: #f5cc597a; color: transparent; }
</style>
