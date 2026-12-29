<script setup>
import { p1Enabled } from '../features'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowDown, ArrowLeft, Check, Download, Expand, Fold, MagicStick, Notebook } from '@element-plus/icons-vue'
import { ElMessage, ElSplitter, ElSplitterPanel } from 'element-plus'
import { session } from '../api/client'
import { retryStage } from '../api/papers'
import { noteLocation } from '../api/notes'
import { getProgress, saveProgress } from '../api/progress'
import { exportReading } from '../api/export'
import { usePaper } from '../api/usePaper'
import { rememberPrivateRecord } from '../privateRecords'
import { recordPaperOpened } from '../readingHistory'
import PdfViewer from '../components/PdfViewer.vue'
import AssistantPanel from '../components/AssistantPanel.vue'
import AnnotationsPanel from '../components/AnnotationsPanel.vue'
import ConversationBar from '../components/ConversationBar.vue'
import NotesPanel from '../components/NotesPanel.vue'
import QuestionsPanel from '../components/QuestionsPanel.vue'
import TermsPanel from '../components/TermsPanel.vue'

const route = useRoute()
const paperId = route.params.paperId
const readerId = session.value.user.id
const { paper, loading, error, accessDenied, statusError, checkingStatus, load, refreshStatus } = usePaper(paperId)
const outlineOpen = ref(true)
const mobilePanel = ref('')
const tab = ref('assistant')
const categories = [
  { id: 'notes', label: '摘记' },
  { id: 'annotations', label: '批注' },
  { id: 'terms', label: '术语' },
]
if (p1Enabled) categories.push({ id: 'questions', label: '问题' })
const category = ref('notes')
// 首次打开才加载，之后切换只隐藏面板，保留草稿和滚动位置。
const visited = ref(new Set())
const termSelection = ref(null)
const questionSelection = ref(null)
const zoom = ref('fit')
const zoomOptions = [
  { value: 'fit', label: '适合宽度' },
  { value: '0.75', label: '75%' },
  { value: '1', label: '100%' },
  { value: '1.25', label: '125%' },
  { value: '1.5', label: '150%' },
]
const zoomLabel = computed(() => zoomOptions.find((option) => option.value === zoom.value).label)
const currentPage = ref(0)
const pageCount = ref(0)
const outline = ref([])
const viewer = ref(null)
const noteDraft = ref(null)
const retrying = ref(false)
const retryError = ref('')
const explainRequest = ref(null)
const annotationSelection = ref(null)
const notesPanel = ref(null)
const assistantBusy = ref(false)
const conversationId = ref('')
const conversationBar = ref(null)
const conversationsReady = ref(false)
const progressStatusOptions = [
  { value: 'UNREAD', label: '未读' },
  { value: 'READING', label: '阅读中' },
  { value: 'READ', label: '已读' },
  { value: 'REVIEW', label: '待复习' },
]
const progress = ref({ lastPage: 1, status: 'UNREAD' })
const progressLoaded = ref(false)
const progressError = ref('')
const progressSaving = ref(false)
const exporting = ref(false)
const exportError = ref('')
let progressTimer
let queuedProgress = null
const progressLabel = computed(() => progressStatusOptions.find((item) => item.value === progress.value.status).label)
const aiReady = computed(() => paper.value?.parseStatus === 'READY' && paper.value.indexStatus === 'READY' && !retrying.value)
const statusMessage = computed(() => {
  if (!paper.value) return ''
  const { parseStatus, indexStatus, parseError, indexError } = paper.value
  if (parseStatus === 'FAILED') return parseError ? '论文解析失败：' + parseError : '论文解析失败，仍可阅读 PDF。'
  if (parseStatus === 'PARSING') return '正在解析论文，PDF 仍可阅读。'
  if (parseStatus !== 'READY') return '论文等待解析，可阅读 PDF。页数确认前新笔记不向服务器保存页码。'
  if (indexStatus === 'FAILED') return indexError ? '论文索引失败：' + indexError : '论文索引失败，仍可阅读 PDF。'
  if (indexStatus === 'INDEXING') return '正在建立索引，完成后可使用 AI。'
  if (indexStatus !== 'READY') return '论文等待建立索引，完成后可使用 AI。'
  return ''
})
const retryAction = computed(() => {
  if (!paper.value || paper.value.ownerId !== session.value?.user.id) return null
  if (paper.value.parseStatus === 'FAILED') return 'parse'
  if (paper.value.parseStatus === 'READY' && paper.value.indexStatus === 'FAILED') return 'index'
  return null
})
const retryLabel = computed(() => {
  if (retrying.value) return '正在提交…'
  return retryAction.value === 'parse' ? '重试解析' : '重试索引'
})
const outlineProps = { label: 'title', children: 'children' }
const back = computed(() => ({ name: 'paper', params: { paperId }, query: route.query }))
const currentSection = computed(() => {
  const page = currentPage.value
  let current

  function visit(items) {
    for (const item of items) {
      if (item.pageNo && item.pageNo <= page && (!current || item.pageNo >= current.pageNo)) {
        current = item
      }
      visit(item.children)
    }
  }

  visit(outline.value)
  return current?.id
})

