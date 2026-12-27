<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ArrowRight, MagicStick, Reading } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { ElMessage } from 'element-plus'
import { ask, listMessages } from '../api/ai'
import { saveNote } from '../api/notes'

const props = defineProps({
  paperId: String,
  pageNo: Number,
  ready: Boolean,
  readOnly: Boolean,
  savedConversationId: String,
  conversationId: String,
  selectionRequest: Object,
})
const emit = defineEmits(['citation', 'conversation', 'selection-consumed'])

const markdown = new MarkdownIt({ html: false }).disable('image')
markdown.validateLink = (url) => /^https?:\/\//i.test(url)
markdown.renderer.rules.link_open = (tokens, index, options, _env, renderer) => {
  tokens[index].attrSet('target', '_blank')
  tokens[index].attrSet('rel', 'noopener noreferrer')
  return renderer.renderToken(tokens, index, options)
}
const activeId = ref('')
const items = ref([])
const question = ref('')
const error = ref('')
const pending = ref(false)
const loading = ref(false)
const older = ref(false)
const messagesArea = ref(null)
const failedRequest = ref(null)
const consent = ref(false)
const explainMode = ref('EXPLAIN')
const selectionText = ref('')
const savingNote = ref(null)
const savingCard = ref(null)
const pageSize = 100
let currentPage = 1

const canAsk = computed(() =>
  props.ready && consent.value && !pending.value && !loading.value && Boolean(activeId.value) && !failedRequest.value)
const failedPrompt = computed(() => (failedRequest.value?.question || failedRequest.value?.selectedText || '').trim())

function createRequestId() {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()

  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80

  let id = ''
  for (let index = 0; index < bytes.length; index += 1) {
    if (index === 4 || index === 6 || index === 8 || index === 10) id += '-'
    id += bytes[index].toString(16).padStart(2, '0')
  }
  return id
}

async function scrollToEnd() {
  await nextTick()
  if (messagesArea.value) messagesArea.value.scrollTop = messagesArea.value.scrollHeight
}

async function loadHistory() {
  if (props.readOnly && !props.savedConversationId) return
  loading.value = true
  error.value = ''
  failedRequest.value = null
  try {
    if (props.readOnly) {
      activeId.value = props.savedConversationId
    } else {
      activeId.value = props.conversationId
      if (activeId.value) emit('conversation', activeId.value)
    }
    if (!activeId.value) {
      items.value = []
      older.value = false
      currentPage = 1
      return
    }
    let history = await listMessages(activeId.value, { page: 1, pageSize })
    currentPage = Math.max(1, Math.ceil(history.total / pageSize))
    if (currentPage > 1) history = await listMessages(activeId.value, { page: currentPage, pageSize })
    items.value = history.items
    older.value = currentPage > 1
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
    scrollToEnd()
  }
}

