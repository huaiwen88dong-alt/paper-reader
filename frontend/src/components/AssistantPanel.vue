<script setup>
import { p1Enabled } from '../features'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ArrowRight, ArrowDown, Close, Reading, Top } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { ElMessage } from 'element-plus'
import { createRequestId } from '../api/requestId'
import { ask, listMessages } from '../api/ai'
import { createConversation } from '../api/conversations'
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
const emit = defineEmits(['citation', 'created', 'conversation', 'selection-consumed', 'note-saved', 'busy'])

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
const questionInput = ref(null)
const quote = ref(null)
const prompts = [
  { mode: 'OVERVIEW', label: '生成论文概览' },
  { mode: 'PREREQUISITES', label: '梳理前置知识' },
  { mode: 'METHOD', label: '讲解核心方法' },
  { mode: 'INNOVATION', label: '总结创新点' },
]
const starters = p1Enabled ? prompts : prompts.slice(0, 1)
const error = ref('')
const pending = ref(false)
const waitingText = ref('')
const loading = ref(false)
const older = ref(false)
const messagesArea = ref(null)
const failedRequest = ref(null)
const inputMode = ref('ASK')
const selectedPage = ref(null)
const selectionText = ref('')
const expanded = ref(false)
const editingText = computed(() => inputMode.value !== 'ASK')
const showComposerOnly = computed(() => editingText.value && !items.value.length && !pending.value && !error.value)
const savingNote = ref(null)
const savingCard = ref(null)
const pageSize = 100
let currentPage = 1

const canAsk = computed(() =>
  props.ready && !pending.value && !loading.value && !failedRequest.value)
const failedPrompt = computed(() => {
  const prompt = failedRequest.value?.question || failedRequest.value?.selectedText || ''
  if (prompt.length > 80) return prompt.slice(0, 80) + '…'
  return prompt
})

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
    if (items.value.length) scrollToEnd()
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

function send(mode) {
  if (!canAsk.value) return
  const data = { mode, clientRequestId: createRequestId() }
  if (mode === 'ASK') {
    data.question = question.value.trim()
    if (!data.question) return
    if (quote.value) {
      data.pageNo = quote.value.pageNo
      data.selectedText = quote.value.excerpt
      quote.value = null
    } else if (props.pageNo) {
      data.pageNo = props.pageNo
    }
    question.value = ''
  } else if (mode === 'EXPLAIN' || mode === 'TRANSLATE') {
    data.selectedText = selectionText.value.trim()
    if (!data.selectedText || data.selectedText.length > 8000) return
    // 只有未经编辑的 PDF 选区才附带页码，手工粘贴的文本可能来自其他页。
    if (selectedPage.value) data.pageNo = selectedPage.value
    selectedPage.value = null
    selectionText.value = ''
    inputMode.value = 'ASK'
    expanded.value = false
  }
  submit(data)
}

async function submit(data) {
  if (!data || pending.value || !props.ready) return
  waitingText.value = '正在生成回答…'
  if (data.mode === 'TRANSLATE') waitingText.value = '正在翻译选中的原文…'
  if (data.mode === 'EXPLAIN') waitingText.value = '正在解释选中的原文…'
  pending.value = true
  scrollToEnd()
  failedRequest.value = null
  error.value = ''
  try {
    if (!activeId.value) {
      const conversation = await createConversation(props.paperId, {})
      activeId.value = conversation.id
      emit('created', conversation)
      emit('conversation', activeId.value)
    }
    const result = await ask(activeId.value, data)
    if (data.selectedText && data.mode !== 'ASK') {
      result.userMessage = { ...result.userMessage, content: data.selectedText }
    }
    mergeMessages(result)
  } catch (failure) {
    failedRequest.value = data
    error.value = failure.message
  } finally {
    pending.value = false
    await nextTick()
    const area = messagesArea.value
    if (area) {
      // 长回答从开头读，短回答仍显示在对话底部。
      const answer = area.querySelector('.message-assistant:last-of-type')
      area.scrollTop = area.scrollHeight
      if (!error.value && answer && answer.clientHeight > area.clientHeight - 24) {
        area.scrollTop += answer.getBoundingClientRect().top - area.getBoundingClientRect().top - 12
      }
    }
  }
}

function editRequest() {
  const data = failedRequest.value
  if (data.mode === 'ASK') {
    inputMode.value = 'ASK'
    question.value = data.question
    if (data.selectedText) quote.value = { pageNo: data.pageNo, excerpt: data.selectedText }
  } else if (data.selectedText) {
    inputMode.value = data.mode
    selectionText.value = data.selectedText
    selectedPage.value = data.pageNo
  }
  error.value = ''
  failedRequest.value = null
}