function showOnMobile(panel) {
  mobilePanel.value = mobilePanel.value === panel ? '' : panel
}

async function openPdf(totalPages) {
  pageCount.value = totalPages
  currentPage.value = 1
  recordPaperOpened(paperId)
  const pageNo = Number(route.query.page)
  if (Number.isInteger(pageNo) && pageNo >= 1 && pageNo <= totalPages) {
    let location = { excerpt: window.history.state?.citationExcerpt }
    if (route.query.note) location = noteLocation({ paperId, id: route.query.note })
    viewer.value?.goToInitialCitation({ ...location, pageNo })
  }
  if (p1Enabled) await loadProgress()
}

function openCategory(id) {
  category.value = id
  visited.value.add(id)
  tab.value = 'notes'
  mobilePanel.value = 'tools'
}

function noteFromSelection(selection) {
  const excerpt = selection.kind === 'excerpt'
  openCategory('notes')
  noteDraft.value = {
    kind: excerpt ? '阅读摘录' : '个人思考',
    type: excerpt ? 'GENERAL' : 'INSIGHT',
    pageNo: paper.value.pageCount ? selection.pageNo : undefined,
    content: excerpt ? selection.excerpt.trim() : '',
    location: selection,
  }
}

watch(paper, (value) => {
  if (value) rememberPrivateRecord(paperId, value.title)
})

function rememberConversation(conversationId) {
  if (paper.value) rememberPrivateRecord(paperId, paper.value.title, conversationId)
}

async function retryProcessing() {
  const stage = retryAction.value
  if (!stage || retrying.value) return
  retrying.value = true
  retryError.value = ''
  try {
    await retryStage(paperId, stage)
    await refreshStatus()
  } catch (failure) {
    retryError.value = failure.message
  } finally {
    retrying.value = false
  }
}

function followCitation(citation) {
  viewer.value?.goToCitation(citation)
  mobilePanel.value = ''
}

function followOutline(item) {
  viewer.value.goToDestination(item.destination)
  mobilePanel.value = ''
}

async function loadProgress() {
  progressError.value = ''
  try {
    const result = await getProgress(paperId)
    progress.value = result
    const target = Number(route.query.page)
    const explicitPage = Number.isInteger(target) && target > 0 && target <= pageCount.value
    if (!explicitPage && currentPage.value === 1 && result.lastPage > 1 && result.lastPage <= pageCount.value) {
      await viewer.value?.goToInitialCitation({ pageNo: result.lastPage })
    }
    progressLoaded.value = true
    scheduleProgress()
  } catch (failure) {
    progressError.value = failure.message
  }
}