async function loadOlder() {
  loading.value = true
  error.value = ''
  try {
    const result = await listMessages(activeId.value, { page: currentPage - 1, pageSize })
    items.value = [...result.items, ...items.value]
    currentPage -= 1
    older.value = currentPage > 1
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

function mergeMessages(result) {
  const messages = new Map(items.value.map((item) => [item.id, item]))
  for (const item of [result.userMessage, result.assistantMessage]) messages.set(item.id, item)
  items.value = [...messages.values()]
}

async function send(mode, payload = {}) {
  if (pending.value || loading.value || !props.ready || !consent.value || !activeId.value) return
  if (failedRequest.value) return

  const data = { mode, clientRequestId: createRequestId() }
  if (mode === 'ASK') {
    const text = (payload.question ?? question.value).trim()
    if (!text) return
    data.question = text
    if (payload.pageNo ?? props.pageNo) data.pageNo = payload.pageNo ?? props.pageNo
  } else if (mode === 'EXPLAIN' || mode === 'TRANSLATE') {
    const selectedText = (payload.selectedText ?? selectionText.value).trim()
    const questionText = (payload.question ?? '').trim()
    if (!selectedText && !questionText) return
    if (selectedText) data.selectedText = selectedText
    if (questionText) data.question = questionText
    if (payload.pageNo ?? props.pageNo) data.pageNo = payload.pageNo ?? props.pageNo
  } else {
    // OVERVIEW / PREREQUISITES / METHOD / INNOVATION：question 可省略
    if (payload.selectedText) data.selectedText = payload.selectedText
    if (payload.question) data.question = payload.question
    if (payload.pageNo ?? props.pageNo) data.pageNo = payload.pageNo ?? props.pageNo
  }

  question.value = ''
  selectionText.value = ''
  pending.value = true
  error.value = ''
  failedRequest.value = null
  try {
    const result = await ask(activeId.value, data)
    mergeMessages(result)
  } catch (failure) {
    failedRequest.value = data
    error.value = failure.message
  } finally {
    pending.value = false
    scrollToEnd()
  }
}

async function retry() {
  if (pending.value || loading.value || !props.ready || !consent.value || !activeId.value) return
  const data = failedRequest.value
  if (!data) return
  failedRequest.value = null
  pending.value = true
  error.value = ''
  try {
    const result = await ask(activeId.value, data)
    mergeMessages(result)
  } catch (failure) {
    failedRequest.value = data
    error.value = failure.message
  } finally {
    pending.value = false
    scrollToEnd()
  }
}

function submitExplain() {
  const text = selectionText.value.trim()
  if (!text) return
  send(explainMode.value, { selectedText: text, pageNo: props.pageNo })
}

async function saveToNote(message) {
  if (savingNote.value || message.role !== 'ASSISTANT') return
  savingNote.value = message.id
  try {
    await saveNote(
      { paperId: props.paperId, type: 'INSIGHT', sourceMessageId: message.id },
      { title: '来自 AI 的回答', content: message.content },
    )
    ElMessage.success('已保存到笔记')
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    savingNote.value = null
  }
}

async function saveToReadingCard(message) {
  if (savingCard.value || message.role !== 'ASSISTANT') return
  savingCard.value = message.id
  try {
    await saveNote(
      { paperId: props.paperId, type: 'READING_CARD', sourceMessageId: message.id },
      { title: '阅读卡片', content: message.content },
    )
    ElMessage.success('已保存为阅读卡片')
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    savingCard.value = null
  }
}

watch(() => props.selectionRequest, (request) => {
  if (!request || props.readOnly) return
  const mode = request.mode === 'TRANSLATE' ? 'TRANSLATE' : 'EXPLAIN'
  explainMode.value = mode
  selectionText.value = request.excerpt || ''
  emit('selection-consumed')
  if (selectionText.value.trim()) send(mode, { selectedText: selectionText.value.trim(), pageNo: request.pageNo })
}, { immediate: true })

watch(() => props.conversationId, () => {
  if (!props.readOnly) loadHistory()
})

onMounted(loadHistory)
</script>

<template>
  <div class="assistant">
    <div ref="messagesArea" class="messages">
      <button v-if="older" class="button" :disabled="loading" @click="loadOlder">加载更早的消息</button>
      <div v-if="loading && !items.length" class="empty">正在加载对话…</div>
      <p v-else-if="readOnly && !error && !items.length" class="empty">这篇论文还没有问答记录。</p>
      <div v-else-if="!error && !items.length" class="empty start">
        <span class="assistant-mark"><MagicStick /></span>
        <h3>问问这篇论文</h3>
        <p>查看论文概览，或提问并通过引用回到 PDF 原文。</p>
      </div>
      <article v-for="message in items" :key="message.id" class="message" :class="'message-' + message.role.toLowerCase()">
        <div v-if="message.role === 'USER'">{{ message.content }}</div>
        <template v-else>
          <div class="answer" v-html="markdown.render(message.content)"></div>
          <p v-if="message.evidenceStatus === 'INSUFFICIENT'" class="muted evidence">论文证据不足</p>
          <p v-else-if="message.evidenceStatus === 'PARTIAL'" class="muted evidence">仅部分内容有论文证据支持</p>
          <template v-for="item in message.citations" :key="item.id">
            <div v-if="readOnly" class="citation saved-citation">
              <span><Reading /> 引用 {{ item.citationNo }} · 第 {{ item.pageNo }} 页</span>
              <small>{{ item.excerpt }}</small>
            </div>
            <button v-else type="button" class="citation" @click="emit('citation', item)">
              <span>
                <Reading /> 引用 {{ item.citationNo }} · 第 {{ item.pageNo }} 页
                <ArrowRight class="citation-arrow" />
              </span>
              <small>{{ item.excerpt }}</small>
            </button>
          </template>
          <div v-if="!readOnly" class="message-actions">
            <button class="button" type="button" :disabled="savingNote === message.id || pending" @click="saveToNote(message)">
              {{ savingNote === message.id ? '保存中…' : '存为笔记' }}
            </button>
            <button class="button" type="button" :disabled="savingCard === message.id || pending" @click="saveToReadingCard(message)">
              {{ savingCard === message.id ? '保存中…' : '存为阅读卡片' }}
            </button>
          </div>
        </template>
      </article>
      <p v-if="pending" class="muted waiting" role="status">正在生成回答…</p>
      <div v-if="error" class="error" role="alert">
        <p>{{ failedPrompt ? failedPrompt + '：' : '' }}{{ error }}</p>
        <button v-if="failedRequest" class="button" :disabled="!ready" @click="retry">重试这条提问</button>
        <button v-else-if="older" class="button" :disabled="loading" @click="loadOlder">重新加载较早消息</button>
        <button v-else class="button" :disabled="loading" @click="loadHistory">重新加载对话</button>
      </div>
    </div>
    <form v-if="!readOnly" class="question-form" @submit.prevent="send('ASK')">
      <label class="consent"><input v-model="consent" type="checkbox" :disabled="pending" />我有权处理本文，并同意将检索片段和本次对话发送至配置的 AI 服务。</label>
      <textarea v-model="question" class="input" aria-label="输入论文问题" placeholder="围绕这篇论文提问…" maxlength="4000" :disabled="!ready || pending || Boolean(failedRequest)" />
      <div class="button-row template-row">
        <button class="button" type="button" :disabled="!canAsk" @click="send('OVERVIEW')">生成概览</button>
        <button class="button" type="button" :disabled="!canAsk" @click="send('PREREQUISITES')">前置知识</button>
        <button class="button" type="button" :disabled="!canAsk" @click="send('METHOD')">核心方法</button>
        <button class="button" type="button" :disabled="!canAsk" @click="send('INNOVATION')">创新点</button>
        <button class="button primary" type="submit" :disabled="!canAsk || !question.trim()">发送</button>
      </div>
      <div class="explain-form">
        <div class="explain-head">
          <div class="explain-toggle" role="group" aria-label="解释或翻译">
            <button type="button" :aria-pressed="explainMode === 'EXPLAIN'" @click="explainMode = 'EXPLAIN'">解释</button>
            <button type="button" :aria-pressed="explainMode === 'TRANSLATE'" @click="explainMode = 'TRANSLATE'">翻译</button>
          </div>
          <button class="button" type="button" :disabled="!canAsk || !selectionText.trim()" @click="submitExplain">
            {{ explainMode === 'EXPLAIN' ? '解释文本' : '翻译文本' }}
          </button>
        </div>
        <textarea
          v-model="selectionText" class="input" maxlength="4000"
          :aria-label="explainMode === 'EXPLAIN' ? '粘贴要解释的文本' : '粘贴要翻译的文本'"
          :placeholder="explainMode === 'EXPLAIN' ? '粘贴或从 PDF 选中要通俗解释的文本…' : '粘贴或从 PDF 选中要翻译的文本…'"
          :disabled="!ready || pending || Boolean(failedRequest)"
        />
      </div>
    </form>
  </div>
</template>

<style scoped>
.assistant { display: flex; flex-direction: column; height: 100%; min-height: 0; }
.messages { overflow: auto; min-height: 0; flex: 1; padding: 16px; }
.start { padding-top: 32px; }
.start h3 { margin: 12px 0 7px; color: var(--ink); font: 700 20px var(--display); }
.start p { max-width: 25ch; margin: auto; font-size: 13px; }
.assistant-mark { display: inline-grid; place-items: center; width: 38px; height: 38px; color: var(--accent); background: #f3e6d7; border-radius: 50%; font-size: 20px; }
.message { margin: 0 0 13px; padding: 11px 13px; border-radius: 11px; font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; }
.message-user { background: #f2e5d6; margin-left: 16px; white-space: pre-wrap; }
.message-assistant { border: 1px solid #eee4d7; background: #fffaf3; }
.answer :deep(p) { margin-bottom: 8px; }
.answer :deep(h3) { margin: 8px 0 3px; font-size: 15px; }
.answer :deep(a) { color: var(--accent); text-decoration: underline; }
.answer :deep(pre) { overflow: auto; }
.citation { width: 100%; display: grid; gap: 7px; text-align: left; border: 1px solid #e9d8c4; background: #faf1e5; color: #583e29; border-radius: 9px; padding: 8px 10px; margin-top: 8px; }
.citation:not(.saved-citation):hover { background: #f2e4d3; }
.citation span { display: flex; align-items: center; gap: 5px; font-size: 13px; font-weight: 700; }
.citation-arrow { margin-left: auto; }
.message-actions { display: flex; justify-content: flex-end; margin-top: 8px; }
.message-actions .button { font-size: 12px; min-height: 30px; padding: 4px 10px; }
.consent { display: block; margin-bottom: 8px; font-size: 12px; line-height: 1.5; color: var(--muted); }
.citation small { font: italic 14px/1.4 Georgia, serif; }
.evidence, .waiting { font-size: 13px; }
.question-form { border-top: 1px solid var(--line); padding: 12px; }
.question-form textarea { min-height: 68px; max-height: 40vh; font-size: 14px; }
.template-row { justify-content: flex-start; flex-wrap: wrap; padding-top: 7px; gap: 7px; }
.template-row .button { border-radius: 999px; padding-inline: 13px; font-size: 13px; }
.explain-form { margin-top: 11px; padding-top: 11px; border-top: 1px dashed var(--line); }
.explain-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 7px; }
.explain-toggle { display: inline-flex; border: 1px solid var(--line); border-radius: 999px; overflow: hidden; }
.explain-toggle button { min-height: 30px; padding: 4px 12px; border: 0; background: #fff; color: var(--muted); font-size: 12px; }
.explain-toggle button[aria-pressed='true'] { background: #f3e6d7; color: #6f4e30; font-weight: 700; }
.explain-form .button { font-size: 12px; min-height: 30px; padding: 4px 12px; border-radius: 999px; }
.explain-form textarea { min-height: 52px; max-height: 26vh; font-size: 13px; }
.error p { margin-bottom: 7px; }
</style>
