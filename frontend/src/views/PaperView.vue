<script setup>
import { p1Enabled } from '../features'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Download, Reading, Star, StarFilled } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { session } from '../api/client'
import { deletePaper, paperFile, retryStage, savePdf } from '../api/papers'
import { getPreference, savePreference } from '../api/preferences'
import { createRequestId } from '../api/requestId'
import { listPaperConversations } from '../api/conversations'
import { ask, listMessages, paperConversation } from '../api/ai'
import { usePaper } from '../api/usePaper'
import { statusText } from '../format'
import PaperDiscussion from '../components/PaperDiscussion.vue'
import PaperForm from '../components/PaperForm.vue'

const markdown = new MarkdownIt({ html: false }).disable('image')
markdown.validateLink = (url) => /^https?:\/\//i.test(url)
markdown.renderer.rules.link_open = (tokens, index, options, _env, renderer) => {
  tokens[index].attrSet('target', '_blank')
  tokens[index].attrSet('rel', 'noopener noreferrer')
  return renderer.renderToken(tokens, index, options)
}

const route = useRoute()
const router = useRouter()
const id = route.params.paperId
const { paper, loading, error, accessDenied, statusError, checkingStatus, load, refreshStatus } = usePaper(id)
const groupId = computed(() => typeof route.query.groupId === 'string' && /^\d+$/.test(route.query.groupId) ? route.query.groupId : '')
const owner = computed(() => paper.value?.ownerId === session.value?.user.id)
const parseLabel = computed(() => statusText[paper.value.parseStatus])
const indexLabel = computed(() => statusText[paper.value.indexStatus])
const actionError = ref('')
const pending = ref(false)
const editOpen = ref(false)
const preference = ref({ favorite: false, tags: [] })
const preferenceReady = ref(false)
const preferenceLoading = ref(false)
const preferenceError = ref('')
const preferenceSaving = ref(false)
const tagInput = ref('')
const aiReady = computed(() => paper.value?.parseStatus === 'READY' && paper.value.indexStatus === 'READY')
const overviewLoading = ref(false)
const overviewError = ref('')
const overview = ref(null)
const overviewGenerating = ref(false)
let overviewConversationId = ''

async function loadPreference() {
  if (!paper.value) return
  preferenceLoading.value = true
  preferenceError.value = ''
  try {
    preference.value = await getPreference(id)
    preferenceReady.value = true
  } catch (failure) {
    preferenceError.value = failure.message
  } finally {
    preferenceLoading.value = false
  }
}

async function persistPreference(next) {
  if (!preferenceReady.value || preferenceSaving.value) return false
  preferenceSaving.value = true
  preferenceError.value = ''
  try {
    preference.value = await savePreference(id, next)
    return true
  } catch (failure) {
    preferenceError.value = failure.message
    return false
  } finally {
    preferenceSaving.value = false
  }
}

function toggleFavorite() {
  persistPreference({ favorite: !preference.value.favorite, tags: preference.value.tags })
}

async function addTag() {
  const tag = tagInput.value.trim()
  if (!tag) return
  if (tag.length > 30) {
    preferenceError.value = '标签不能超过 30 个字符。'
    return
  }
  if (preference.value.tags.includes(tag)) {
    tagInput.value = ''
    return
  }
  if (preference.value.tags.length >= 10) {
    preferenceError.value = '最多添加 10 个标签。'
    return
  }
  const saved = await persistPreference({ favorite: preference.value.favorite, tags: [...preference.value.tags, tag] })
  if (saved) tagInput.value = ''
}

function removeTag(tag) {
  persistPreference({ favorite: preference.value.favorite, tags: preference.value.tags.filter((item) => item !== tag) })
}

const overviewRequestId = ref('')

function findOverview(messages) {
  let overview = null
  for (const message of messages) {
    if (message.role === 'ASSISTANT' && message.mode === 'OVERVIEW') {
      overview = message
    }
  }
  return overview
}