// 串行写入，快速翻页时只保留最后一次待保存的进度。
async function persistProgress() {
  clearTimeout(progressTimer)
  progressTimer = null
  if (!progressLoaded.value || !currentPage.value || session.value?.user.id !== readerId) return
  const data = { lastPage: currentPage.value, status: progress.value.status }
  queuedProgress = data
  if (progressSaving.value) return
  progressSaving.value = true
  try {
    while (queuedProgress && session.value?.user.id === readerId) {
      const next = queuedProgress
      queuedProgress = null
      progressError.value = ''
      const saved = await saveProgress(paperId, next)
      progress.value.updatedAt = saved.updatedAt
      progress.value.lastPage = next.lastPage
    }
  } catch (failure) {
    progressError.value = failure.message
  } finally {
    progressSaving.value = false
    if (queuedProgress && session.value?.user.id === readerId) persistProgress()
  }
}

function changeStatus(status) {
  progress.value.status = status
  persistProgress()
}

function scheduleProgress() {
  clearTimeout(progressTimer)
  progressTimer = null
  if (!progressLoaded.value || !currentPage.value) return
  const started = progress.value.status === 'UNREAD' && (!progress.value.updatedAt || currentPage.value !== progress.value.lastPage)
  if (started) progress.value.status = 'READING'
  if (started || currentPage.value !== progress.value.lastPage || progressSaving.value) {
    progressTimer = setTimeout(persistProgress, 800)
  }
}

function retryProgress() {
  if (progressLoaded.value) persistProgress()
  else loadProgress()
}

function flushProgress() {
  if (progressTimer || progressError.value) persistProgress()
}

function explainSelection(payload) {
  if (!aiReady.value) {
    ElMessage.info('论文解析和索引完成后即可使用 AI 助手。')
    return
  }
  explainRequest.value = payload
  tab.value = 'assistant'
  mobilePanel.value = 'tools'
}

function annotationFromSelection(payload) {
  annotationSelection.value = payload
  openCategory('annotations')
}

function collectSelection(selection) {
  if (selection.kind === 'terms') termSelection.value = selection
  else questionSelection.value = selection
  openCategory(selection.kind)
}

async function exportRecords() {
  if (exporting.value || !paper.value) return
  exporting.value = true
  exportError.value = ''
  try {
    await exportReading(paperId, paper.value.title)
  } catch (failure) {
    exportError.value = failure.message
  } finally {
    exporting.value = false
  }
}

watch(currentPage, scheduleProgress)
function saveWhenHidden() {
  if (document.hidden) flushProgress()
}

onMounted(() => document.addEventListener('visibilitychange', saveWhenHidden))
onBeforeUnmount(() => {
  document.removeEventListener('visibilitychange', saveWhenHidden)
  flushProgress()
})
</script>