function readingCard(message) {
  const lines = ['## 核心内容', message.content]
  if (message.citations.length) {
    lines.push('## 原文依据')
    for (const citation of message.citations) {
      lines.push('> 第 ' + citation.pageNo + ' 页 · ' + citation.excerpt)
    }
  }
  lines.push('## 我的思考', '## 待复习的问题')
  return lines.join('\n\n')
}

async function saveAnswer(message, type) {
  if (savingNote.value || savingCard.value) return
  const card = type === 'READING_CARD'
  const title = card ? '阅读卡片' : '来自 AI 的回答'
  const content = card ? readingCard(message) : message.content
  if (content.length > 10000) {
    ElMessage.warning('内容超过笔记的 10000 字限制，请摘选重点后新建笔记。')
    return
  }
  if (card) savingCard.value = message.id
  else savingNote.value = message.id
  try {
    await saveNote({ paperId: props.paperId, type, sourceMessageId: message.id }, { title, content })
    emit('note-saved')
    ElMessage.success(card ? '已保存为阅读卡片' : '已保存到笔记')
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    savingNote.value = null
    savingCard.value = null
  }
}

watch([() => props.selectionRequest, () => props.ready, loading], ([request]) => {
  if (!request || props.readOnly) return
  if (request.excerpt.length > 8000) {
    ElMessage.warning('选区超过 8000 字，请缩短后再试。')
    emit('selection-consumed')
    return
  }
  if (loading.value || !props.ready) return
  if (pending.value || failedRequest.value || error.value) {
    ElMessage.info(pending.value ? '上一条回答还在生成，请稍后再试。' : '请先处理上一条请求。')
    emit('selection-consumed')
    return
  }
  expanded.value = false
  inputMode.value = 'ASK'
  if (request.mode === 'ASK') {
    quote.value = request
    nextTick(() => questionInput.value?.focus({ preventScroll: true }))
  } else {
    submit({
      mode: request.mode,
      selectedText: request.excerpt,
      pageNo: request.pageNo,
      clientRequestId: createRequestId(),
    })
  }
  emit('selection-consumed')
}, { flush: 'post' })

watch(() => props.conversationId, (id) => {
  if (id === activeId.value) return
  items.value = []
  older.value = false
  loadHistory()
})

watch([loading, pending], () => emit('busy', loading.value || pending.value))
onMounted(loadHistory)
</script>