async function conversationOverview(conversationId) {
  const first = await listMessages(conversationId, { page: 1, pageSize: 100 })
  const lastPage = Math.ceil(first.total / first.pageSize)
  for (let page = lastPage; page >= 1; page -= 1) {
    let history = first
    if (page > 1) history = await listMessages(conversationId, { page, pageSize: first.pageSize })
    const message = findOverview(history.items)
    if (message) return message
  }
}

async function loadOverview() {
  if (!aiReady.value || overviewLoading.value) return
  overviewLoading.value = true
  overviewError.value = ''
  overviewConversationId = ''
  try {
    // 会话按最近活动排序，新建空会话后仍需查找之前的概览。
    let page = 1
    while (aiReady.value) {
      const result = await listPaperConversations(id, { page, pageSize: 100 })
      for (const conversation of result.items) {
        if (!overviewConversationId) overviewConversationId = conversation.id
        const message = await conversationOverview(conversation.id)
        if (message) {
          overview.value = message
          return
        }
      }
      if (page * result.pageSize >= result.total) break
      page += 1
    }
  } catch (failure) {
    overviewError.value = failure.message
  } finally {
    overviewLoading.value = false
  }
}

function openCitation(item) {
  router.push({
    name: 'reader',
    params: { paperId: id },
    query: { page: item.pageNo },
    state: { citationExcerpt: item.excerpt },
  })
}

async function generateOverview() {
  if (overviewGenerating.value) return
  if (!overviewRequestId.value) overviewRequestId.value = createRequestId()
  overviewGenerating.value = true
  overviewError.value = ''
  try {
    let conversationId = overviewConversationId
    if (!conversationId) {
      const conversation = await paperConversation(id)
      conversationId = conversation.id
      overviewConversationId = conversationId
    }
    const result = await ask(conversationId, { mode: 'OVERVIEW', clientRequestId: overviewRequestId.value })
    overviewRequestId.value = ''
    overview.value = result.assistantMessage
  } catch (failure) {
    overviewError.value = failure.message
  } finally {
    overviewGenerating.value = false
  }
}

watch(paper, (value) => {
  if (p1Enabled && value) loadPreference()
})
watch(aiReady, loadOverview)