<template>
  <div class="reader">
    <header class="reader-header">
      <RouterLink class="icon-button" :to="back" aria-label="返回论文详情"><ArrowLeft /></RouterLink>
      <img class="document-icon" src="/brand/paperlark-symbol.svg" alt="" width="38" height="38" />
      <div class="document-title">
        <h1 :title="paper?.title">{{ paper?.title || '论文阅读工作台' }}</h1>
        <p v-if="paper?.authors">{{ paper.authors }}</p>
      </div>
      <span class="page-count" aria-live="off">{{ pageCount ? (currentPage || 1) + ' / ' + pageCount : '—' }}</span>
      <select
        v-if="p1Enabled && paper" class="progress-status" :value="progress.status" :disabled="progressSaving || !progressLoaded"
        :aria-label="'阅读状态，当前' + progressLabel"
        @change="changeStatus($event.target.value)"
      >
        <option v-for="option in progressStatusOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
      </select>
      <el-dropdown trigger="click" placement="bottom-end" @command="zoom = $event">
        <button class="zoom-trigger" type="button" :aria-label="'PDF 缩放，当前' + zoomLabel">
          <span>{{ zoomLabel }}</span>
          <ArrowDown class="zoom-chevron" aria-hidden="true" />
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-for="option in zoomOptions" :key="option.value" :command="option.value"
              class="zoom-option" :class="{ 'is-current': option.value === zoom }"
              :aria-current="option.value === zoom ? 'true' : undefined"
            >
              <span>{{ option.label }}</span>
              <Check v-if="option.value === zoom" aria-hidden="true" />
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <button class="icon-button desktop-outline" :aria-expanded="outlineOpen" aria-label="切换论文目录" @click="outlineOpen = !outlineOpen"><Fold v-if="outlineOpen" /><Expand v-else /></button>
      <button v-if="p1Enabled && paper" class="icon-button" type="button" :disabled="exporting" aria-label="导出个人记录" title="导出个人记录" @click="exportRecords"><Download /></button>
      <button class="button mobile-button" @click="showOnMobile('outline')">目录</button>
      <button class="button mobile-button" :aria-expanded="mobilePanel === 'tools'" @click="showOnMobile('tools')">AI／笔记</button>
    </header>

    <div v-if="loading && !paper" class="empty" role="status">正在打开论文…</div>
    <div v-else-if="!paper" class="empty">
      <p class="error" role="alert">{{ error }}</p>
      <RouterLink v-if="accessDenied" class="button" :to="{ name: 'records', params: { paperId } }">查看私人记录</RouterLink>
      <button v-else class="button" @click="load">重试</button>
    </div>
    <div v-if="paper && (statusMessage || statusError || retryError || progressError || exportError)" class="reader-status">
      <p v-if="statusError || retryError" role="alert">{{ statusError ? '状态更新失败：' + statusError : retryError }}</p>
      <p v-else-if="statusMessage" role="status">{{ statusMessage }}</p>
      <p v-if="progressError" role="alert">阅读进度同步失败：{{ progressError }}
        <button class="button" @click="retryProgress">重试</button>
      </p>
      <p v-if="exportError" role="alert">导出失败：{{ exportError }}</p>
      <button v-if="statusError" class="button" :disabled="checkingStatus || retrying" @click="refreshStatus">
        {{ checkingStatus ? '检查中…' : '重新检查状态' }}
      </button>
      <button v-else-if="retryAction" class="button" :disabled="retrying" @click="retryProcessing">
        {{ retryLabel }}
      </button>
    </div>
    <div v-if="paper" class="reader-grid" :class="{ 'outline-closed': !outlineOpen }">
      <aside class="outline surface" :class="{ 'mobile-visible': mobilePanel === 'outline' }" aria-label="论文目录">
        <div class="outline-heading">
          <h2>目录</h2>
          <button class="icon-button desktop-outline" aria-label="收起目录" @click="outlineOpen = false"><Fold /></button>
        </div>
        <p v-if="!outline.length" class="empty">PDF 没有内置目录。</p>
        <el-tree v-else :data="outline" :props="outlineProps" node-key="id" :current-node-key="currentSection" highlight-current default-expand-all :expand-on-click-node="false" @node-click="followOutline" />
      </aside>

      <ElSplitter class="reader-splitter" lazy>
        <ElSplitterPanel class="pdf-pane" min="40%">
          <PdfViewer
            ref="viewer" :paper-id="paperId" :zoom="zoom"
            @ready="openPdf" @page-change="currentPage = $event" @outline-change="outline = $event"
            @note-selection="noteFromSelection" @selection-explain="explainSelection"
            @annotation-selection="annotationFromSelection" @collect="collectSelection"
          />
        </ElSplitterPanel>
        <ElSplitterPanel class="tools-pane" size="34%" min="28%">
          <aside class="tools surface" :class="{ 'mobile-visible': mobilePanel === 'tools' }" aria-label="阅读辅助">
            <el-tabs v-model="tab" class="reader-tabs" stretch>
              <el-tab-pane name="assistant" lazy>
                <template #label>
                  <span class="tab-label"><MagicStick /> AI 助手</span>
                </template>
                <div class="assistant-pane">
                  <div :inert="assistantBusy">
                    <ConversationBar
                      ref="conversationBar" v-model="conversationId" :paper-id="paperId"
                      @available="conversationsReady = $event"
                    />
                  </div>
                  <p v-if="!aiReady" class="muted assistant-notice">解析和索引完成后可使用 AI 助手。</p>
                  <AssistantPanel
                    :paper-id="paperId" :conversation-id="conversationId" :ready="aiReady && conversationsReady"
                    :page-no="currentPage" :selection-request="explainRequest"
                    @created="conversationBar.addConversation($event)" @conversation="rememberConversation"
                    @busy="assistantBusy = $event" @note-saved="notesPanel?.refreshNotes()"
                    @citation="followCitation" @selection-consumed="explainRequest = null"
                  />
                </div>
              </el-tab-pane>
              <el-tab-pane name="notes" lazy>
                <template #label>
                  <span class="tab-label"><Notebook /> 笔记</span>
                </template>
                <div class="notebook">
                  <div class="categories" role="group" aria-label="笔记分类">
                    <button
                      v-for="item in categories" :key="item.id" type="button"
                      :aria-pressed="category === item.id" @click="openCategory(item.id)"
                    >
                      {{ item.label }}
                    </button>
                  </div>
                  <div class="record-body">
                    <NotesPanel
                      v-show="category === 'notes'" ref="notesPanel"
                      :paper-id="paperId" :current-page="paper.pageCount ? currentPage : 0"
                      :incoming-draft="noteDraft" @draft-consumed="noteDraft = null" @page="followCitation"
                    />
                    <AnnotationsPanel
                      v-if="visited.has('annotations')" v-show="category === 'annotations'"
                      :page-count="pageCount" :paper-id="paperId" :current-page="currentPage"
                      :incoming-selection="annotationSelection" @selection-consumed="annotationSelection = null"
                      @page="followCitation"
                    />
                    <TermsPanel
                      v-if="visited.has('terms')" v-show="category === 'terms'"
                      :paper-id="paperId" :incoming-selection="termSelection" @selection-consumed="termSelection = null"
                    />
                    <QuestionsPanel
                      v-if="visited.has('questions')" v-show="category === 'questions'"
                      :page-count="pageCount" :paper-id="paperId" :current-page="currentPage"
                      :incoming-selection="questionSelection" @selection-consumed="questionSelection = null"
                      @page="followCitation"
                    />
                  </div>
                </div>
              </el-tab-pane>
            </el-tabs>
          </aside>
        </ElSplitterPanel>
      </ElSplitter>
    </div>
  </div>
