<script setup>
import { p1Enabled } from '../features'
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { AnnotationMode } from 'pdfjs-dist'
import { EventBus, PDFLinkService, PDFViewer } from 'pdfjs-dist/web/pdf_viewer.mjs'
import 'pdfjs-dist/web/pdf_viewer.css'
import { paperFile } from '../api/papers'
import { loadPdfDocument } from '../pdf'

const props = defineProps({ paperId: { type: String, required: true }, zoom: String })
const emit = defineEmits(['ready', 'page-change', 'outline-change', 'note-selection', 'selection-explain', 'annotation-selection', 'collect'])

const container = ref(null)
const pages = ref(null)
const loading = ref(true)
const error = ref('')
const selected = ref(null)
const toolbar = ref(null)
const moreActions = ref(false)
const toolbarStyle = ref(null)
let eventBus
let loadingTask
let controller
let viewer
let links
let resizeObserver
let citation
let highlightTimer
let selectionBox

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
    text += node.textContent
  }

  let start = citation.startOffset
  let end = citation.endOffset
  const excerpt = citation.excerpt.replace(/\s/g, '')
  if (!excerpt) return
  if (start == null) {
    // 服务器摘录的换行和 PDF 文本层可能不同，匹配后映射回原始字符偏移。
    const compact = text.replace(/\s/g, '')
    const index = compact.indexOf(excerpt)
    if (index < 0 || compact.indexOf(excerpt, index + 1) >= 0) return
    let offset = 0
    for (let i = 0; i < text.length; i += 1) {
      if (/\s/.test(text[i])) continue
      if (offset === index) start = i
      offset += 1
      if (offset === index + excerpt.length) {
        end = i + 1
        break
      }
    }
  }
  if (text.slice(start, end).replace(/\s/g, '') !== excerpt) return
  const first = nodes.findLast((item) => item.start <= start)
  const last = nodes.findLast((item) => item.start < end)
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

// PDF.js 的换行和页尾辅助元素可能覆盖整页，只测量文字节点。
function selectionBounds(range, layer) {
  const walker = document.createTreeWalker(layer, NodeFilter.SHOW_TEXT)
  const part = document.createRange()
  let bounds = null
  while (walker.nextNode()) {
    const node = walker.currentNode
    if (!range.intersectsNode(node)) continue
    part.selectNodeContents(node)
    if (node === range.startContainer) part.setStart(node, range.startOffset)
    if (node === range.endContainer) part.setEnd(node, range.endOffset)
    if (!part.toString().trim()) continue
    const rect = part.getBoundingClientRect()
    if (!rect.width || !rect.height) continue
    if (!bounds) bounds = rect.toJSON()
    bounds.top = Math.min(bounds.top, rect.top)
    bounds.bottom = Math.max(bounds.bottom, rect.bottom)
    bounds.left = Math.min(bounds.left, rect.left)
    bounds.right = Math.max(bounds.right, rect.right)
  }
  return bounds
}

function positionToolbar() {
  if (!toolbar.value || !selected.value) return
  const selection = window.getSelection()
  const layer = viewer.getPageView(selected.value.pageNo - 1)?.div.querySelector('.textLayer')
  if (!layer || !selection.rangeCount) {
    toolbarStyle.value = null
    return
  }
  const range = selection.getRangeAt(0)
  const area = container.value.getBoundingClientRect()
  const page = layer.getBoundingClientRect()
  // 滚动只更新页面位置，选区改变或缩放后才重新测量文字。
  if (!selectionBox || selectionBox.width !== page.width || selectionBox.height !== page.height) {
    const bounds = selectionBounds(range, layer)
    if (!bounds) {
      toolbarStyle.value = null
      return
    }
    selectionBox = {
      width: page.width, height: page.height,
      top: bounds.top - page.top, bottom: bounds.bottom - page.top,
      left: bounds.left - page.left, right: bounds.right - page.left,
    }
  }
  const rect = {
    top: page.top + selectionBox.top, bottom: page.top + selectionBox.bottom,
    left: page.left + selectionBox.left, right: page.left + selectionBox.right,
  }
  const top = Math.max(area.top, page.top)
  const bottom = Math.min(area.top + container.value.clientHeight, page.bottom)
  const right = area.left + container.value.clientWidth
  if (rect.bottom <= top || rect.top >= bottom || rect.right <= area.left || rect.left >= right) {
    toolbarStyle.value = null
    return
  }

  const gap = 8
  const bar = toolbar.value.getBoundingClientRect()
  if (bottom - top < bar.height + gap * 2) {
    toolbarStyle.value = null
    return
  }
  const center = (rect.left + rect.right) / 2
  const x = Math.max(area.left + gap, Math.min(center - bar.width / 2, right - bar.width - gap))
  const above = rect.top - bar.height - gap
  const below = rect.bottom + gap
  const lastTop = bottom - bar.height - gap
  const backwards = selection.focusNode === range.startContainer && selection.focusOffset === range.startOffset
  let y = below
  if (below > lastTop || (backwards && above >= top + gap)) y = above
  if (y < top + gap) y = backwards ? top + gap : lastTop
  toolbarStyle.value = { left: x - area.left + 'px', top: y - area.top + 'px', visibility: 'visible' }
}

