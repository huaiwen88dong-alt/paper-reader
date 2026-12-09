<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { ArrowRight, MagicStick, Reading } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { request } from '../api/client'

const props = defineProps({ paperId: String, pageNo: Number, ready: Boolean, readOnly: Boolean, savedConversationId: String })
const emit = defineEmits(['citation', 'conversation', 'save-note'])

const markdown = new MarkdownIt({ html: false }).disable('image')
markdown.validateLink = (url) => /^https?:\/\//i.test(url)
markdown.renderer.rules.link_open = (tokens, index, options, _env, renderer) => {
  tokens[index].attrSet('target', '_blank')
  tokens[index].attrSet('rel', 'noopener noreferrer')
  return renderer.renderToken(tokens, index, options)
}
const conversationId = ref('')
const items = ref([])
const question = ref('')
const error = ref('')
const pending = ref(false)
const loading = ref(false)
const older = ref(false)
const messagesArea = ref(null)
const failedRequest = ref(null)
const pageSize = 100
let currentPage = 1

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
  try {
    if (props.readOnly) {
      conversationId.value = props.savedConversationId
    } else {
      const conversation = await request('post', '/papers/' + props.paperId + '/conversation')
      conversationId.value = conversation.id
      emit('conversation', conversation.id)
    }
    const path = '/conversations/' + conversationId.value + '/messages'
    let history = await request('get', path, { params: { page: 1, pageSize } })
    currentPage = Math.max(1, Math.ceil(history.total / pageSize))
    if (currentPage > 1) history = await request('get', path, { params: { page: currentPage, pageSize } })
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
    const result = await request('get', '/conversations/' + conversationId.value + '/messages', {
      params: { page: currentPage - 1, pageSize },
    })
    items.value = [...result.items, ...items.value]
    currentPage -= 1
    older.value = currentPage > 1
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

async function send(mode, retry = false) {
  if (pending.value || loading.value || !props.ready || !conversationId.value) return
  if (!retry && mode === 'ASK' && !question.value.trim()) return

  const data = retry ? failedRequest.value : { mode, clientRequestId: createRequestId() }
  if (!retry && mode === 'ASK') {
    data.question = question.value.trim()
    if (props.pageNo) data.pageNo = props.pageNo
  }
  if (!retry) question.value = ''
  pending.value = true
  error.value = ''
  failedRequest.value = null
  try {
    const result = await request('post', '/conversations/' + conversationId.value + '/messages', { data, timeout: 120000 })
    items.value.push(result.userMessage, result.assistantMessage)
  } catch (failure) {
    failedRequest.value = data
    error.value = failure.message
  } finally {
    pending.value = false
    scrollToEnd()
  }
}

onMounted(loadHistory)
</script>

<template>
  <div class="assistant">
    <div ref="messagesArea" class="messages">
      <button v-if="older" class="button" :disabled="loading" @click="loadOlder">加载更早的消息</button>
      <div v-if="loading && !items.length" class="empty">正在加载对话…</div>
      <p v-else-if="readOnly && !error && !items.length" class="empty">{{ savedConversationId ? '这篇论文还没有问答记录。' : '此浏览器没有记录这篇论文的会话。' }}</p>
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
          <button v-if="!readOnly" type="button" class="button answer-note" @click="$emit('save-note', message)">保存为笔记</button>
        </template>
      </article>
      <p v-if="pending" class="muted waiting" role="status">正在生成回答…</p>
      <div v-if="error" class="error" role="alert">
        <p>{{ failedRequest?.question ? failedRequest.question + '：' : '' }}{{ error }}</p>
        <button v-if="failedRequest" class="button" :disabled="!ready" @click="send(failedRequest.mode, true)">重试这条提问</button>
        <button v-else-if="older" class="button" :disabled="loading" @click="loadOlder">重新加载较早消息</button>
        <button v-else class="button" :disabled="loading" @click="loadHistory">重新加载对话</button>
      </div>
    </div>
    <form v-if="!readOnly" class="question-form" @submit.prevent="send('ASK')">
      <textarea v-model="question" class="input" aria-label="输入论文问题" placeholder="围绕这篇论文提问…" maxlength="4000" :disabled="!ready || pending" />
      <div class="button-row">
        <button class="button" type="button" :disabled="!ready || pending || loading || !conversationId" @click="send('OVERVIEW')">生成概览</button>
        <button class="button primary" type="submit" :disabled="!ready || pending || loading || !conversationId || !question.trim()">发送</button>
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
.answer-note { min-height: 27px; margin-top: 9px; padding: 4px 8px; font-size: 12px; }
.citation small { font: italic 14px/1.4 Georgia, serif; }
.evidence, .waiting { font-size: 13px; }
.question-form { border-top: 1px solid var(--line); padding: 12px; }
.question-form textarea { min-height: 68px; max-height: 40vh; font-size: 14px; }
.question-form .button-row { justify-content: space-between; padding-top: 7px; gap: 7px; }
.question-form .button-row .button { border-radius: 999px; padding-inline: 16px; }
.error p { margin-bottom: 7px; }
</style>