</template>

<style scoped>
.reader { height: 100dvh; min-height: 360px; display: flex; flex-direction: column; overflow: hidden; }
.reader-status { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 13px; padding: 7px 16px; background: #f8efe4; border-bottom: 1px solid var(--line); color: #62492f; font-size: 13px; }
.reader-status p { flex: 1 1 190px; margin: 0; overflow-wrap: anywhere; }
.reader-status .button { min-height: 29px; padding: 5px 9px; font-size: 12px; }
.reader-header { min-height: 72px; padding: 10px 17px 10px 45px; display: flex; align-items: center; gap: 10px; background: #f8f0e7; border-bottom: 1px solid #e8ddd0; }
.document-icon { display: block; flex: none; }
.document-title { min-width: 0; margin-right: auto; }
.document-title h1 { font: 700 clamp(17px, 2vw, 27px)/1.2 Georgia, var(--display); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-bottom: 3px; color: #422817; }
.document-title p { color: var(--muted); font-size: 13px; margin-bottom: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.page-count { padding: 8px 11px; border: 1px solid #e7d9c8; border-radius: 20px; background: #fdf8f1; min-width: 57px; text-align: center; white-space: nowrap; font: 600 14px Georgia, serif; }
.progress-status { min-height: 35px; padding: 5px 9px; border: 1px solid #e7d9c8; border-radius: 999px; background: #fdf8f1; color: #634b35; font-size: 13px; white-space: nowrap; transition: background-color 150ms ease, border-color 150ms ease; }
.progress-status:hover:not(:disabled) { background: #f3e9dc; border-color: #d9c5ac; }
.zoom-trigger { display: inline-flex; align-items: center; justify-content: space-between; gap: 9px; min-width: 93px; min-height: 35px; padding: 5px 11px; border: 1px solid #e7d9c8; border-radius: 999px; background: #fdf8f1; color: #634b35; font-size: 13px; white-space: nowrap; transition: background-color 150ms ease, border-color 150ms ease; }
.zoom-trigger:hover, .zoom-trigger[aria-expanded="true"] { background: #f3e9dc; border-color: #d9c5ac; }
.zoom-chevron { color: var(--accent); font-size: 11px; transition: transform 150ms ease; }
.zoom-trigger[aria-expanded="true"] .zoom-chevron { transform: rotate(180deg); }
.zoom-option { min-width: 108px; display: flex; justify-content: space-between; gap: 12px; }
.zoom-option.is-current { background: #f7efe5; color: #765435; font-weight: 600; }
.reader-grid { display: grid; grid-template-columns: clamp(170px, 17vw, 232px) minmax(0, 1fr); flex: 1; min-height: 0; gap: 9px; padding: 10px; position: relative; transition: grid-template-columns 200ms ease; }
.reader-grid.outline-closed { grid-template-columns: 0 minmax(0, 1fr); }
.outline { min-width: 0; min-height: 0; overflow: auto; background: #fbf5ed; padding: 12px; transition: opacity 180ms ease; }
.outline-closed .outline { opacity: 0; visibility: hidden; padding: 0; border: 0; }
.outline-heading { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid var(--line); padding-bottom: 6px; margin-bottom: 8px; }
.outline h2 { margin: 0 0 0 3px; font: 700 20px var(--display); }
.outline :deep(.el-tree) { background: transparent; --el-tree-node-hover-bg-color: #f1e4d4; --el-fill-color-light: #f1e4d4; font: 14px Georgia, serif; }
.outline :deep(.el-tree-node__content) { min-height: 33px; border-radius: 7px; }
.reader-splitter { min-width: 0; min-height: 0; --el-border-color-light: transparent; }
.reader-splitter :deep(.el-splitter-panel) { display: flex; align-items: stretch; min-width: 0; min-height: 0; overflow: hidden; }
.reader-splitter :deep(.pdf-pane) { padding-right: 5px; }
.reader-splitter :deep(.tools-pane) { padding-left: 5px; }
.reader-splitter :deep(.el-splitter-panel > *) { flex: 1; }
.reader-splitter :deep(.el-splitter-bar__dragger::before) { width: 1px; transition: background-color 120ms ease; }
.reader-splitter :deep(.el-splitter-bar__dragger:hover::before) { background-color: #a48566; }
.reader-splitter :deep(.el-splitter-bar__dragger-active::after) { background-color: var(--accent); opacity: .7; }
.tools { container-type: inline-size; min-width: 0; min-height: 0; overflow: hidden; background: #fffaf4; }
.reader-tabs { height: 100%; display: flex; flex-direction: column; }
.reader-tabs :deep(.el-tabs__header) { margin: 0; padding-inline: 12px; flex: none; }
.reader-tabs :deep(.el-tabs__content), .reader-tabs :deep(.el-tab-pane) { height: 100%; min-height: 0; }
.reader-tabs :deep(.el-tabs__item) { height: 52px; padding-inline: 8px; }
.reader-tabs :deep(.el-tabs__nav-wrap::after) { height: 1px; background: var(--line); }
.reader-tabs :deep(.el-tabs__item) { color: var(--muted); font-size: 15px; }
.reader-tabs :deep(.el-tabs__item.is-active), .reader-tabs :deep(.el-tabs__item:hover) { color: var(--accent); }
.notebook { display: flex; flex-direction: column; height: 100%; }
.categories {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  margin: 14px 14px 2px;
  padding: 3px;
  background: #f2eade;
  border-radius: 10px;
}
.categories button {
  border: 0;
  padding: 7px 2px;
  border-radius: 7px;
  font-size: 13px;
  color: #766658;
  background: transparent;
  transition: background-color 150ms ease, color 150ms ease;
}
.categories button:hover { background: #ffffff70; }
.categories button[aria-pressed="true"] {
  color: var(--accent);
  font-weight: 600;
  background: #fffefa;
  box-shadow: 0 1px 4px #6146261b;
}
.record-body { flex: 1; min-height: 0; }
.record-body :deep(.record-empty) {
  display: grid;
  justify-items: center;
  gap: 9px;
  padding: clamp(30px, 9vh, 92px) 10px 20px;
  color: var(--muted);
  text-align: center;
}
.record-body :deep(.record-empty svg) { color: var(--accent); width: 28px; height: 28px; margin-bottom: 5px; }
.record-body :deep(.record-empty strong) { font: 600 17px var(--display); color: var(--ink); }
.record-body :deep(.record-empty p) { margin: 0; max-width: 18em; font-size: 13px; line-height: 1.7; }
.record-body :deep(.field :is(input, textarea, select):focus) { outline: none; border-color: #b28c67; box-shadow: 0 0 0 3px #a47b591b; }
.record-body :deep(:is(.note, .term, .question)) { background: #fffefa; border-color: var(--line); }
.record-body :deep(.annotation) { background: #fffefa; }
@container (max-width: 300px) {
  .categories { margin-inline: 9px; }
  .categories button { font-size: 12px; }
}
.tab-label { display: flex; align-items: center; gap: 6px; font-weight: 600; }
.reader-tabs :deep(.button.primary) { min-height: 33px; padding: 6px 13px; border-radius: 999px; font-size: 13px; }
.reader-tabs :deep(.field input), .reader-tabs :deep(.field textarea) { font-weight: 400; font-size: 14px; }
.reader-tabs :deep(.button) { transition: background-color 150ms ease, border-color 150ms ease; }
.assistant-pane { display: flex; flex-direction: column; height: 100%; min-height: 0; }
.assistant-pane :deep(.assistant) { flex: 1 1 auto; min-height: 0; height: auto; }
.assistant-notice { margin: 8px 12px; font-size: 13px; }
.mobile-button { display: none; }
@media (max-width: 915px) {
  .reader-grid, .reader-grid.outline-closed { grid-template-columns: minmax(0, 1fr); }
  .reader-splitter { position: static; flex-direction: column; }
  .reader-splitter :deep(.el-splitter-bar) { display: none; }
  .reader-splitter :deep(.pdf-pane) { flex: 1; padding: 0; }
  .reader-splitter :deep(.tools-pane) { display: contents; }
  .reader-header { flex-wrap: wrap; }
  .document-title { flex: 1; }
  .outline { display: none; position: absolute; z-index: 2; top: 10px; bottom: 10px; left: 10px; width: min(360px, calc(100% - 22px)); box-shadow: 0 8px 28px #48301835; }
  .reader-splitter .tools { display: none; flex: none; height: min(76%, 540px); margin-top: 8px; }
  .outline.mobile-visible, .reader-splitter .tools.mobile-visible { display: block; }
  .reader-tabs :deep(.el-tabs__item) { height: 42px; }
  .categories { margin-top: 8px; }
  .record-body :deep(.record-empty) { padding-top: 26px; }
  .outline-closed .outline.mobile-visible { visibility: visible; opacity: 1; padding: 12px; border: 1px solid var(--line); }
  .desktop-outline { display: none; }
  .mobile-button { display: inline-flex; font-size: 12px; min-height: 32px; padding: 5px 8px; }
}
@media (max-width: 590px) {
  .reader-header { gap: 6px; padding: 7px 10px; }
  .reader-header > a { margin-left: 30px; }
  .reader-header .mobile-button { border-radius: 999px; padding-inline: 9px; }
  .document-icon { display: none; }
  .document-title { flex: 1 1 calc(100% - 210px); }
  .reader-header .mobile-button { order: -1; }
  .reader-header > a, .document-title { order: -2; }
  .page-count { margin-left: auto; }
  .reader-header > [aria-label="导出个人记录"] { margin-right: auto; }
  .document-title p { display: none; }
}
</style>