function dismissSelection(event) {
  if (event.key === 'Escape' && selected.value) window.getSelection().removeAllRanges()
}

function toggleActions() {
  moreActions.value = !moreActions.value
  nextTick(positionToolbar)
}

function readSelection() {
  selectionBox = null
  toolbarStyle.value = null
  moreActions.value = false
  selected.value = null
  const selection = window.getSelection()
  if (!selection?.rangeCount || selection.isCollapsed) return
  const range = selection.getRangeAt(0)
  const startElement = range.startContainer.nodeType === Node.ELEMENT_NODE ? range.startContainer : range.startContainer.parentElement
  const endElement = range.endContainer.nodeType === Node.ELEMENT_NODE ? range.endContainer : range.endContainer.parentElement
  const start = startElement?.closest('.textLayer')
  const end = endElement?.closest('.textLayer')
  if (!start || start !== end || !pages.value?.contains(start)) return
  // PDF.js 用换行元素分隔各行，直接读取 Range 会把相邻英文单词粘在一起。
  const text = selection.toString().replace(/\s*\n\s*/g, ' ').trim()
  if (!text) return
  const before = range.cloneRange()
  before.selectNodeContents(start)
  before.setEnd(range.startContainer, range.startOffset)
  const startOffset = before.toString().length
  selected.value = {
    pageNo: Number(start.closest('.page').dataset.pageNumber),
    excerpt: text,
    startOffset,
    endOffset: startOffset + range.toString().length,
  }
  nextTick(positionToolbar)
}

function collect(kind) {
  const selection = { ...selected.value, kind }
  if (kind === 'annotations') {
    emit('annotation-selection', { pageNo: selection.pageNo, quote: selection.excerpt })
  } else if (kind === 'terms' || kind === 'questions') {
    emit('collect', selection)
  } else {
    emit('note-selection', selection)
  }
  window.getSelection().removeAllRanges()
}

function askAboutSelection(mode) {
  emit('selection-explain', { mode, pageNo: selected.value.pageNo, excerpt: selected.value.excerpt })
  window.getSelection().removeAllRanges()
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
watch(() => props.zoom, () => {
  applyZoom()
  nextTick(positionToolbar)
})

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
    positionToolbar()
  })
  resizeObserver.observe(container.value)
  document.addEventListener('keydown', dismissSelection)
  window.document.addEventListener('selectionchange', readSelection)
  load()
})

onBeforeUnmount(() => {
  controller?.abort()
  resizeObserver?.disconnect()
  document.removeEventListener('keydown', dismissSelection)
  window.document.removeEventListener('selectionchange', readSelection)
  clearHighlight()
  if (viewer) viewer.setDocument(null)
  releasePdf()
})
</script>

<template>
  <div class="pdf-area" aria-label="PDF 连续阅读">
    <div ref="container" class="pdf-scroll" @scroll.passive="positionToolbar" tabindex="0" aria-label="PDF 滚动区域">
      <div ref="pages" class="pdfViewer"></div>
    </div>
    <div
      v-if="selected" ref="toolbar" class="selection-actions" :style="toolbarStyle"
      role="group" aria-label="选区操作" @pointerdown.prevent
    >
      <template v-if="!moreActions">
        <button v-if="p1Enabled" type="button" @click="askAboutSelection('EXPLAIN')">解释</button>
        <button v-if="p1Enabled" type="button" @click="askAboutSelection('TRANSLATE')">翻译</button>
        <button type="button" @click="askAboutSelection('ASK')">提问</button>
        <span class="divider" aria-hidden="true"></span>
        <button type="button" @click="collect('excerpt')">摘录</button>
        <button type="button" @click="collect('annotations')">批注</button>
        <button type="button" aria-label="更多选区操作" title="记录思考、术语或问题" @click="toggleActions">更多</button>
      </template>
      <template v-else>
        <button type="button" @click="toggleActions">返回</button>
        <span class="divider" aria-hidden="true"></span>
        <button type="button" @click="collect('thought')">记录思考</button>
        <button type="button" @click="collect('terms')">记术语</button>
        <button v-if="p1Enabled" type="button" @click="collect('questions')">记问题</button>
      </template>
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
.selection-actions {
  position: absolute;
  z-index: 2;
  visibility: hidden;
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  width: max-content;
  max-width: calc(100% - 32px);
  padding: 4px;
  gap: 2px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: #fffdf9;
  box-shadow: 0 3px 14px #50321621;
}
.selection-actions button {
  color: var(--ink);
  white-space: nowrap;
  min-height: 30px;
  padding: 5px 8px;
  font-size: 13px;
  font-weight: 500;
  border: 0;
  border-radius: 7px;
  background: transparent;
  transition: background-color 150ms ease;
}
.selection-actions .divider { width: 1px; background: var(--line); margin: 6px 1px; }
.selection-actions button:nth-child(-n+3) { color: var(--accent); font-weight: 600; }
.selection-actions button:hover { background: #f5e9da; }
</style>

<style>
::highlight(paper-citation) { background-color: #f5cc597a; color: transparent; }
</style>