<template>
  <div class="assistant">
    <div v-show="!showComposerOnly && !(expanded && editingText)" ref="messagesArea" class="messages">
      <button v-if="older" class="button" :disabled="loading || pending || Boolean(failedRequest)" @click="loadOlder">加载更早的消息</button>
      <div v-if="loading && !items.length" class="empty">正在加载对话…</div>
      <p v-else-if="readOnly && !error && !items.length" class="empty">这篇论文还没有问答记录。</p>
      <div v-else-if="!error && !pending && !items.length" class="start">
        <img src="/brand/paperlark-symbol.svg" width="44" height="44" alt="" />
        <h3>从哪里开始读？</h3>
        <p>选择一个方向，或在 PDF 中划词提问。</p>
        <div class="starters">
          <button v-for="item in starters" :key="item.mode" type="button" :disabled="!canAsk" @click="send(item.mode)">
            {{ item.label }}
            <ArrowRight />
          </button>
        </div>
      </div>
      <article v-for="message in items" :key="message.id" class="message" :class="'message-' + message.role.toLowerCase()">
        <div v-if="message.role === 'USER' && message.mode === 'TRANSLATE'" class="mode-label">翻译</div>
        <div v-if="message.role === 'USER' && message.mode === 'EXPLAIN'" class="mode-label">解释</div>
        <details v-if="message.role === 'USER' && message.content.length > 320" class="source-preview">
          <summary>{{ message.content.slice(0, 80) }}…</summary>
          <div>{{ message.content }}</div>
        </details>
        <div v-else-if="message.role === 'USER'">{{ message.content }}</div>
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
            <button class="button" type="button" :disabled="Boolean(savingNote || savingCard) || pending" @click="saveAnswer(message, 'INSIGHT')">
              {{ savingNote === message.id ? '保存中…' : '存为笔记' }}
            </button>
            <button v-if="p1Enabled" class="button" type="button" :disabled="Boolean(savingNote || savingCard) || pending" @click="saveAnswer(message, 'READING_CARD')">
              {{ savingCard === message.id ? '保存中…' : '存为阅读卡片' }}
            </button>
          </div>
        </template>
      </article>
      <p v-if="pending" class="muted waiting" role="status">{{ waitingText }}</p>
      <div v-if="error" class="error" role="alert">
        <p>{{ failedPrompt ? failedPrompt + '：' : '' }}{{ error }}</p>
        <button v-if="failedRequest" class="button" :disabled="!ready" @click="submit(failedRequest)">重试这条提问</button>
        <button v-if="failedRequest" class="button" @click="editRequest">{{ failedPrompt ? '返回编辑' : '取消重试' }}</button>
        <button v-else-if="older" class="button" :disabled="loading" @click="loadOlder">重新加载较早消息</button>
        <button v-else class="button" :disabled="loading" @click="loadHistory">重新加载对话</button>
      </div>
    </div>
    <form
      v-if="!readOnly" class="question-form"
      :class="{ 'text-mode': editingText, 'full-editor': showComposerOnly || (expanded && editingText) }"
      @submit.prevent="send(inputMode)"
    >
      <div v-if="p1Enabled" class="explain-toggle" role="group" aria-label="助手模式">
        <button type="button" :aria-pressed="inputMode === 'ASK'" @click="inputMode = 'ASK'">论文问答</button>
        <button type="button" :aria-pressed="inputMode === 'EXPLAIN'" @click="inputMode = 'EXPLAIN'">解释</button>
        <button type="button" :aria-pressed="inputMode === 'TRANSLATE'" @click="inputMode = 'TRANSLATE'">翻译</button>
      </div>
      <template v-if="inputMode === 'ASK'">
        <div class="composer">
          <div v-if="quote" class="question-quote">
            <button type="button" class="quoted-text" title="定位到原文" @click="emit('citation', quote)">
              第 {{ quote.pageNo }} 页 · {{ quote.excerpt }}
            </button>
            <button class="icon-button" type="button" aria-label="移除选区" @click="quote = null"><Close /></button>
          </div>
          <textarea
            ref="questionInput" v-model="question" aria-label="输入论文问题" maxlength="4000" rows="2"
            :placeholder="quote ? '针对这段原文提问…' : '围绕这篇论文提问…'"
            :disabled="!ready || pending || Boolean(failedRequest)" @keydown.ctrl.enter.prevent="send('ASK')"
          />
          <div class="composer-actions">
            <el-dropdown v-if="items.length" trigger="click" placement="top-start" @command="send">
              <button type="button" class="quick-ask" :disabled="!canAsk">快捷提问 <ArrowDown /></button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="item in starters" :key="item.mode" :command="item.mode">{{ item.label }}</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <button type="submit" class="send" aria-label="发送" title="发送 (Ctrl + Enter)" :disabled="!canAsk || !question.trim()">
              <Top />
            </button>
          </div>
        </div>
      </template>
      <template v-else>
        <div class="source-heading">
          <button v-if="selectedPage" type="button" title="定位到原文" @click="emit('citation', { pageNo: selectedPage, excerpt: selectionText })">
            选自第 {{ selectedPage }} 页
          </button>
          <span v-else>原文</span>
          <button v-if="items.length && !pending && !error" type="button" :aria-expanded="expanded" @click="expanded = !expanded">
            {{ expanded ? '收起原文' : '展开原文' }}
          </button>
          <span>{{ selectionText.length }} / 8000</span>
        </div>
        <textarea
          v-model="selectionText" class="input source-text"
          maxlength="8000" aria-label="待处理原文" placeholder="选取 PDF 中的文字，或在这里粘贴原文…"
          :disabled="!ready || pending || Boolean(failedRequest)"
          @input="selectedPage = null"
        />
        <p v-if="selectionText.length > 8000" class="error">选区超过 8000 字，请缩短后提交。</p>
        <div class="source-actions">
          <button class="button primary" type="submit" :disabled="!canAsk || !selectionText.trim() || selectionText.length > 8000">
            {{ inputMode === 'EXPLAIN' ? '解释原文' : '翻译原文' }}
          </button>
        </div>
      </template>
    </form>
  </div>
</template>