async function downloadPaper() {
  if (pending.value) return
  const filename = paper.value.originalFilename
  pending.value = true
  actionError.value = ''
  try {
    const file = await paperFile(id)
    savePdf(file, filename)
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function removePaper() {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await deletePaper(id)
    await router.replace('/papers')
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function retryProcessing(stage) {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await retryStage(id, stage)
    await load()
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <div class="page-wrap detail-page">
    <header class="topbar">
      <RouterLink class="button" :to="groupId ? '/groups/' + groupId : '/papers'"><ArrowLeft /> {{ groupId ? '返回课题组' : '返回论文库' }}</RouterLink>
    </header>
    <div v-if="loading && !paper" class="empty" role="status">正在加载论文…</div>
    <div v-else-if="!paper" class="empty">
      <p class="error" role="alert">{{ error }}</p>
      <RouterLink v-if="accessDenied" class="button" :to="{ name: 'records', params: { paperId: id } }">查看私人记录</RouterLink>
      <button v-else class="button" @click="load">重试</button>
    </div>
    <template v-else>
      <section class="surface detail">
        <h1>{{ paper.title }}</h1>
        <p v-if="paper.authors" class="muted">{{ paper.authors }}</p>
        <div class="button-row">
          <RouterLink class="button primary" :to="{ name: 'reader', params: { paperId: id }, query: route.query }"><Reading /> 在线阅读</RouterLink>
          <button class="button" :disabled="pending" @click="downloadPaper"><Download /> 下载 PDF</button>
          <button v-if="owner" class="button" @click="editOpen = true">编辑信息</button>
          <el-popconfirm v-if="owner" title="确认删除这篇论文？" @confirm="removePaper">
            <template #reference>
              <button class="button danger" :disabled="pending">删除论文</button>
            </template>
          </el-popconfirm>
        </div>
        <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>
        <dl>
          <div>
            <dt>解析</dt>
            <dd>
              {{ parseLabel }}
              <button v-if="owner && paper.parseStatus === 'FAILED'" class="button" :disabled="pending" @click="retryProcessing('parse')">重试解析</button>
            </dd>
          </div>
          <div>
            <dt>索引</dt>
            <dd>
              {{ indexLabel }}
              <button v-if="owner && paper.parseStatus === 'READY' && paper.indexStatus === 'FAILED'" class="button" :disabled="pending" @click="retryProcessing('index')">重试索引</button>
            </dd>
          </div>
          <div v-if="paper.pageCount">
            <dt>总页数</dt>
            <dd>{{ paper.pageCount }}</dd>
          </div>
        </dl>
        <section v-if="p1Enabled" class="preference" aria-label="收藏与标签">
          <div class="preference-row">
            <button class="favorite-button" type="button" :disabled="!preferenceReady || preferenceSaving" :aria-pressed="preference.favorite" @click="toggleFavorite">
              <StarFilled v-if="preference.favorite" aria-hidden="true" />
              <Star v-else aria-hidden="true" />
              <span>{{ preference.favorite ? '已收藏' : '收藏' }}</span>
            </button>
            <div class="tags">
              <span v-for="tag in preference.tags" :key="tag" class="tag">
                {{ tag }}
                <button type="button" class="tag-remove" :aria-label="'移除标签 ' + tag" :disabled="!preferenceReady || preferenceSaving" @click="removeTag(tag)">×</button>
              </span>
              <form class="tag-form" @submit.prevent="addTag">
                <input v-model="tagInput" maxlength="30" placeholder="添加标签后回车" :disabled="!preferenceReady || preferenceSaving || preference.tags.length >= 10" aria-label="添加标签" />
              </form>
            </div>
          </div>
          <p v-if="preferenceError" class="error" role="alert">{{ preferenceError }}
            <button v-if="!preferenceReady" class="button" @click="loadPreference">重新读取</button>
          </p>
          <p v-if="preferenceLoading" class="muted preference-loading" role="status">正在读取收藏与标签…</p>
        </section>
        <p v-if="error || paper.parseError || paper.indexError" class="error" role="alert">{{ error || paper.parseError || paper.indexError }}</p>
        <p v-if="statusError" class="error" role="alert">
          {{ statusError }} <button class="button" :disabled="checkingStatus" @click="refreshStatus">重新检查状态</button>
        </p>
        <template v-if="paper.abstractText">
          <h2>摘要</h2>
          <p class="abstract">{{ paper.abstractText }}</p>
        </template>
        <template v-if="paper.keywords">
          <h2>关键词</h2>
          <p>{{ paper.keywords }}</p>
        </template>
        <section v-if="aiReady" class="overview" aria-label="论文概览">
          <h2>概览</h2>
          <p v-if="overviewLoading" class="muted" role="status">正在读取概览…</p>
          <p v-else-if="overviewError" class="error" role="alert">
            {{ overviewError }} <button v-if="!overviewRequestId" class="button" @click="loadOverview">重新读取</button>
          </p>
          <template v-else-if="overview">
            <div class="overview-content" v-html="markdown.render(overview.content)"></div>
            <p v-if="overview.evidenceStatus === 'PARTIAL'" class="muted">仅部分内容有论文证据支持</p>
            <p v-else-if="overview.evidenceStatus === 'INSUFFICIENT'" class="muted">论文证据不足</p>
            <button
              v-for="item in overview.citations" :key="item.id" type="button"
              class="overview-source" @click="openCitation(item)"
            >
              <strong>引用 {{ item.citationNo }} · 第 {{ item.pageNo }} 页</strong>
              <span>{{ item.excerpt }}</span>
            </button>
          </template>
          <div v-if="!overviewLoading && !overview && (!overviewError || overviewRequestId)" class="overview-controls">
            <button class="button primary" type="button" :disabled="overviewGenerating" @click="generateOverview">
              <span v-if="overviewGenerating">生成中…</span>
              <span v-else-if="overviewError">重试生成</span>
              <span v-else>生成概览</span>
            </button>
          </div>
        </section>
      </section>
      <PaperDiscussion
        v-if="groupId" :key="route.fullPath" :group-id="groupId" :paper-id="id"
        :comment-id="route.query.comment" :comment-page="Number(route.query.commentPage) || 1"
      />
      <PaperForm v-model:open="editOpen" :paper="paper" @saved="paper = $event" />
    </template>
  </div>
</template>

<style scoped>
.overview-source {
  display: grid; gap: 4px; width: 100%; margin-top: 10px; padding: 10px 14px;
  background: #fbf5ed; border: 1px solid var(--line); border-radius: 9px;
  text-align: left; color: var(--accent); font-size: 13px; transition: background 160ms ease;
}
.overview-source:hover { background: #f4e8d8; }
.overview-source span { color: var(--ink); overflow-wrap: anywhere; line-height: 1.6; }
.overview-controls { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; font-size: 13px; }
.overview-controls .button { border-radius: 999px; }
.detail { margin-bottom: 21px; padding: clamp(18px, 4vw, 38px); }
h1 { font: 700 clamp(24px, 4vw, 42px)/1.2 Georgia, var(--display); overflow-wrap: anywhere; margin-bottom: 12px; }
h2 { font: 700 19px var(--display); margin-bottom: 8px; }
.abstract { white-space: pre-wrap; line-height: 1.7; }
dl { display: flex; flex-wrap: wrap; gap: 14px 26px; padding: 15px 0; border-block: 1px solid var(--line); margin: 23px 0 17px; }
dl div { display: flex; gap: 8px; align-items: center; }
dt { font-weight: 650; }
dd { margin: 0; color: var(--muted); }
dd .button { min-height: 28px; padding: 3px 7px; margin-left: 3px; }
.detail .error { margin: 14px 0; }
.preference { margin: 4px 0 17px; }
.preference-row { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
.favorite-button { display: inline-flex; align-items: center; gap: 7px; min-height: 36px; padding: 6px 13px; border: 1px solid #dcc9b2; border-radius: 999px; background: #fff; color: #6f4e30; font-weight: 600; }
.favorite-button:hover:not(:disabled) { background: #f6ecdf; }
.favorite-button[aria-pressed='true'] { background: #f6e7cd; color: #9a6a1f; }
.favorite-button svg { font-size: 16px; }
.tags { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; min-width: 0; }
.tag { display: inline-flex; align-items: center; gap: 5px; padding: 4px 9px; border-radius: 999px; background: #f1e6d8; color: #5c432c; font-size: 13px; }
.tag-remove { display: inline-grid; place-items: center; width: 17px; height: 17px; padding: 0; border: 0; border-radius: 50%; background: #d9c4a9; color: #4d3823; font-size: 12px; line-height: 1; }
.tag-remove:hover:not(:disabled) { background: #c3a787; }
.tag-form input { width: 150px; padding: 5px 10px; border: 1px solid #ded4c8; border-radius: 999px; background: #fff; color: var(--ink); font-size: 13px; }
.tag-form input:focus { border-color: #a47b59; outline: none; box-shadow: 0 0 0 3px #a47b591b; }
.preference-loading { margin: 8px 0 0; font-size: 13px; }
.overview { margin-top: 21px; padding-top: 17px; border-top: 1px solid var(--line); }
.overview-content { line-height: 1.7; overflow-wrap: anywhere; }
.overview-content :deep(p) { margin-bottom: 8px; }
.overview-content :deep(a) { color: var(--accent); text-decoration: underline; }
.overview-content :deep(pre) { overflow: auto; }
.overview .button { min-height: 34px; padding: 7px 14px; }
</style>