<style scoped>
.assistant { display: flex; flex-direction: column; height: 100%; min-height: 0; }
.messages { overflow: auto; min-height: 0; flex: 1; padding: 16px; }
.start { padding: clamp(10px, 4vh, 52px) 0 8px; text-align: center; }
.start h3 { margin: 12px 0 7px; font: 700 21px var(--display); }
.start p { margin: 0; font-size: 13px; line-height: 1.7; color: var(--muted); }
.starters { display: grid; gap: 8px; max-width: 330px; margin: 24px auto 0; }
.starters button {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--paper);
  color: var(--ink);
  font-size: 14px;
  transition: background-color 150ms ease, border-color 150ms ease;
}
.starters svg { color: var(--accent); transition: transform 150ms ease; }
.starters button:hover:not(:disabled) { border-color: #decaaf; background: #f9f0e5; }
.starters button:hover:not(:disabled) svg { transform: translateX(2px); }
.message { margin: 0 0 13px; padding: 11px 13px; border-radius: 11px; font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; }
.message-user { background: #f2e5d6; margin-left: 16px; white-space: pre-wrap; }
.mode-label { color: var(--accent); font-size: 12px; font-weight: 600; margin-bottom: 4px; }
.source-preview summary { color: var(--accent); cursor: pointer; font-size: 13px; }
.source-preview[open] summary { margin-bottom: 8px; }
.answer :deep(table) { display: block; overflow-x: auto; }
.message-assistant { border: 1px solid #eee4d7; background: #fffaf3; }
.answer :deep(p) { margin-bottom: 8px; }
.answer :deep(h3) { margin: 8px 0 3px; font-size: 15px; }
.answer :deep(a) { color: var(--accent); text-decoration: underline; }
.answer :deep(pre) { overflow: auto; }
.citation { width: 100%; display: grid; gap: 7px; text-align: left; border: 1px solid #e9d8c4; background: #faf1e5; color: #583e29; border-radius: 9px; padding: 8px 10px; margin-top: 8px; }
.citation:not(.saved-citation):hover { background: #f2e4d3; }
.citation span { display: flex; align-items: center; gap: 5px; font-size: 13px; font-weight: 700; }
.citation-arrow { margin-left: auto; }
.message-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.message-actions .button { font-size: 12px; min-height: 30px; padding: 4px 10px; }
.citation small { font: italic 14px/1.4 Georgia, serif; }
.evidence, .waiting { font-size: 13px; }
.question-form > .explain-toggle { margin-bottom: 9px; }
.question-form { max-height: 60%; overflow: auto; flex: none; padding: 12px; }
.composer { background: white; border: 1px solid #ded4c8; padding: 10px 10px 8px; border-radius: 13px; transition: border-color 150ms ease, box-shadow 150ms ease; }
.composer:focus-within { border-color: #b28c67; box-shadow: 0 0 0 3px #a47b591b; }
.composer textarea { width: 100%; display: block; padding: 0; resize: none; min-height: 42px; field-sizing: content; max-height: 14vh; border: 0; outline: none; font-size: 14px; line-height: 1.55; }
.composer-actions, .question-quote { display: flex; align-items: center; gap: 6px; }
.question-quote { padding: 6px 8px; background: #f9f4eb; border-left: 2px solid #c6a987; margin-bottom: 9px; }
.quoted-text { flex: 1; text-align: left; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; line-height: 1.5; overflow-wrap: anywhere; }
.quoted-text, .quick-ask { color: var(--accent); font-size: 12px; border: 0; background: transparent; padding: 0; }
.quick-ask { display: inline-flex; align-items: center; gap: 5px; }
.send { display: grid; place-items: center; margin-left: auto; width: 31px; height: 31px; padding: 0; border: 0; border-radius: 50%; background: var(--accent); color: white; font-size: 17px; transition: background-color 150ms ease; }
.send:hover:not(:disabled) { background: #654428; }
.explain-toggle { display: inline-flex; border: 1px solid var(--line); border-radius: 999px; overflow: hidden; }
.explain-toggle button { min-height: 30px; padding: 4px 12px; border: 0; background: #fff; color: var(--muted); font-size: 12px; }
.explain-toggle button[aria-pressed='true'] { background: #f3e6d7; color: #6f4e30; font-weight: 700; }
.error p { margin-bottom: 7px; }
@media (max-width: 915px) {
  .question-form { max-height: 73%; padding: 8px; }
  .composer textarea { min-height: 32px; }
  .starters { grid-template-columns: 1fr 1fr; margin-top: 12px; gap: 6px; }
  .starters button { font-size: 12px; padding: 8px; justify-content: center; }
  .starters svg, .start img { display: none; }
  .start { padding-top: 8px; }
}
.question-form.text-mode {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  min-height: 0;
  gap: 10px;
  height: 56%;
  max-height: none;
}
.question-form.full-editor { height: 100%; border-top: 0; }
.text-mode .explain-toggle { align-self: flex-start; flex: none; margin: 0; }
.source-heading button { background: transparent; border: 0; color: var(--accent); padding: 0; }
.source-heading button:hover { text-decoration: underline; }
.source-heading { display: flex; justify-content: space-between; color: var(--muted); font-size: 12px; }
.question-form .source-text {
  flex: 1;
  min-height: 65px;
  max-height: none;
  resize: none;
  padding: 11px 13px;
  font: 15px/1.65 Georgia, var(--display);
  scrollbar-width: thin;
  scrollbar-color: #d8c6b2 transparent;
}
.source-text:focus { outline: none; border-color: #b28c67; box-shadow: 0 0 0 3px #a47b591b; }
.source-actions { display: flex; justify-content: flex-end; }
.text-mode .error { margin: 0; font-size: 12px; }
@media (max-width: 915px) {
  .question-form.text-mode { height: 72%; gap: 5px; }
  .question-form.full-editor { height: 100%; }
}
</style>
