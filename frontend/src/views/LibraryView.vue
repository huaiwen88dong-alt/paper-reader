<script setup>
import { p1Enabled } from '../features'
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, DataAnalysis, Document, Star, StarFilled, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElOption, ElSelect } from 'element-plus'
import { mockEnabled, session } from '../api/client'
import { getPaper, listPapers } from '../api/papers'
import { loadPages } from '../api/notes'
import { getPreference } from '../api/preferences'
import { formatDate } from '../format'
import { recentPaperIds } from '../readingHistory'
import CollectionPage from '../components/CollectionPage.vue'
import ComparePapersDialog from '../components/ComparePapersDialog.vue'
import PaperForm from '../components/PaperForm.vue'
import PaperThumbnail from '../components/PaperThumbnail.vue'

const router = useRouter()
const collectionPage = ref(null)
const papersSection = ref(null)
const query = ref('')
const scope = ref('all')
const page = ref(1)
const pageSize = 10
const total = ref(0)
const papers = ref([])
const recentPapers = ref([])
const recentLoading = ref(true)
const loading = ref(true)
const error = ref('')
const uploadOpen = ref(false)
const preferences = reactive(new Map())
const favoritesOnly = ref(false)
const tagFilter = ref('')
const tagsLoading = ref(false)
const preferenceRequests = new Map()
const tagOptions = computed(() => {
  const tags = new Set()
  for (const preference of preferences.values()) {
    for (const tag of preference.tags) tags.add(tag)
  }
  return [...tags].sort((a, b) => a.localeCompare(b, 'zh-CN'))
})
let tagsLoaded = false
let filteredPapers = null
const statusFilter = ref('all')
const compareMode = ref(false)
const compareSelection = ref([])
const compareOpen = ref(false)
const statusOptions = [
  { value: 'all', label: '全部' },
  { value: 'processing', label: '待处理' },
  { value: 'ready', label: '可问答' },
  { value: 'parseFailed', label: '解析失败' },
  { value: 'indexFailed', label: '索引失败' },
]
let timer
let requestNumber = 0

function statusGroup(paper) {
  if (paper.parseStatus === 'FAILED') return 'parseFailed'
  if (paper.parseStatus === 'READY') {
    if (paper.indexStatus === 'FAILED') return 'indexFailed'
    if (paper.indexStatus === 'READY') return 'ready'
  }
  return 'processing'
}

const filtered = computed(() => favoritesOnly.value || tagFilter.value || statusFilter.value !== 'all')
const emptyMessage = computed(() => {
  if (tagFilter.value) return '没有符合此标签和筛选条件的论文。'
  if (query.value) return '没有匹配的论文。'
  if (statusFilter.value !== 'all') return '没有符合该状态的论文。'
  if (favoritesOnly.value) return '还没有收藏的论文。'
  return '论文库还没有论文。'
})

function isFavorite(paper) {
  return Boolean(preferences.get(paper.id)?.favorite)
}

const compareCount = computed(() => compareSelection.value.length)
const compareReady = computed(() =>
  compareCount.value >= 2 &&
  compareCount.value <= 5 &&
  compareSelection.value.every((paper) => paper.parseStatus === 'READY' && paper.indexStatus === 'READY'))
const canSelectPage = computed(() => {
  let count = compareCount.value
  for (const paper of papers.value) {
    if (!isCompared(paper)) count += 1
  }
  return count <= 5
})

const allPageSelected = computed(() =>
  papers.value.length > 0 && papers.value.every((paper) => isCompared(paper)))

function isCompared(paper) {
  return compareSelection.value.some((item) => item.id === paper.id)
}

function toggleCompareMode() {
  compareMode.value = !compareMode.value
  compareSelection.value = []
}

function toggleCompareSelect(paper) {
  const index = compareSelection.value.findIndex((item) => item.id === paper.id)
  if (index >= 0) compareSelection.value.splice(index, 1)
  else if (compareCount.value < 5) compareSelection.value.push(paper)
  else ElMessage.warning('最多选择 5 篇论文。')
}

function toggleSelectAll(checked) {
  if (checked) {
    for (const paper of papers.value) {
      if (!isCompared(paper)) toggleCompareSelect(paper)
    }
  } else {
    const ids = new Set(papers.value.map((paper) => paper.id))
    compareSelection.value = compareSelection.value.filter((paper) => !ids.has(paper.id))
  }
}

function openCompare() {
  if (compareCount.value < 2 || compareCount.value > 5) return
  if (!compareReady.value) {
    ElMessage.warning('参与比较的论文需全部完成解析与索引。')
    return
  }
  compareOpen.value = true
}

// 同一页内复用已读偏好和正在进行的请求，离开论文库后自动失效。
async function readPreference(paper) {
  if (preferences.has(paper.id)) return
  if (preferenceRequests.has(paper.id)) return preferenceRequests.get(paper.id)
  const request = getPreference(paper.id)
  preferenceRequests.set(paper.id, request)
  try {
    preferences.set(paper.id, await request)
  } finally {
    preferenceRequests.delete(paper.id)
  }
}

async function loadPreferences(items, request, required = false) {
  if (!p1Enabled) return
  for (let start = 0; start < items.length; start += pageSize) {
    if (request !== requestNumber) return
    const batch = items.slice(start, start + pageSize)
    const results = await Promise.allSettled(batch.map(readPreference))
    if (required) {
      const failed = results.find(result => result.status === 'rejected')
      if (failed) throw failed.reason
    }
  }
}

async function loadTags(open) {
  if (!open || tagsLoading.value || tagsLoaded) return
  tagsLoading.value = true
  const request = requestNumber
  try {
    let items = papers.value
    if (query.value || scope.value !== 'all' || filtered.value || total.value > pageSize || loading.value) {
      items = await loadPages(params => listPapers({ ...params, scope: 'all' }))
    }
    await loadPreferences(items, request, true)
    tagsLoaded = request === requestNumber
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    tagsLoading.value = false
  }
}

function showFilteredPage() {
  total.value = filteredPapers.length
  page.value = Math.min(page.value, Math.max(1, Math.ceil(total.value / pageSize)))
  const start = (page.value - 1) * pageSize
  papers.value = filteredPapers.slice(start, start + pageSize)
  loadPreferences(papers.value, requestNumber)
}

async function load() {
  filteredPapers = null
  const currentRequest = ++requestNumber
  loading.value = true
  error.value = ''
  const params = { q: query.value, scope: scope.value }
  try {
    if (!filtered.value) {
      const result = await listPapers({ ...params, page: page.value, pageSize })
      if (currentRequest !== requestNumber) return
      papers.value = result.items
      total.value = result.total
      loadPreferences(result.items, currentRequest)
      return
    }

    // 后端只支持范围和搜索。先在完整结果中筛选，再按每页十篇分页。
    let matches = await loadPages((pagination) => listPapers({ ...params, ...pagination }))
    if (currentRequest !== requestNumber) return
    if (statusFilter.value !== 'all') {
      matches = matches.filter((paper) => statusGroup(paper) === statusFilter.value)
    }
    if (favoritesOnly.value || tagFilter.value) {
      await loadPreferences(matches, currentRequest, true)
      if (currentRequest !== requestNumber) return
      if (favoritesOnly.value) matches = matches.filter(isFavorite)
      if (tagFilter.value) {
        matches = matches.filter(paper => preferences.get(paper.id).tags.includes(tagFilter.value))
      }
    }
    filteredPapers = matches
    showFilteredPage()
  } catch (failure) {
    if (currentRequest === requestNumber) error.value = failure.message
  } finally {
    if (currentRequest === requestNumber) loading.value = false
  }
}

async function loadRecent() {
  const activeSession = session.value
  if (!activeSession) {
    recentPapers.value = []
    recentLoading.value = false
    return
  }

  let ids = recentPaperIds()
  if (import.meta.env.DEV && mockEnabled && activeSession.user.id === '1') {
    const { demoRecentIds } = await import('../mock/paperCatalog')
    ids = [...new Set([...ids, ...demoRecentIds])]
  }
  if (session.value !== activeSession) return
  const results = await Promise.allSettled(ids.slice(0, 3).map(getPaper))
  if (session.value !== activeSession) return
  recentPapers.value = results
    .filter((result) => result.status === 'fulfilled')
    .map((result) => ({ ...result.value }))
  recentLoading.value = false
}

function paperStatus(paper) {
  if (paper.parseStatus === 'FAILED') return '解析失败'
  if (paper.parseStatus === 'READY') {
    if (paper.indexStatus === 'FAILED') return '索引失败'
    if (paper.indexStatus === 'READY') return '可问答'
  }
  return '处理中'
}

function refreshFromFirstPage() {
  clearTimeout(timer)
  page.value = 1
  load()
}

async function changePage(nextPage) {
  if (page.value === nextPage) return
  page.value = nextPage
  if (filteredPapers) showFilteredPage()
  else await load()
  await nextTick()
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  papersSection.value?.scrollIntoView({ behavior: reduceMotion ? 'instant' : 'smooth', block: 'start' })
}

watch(query, () => {
  requestNumber += 1
  clearTimeout(timer)
  timer = setTimeout(refreshFromFirstPage, 250)
})
watch([scope, statusFilter, favoritesOnly, tagFilter], refreshFromFirstPage)

function shortcut(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    collectionPage.value?.focusSearch()
  }
}

onMounted(() => {
  load()
  loadRecent()
  window.addEventListener('keydown', shortcut)
})
onBeforeUnmount(() => {
  requestNumber += 1
  clearTimeout(timer)
  window.removeEventListener('keydown', shortcut)
})
</script>

<template>
  <CollectionPage ref="collectionPage" v-model:query="query" class="library" title="我的论文" search-label="搜索论文" @search="refreshFromFirstPage">
    <template #action>
      <button class="collection-action" type="button" @click="uploadOpen = true">
        <Upload aria-hidden="true" /> 上传论文
      </button>
      <button class="collection-action collection-action-secondary" type="button" :aria-pressed="compareMode" @click="toggleCompareMode">
        <DataAnalysis aria-hidden="true" /> {{ compareMode ? '取消比较' : '比较论文' }}
      </button>
    </template>

    <template #default>
      <section class="recent" aria-labelledby="recent-heading">
        <div class="section-heading">
          <h2 id="recent-heading">最近阅读</h2>
        </div>
        <div v-if="recentLoading" class="recent-grid" role="status" aria-label="正在加载最近阅读">
          <el-skeleton v-for="index in 3" :key="index" class="recent-skeleton" :rows="2" animated />
        </div>
        <p v-else-if="!recentPapers.length" class="recent-empty">打开一篇论文后，可以在这里继续阅读。</p>
        <div v-else class="recent-grid">
          <RouterLink
            v-for="paper in recentPapers" :key="paper.id"
            class="recent-card" :to="{ name: 'reader', params: { paperId: paper.id } }"
            :aria-label="'阅读 ' + paper.title"
          >
            <div class="recent-cover">
              <div class="cover">
                <PaperThumbnail :paper-id="paper.id" @loaded="paper.pageCount = $event" />
              </div>
            </div>
            <div class="recent-copy">
              <h3 :title="paper.title">{{ paper.title }}</h3>
              <span v-if="paper.pageCount" class="page-total">共 {{ paper.pageCount }} 页</span>
            </div>
            <span class="card-arrow" aria-hidden="true"><ArrowRight /></span>
          </RouterLink>
        </div>
      </section>

      <section ref="papersSection" class="library-papers" aria-labelledby="papers-heading">
        <div class="section-heading papers-heading">
          <h2 id="papers-heading">
            全部论文 <small v-if="!error && !loading">{{ total }} 篇</small>
          </h2>
          <div class="heading-controls">
            <select v-model="scope" class="input scope" aria-label="论文范围">
              <option value="all">全部可读</option>
              <option value="owned">我上传的</option>
            </select>
            <select v-model="statusFilter" class="input scope" aria-label="状态筛选">
              <option v-for="option in statusOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
            </select>
            <el-select
              v-if="p1Enabled" v-model="tagFilter" class="tag-filter" :value-on-clear="''" placeholder="全部标签"
              aria-label="标签筛选" clearable filterable :loading="tagsLoading" no-data-text="暂无标签"
              @visible-change="loadTags"
            >
              <el-option v-for="tag in tagOptions" :key="tag" :value="tag" :label="tag" />
            </el-select>
            <button v-if="p1Enabled" class="favorites-toggle" type="button" :aria-pressed="favoritesOnly" @click="favoritesOnly = !favoritesOnly">
              <StarFilled v-if="favoritesOnly" aria-hidden="true" /><Star v-else aria-hidden="true" />
              只看收藏
            </button>
          </div>
        </div>
        <div v-if="compareMode" class="compare-bar" role="status">
          <p class="compare-bar-status">
            已选 {{ compareCount }} 篇
            <span v-if="compareCount < 2 || compareCount > 5">，需选择 2-5 篇</span>
            <span v-else-if="!compareReady">，所选论文需全部完成解析与索引</span>
          </p>
          <div class="compare-bar-actions">
            <button class="button" type="button" @click="toggleCompareMode">取消</button>
            <button class="button primary" type="button" :disabled="!compareReady" @click="openCompare">比较所选论文</button>
          </div>
        </div>
        <div class="paper-list">
          <el-skeleton v-if="loading" class="list-skeleton" :rows="5" animated />
          <div v-else-if="error" class="empty">
            <p class="error" role="alert">{{ error }}</p>
            <button class="button" @click="load">重试</button>
          </div>
          <div v-else-if="!papers.length" class="empty">
            <p>{{ emptyMessage }}</p>
            <button v-if="query" class="button" @click="query = ''">清空搜索</button>
            <button v-else-if="statusFilter !== 'all'" class="button" @click="statusFilter = 'all'">查看全部状态</button>
            <button v-else-if="favoritesOnly" class="button" @click="favoritesOnly = false">查看全部论文</button>
            <button v-else class="button primary" @click="uploadOpen = true">上传论文</button>
          </div>
          <template v-else>
            <table aria-labelledby="papers-heading">
              <thead>
                <tr>
                  <th v-if="compareMode" scope="col" class="compare-column">
                    <input type="checkbox" :disabled="!canSelectPage" :checked="allPageSelected" aria-label="全选本页论文" @change="toggleSelectAll($event.target.checked)" />
                  </th>
                  <th scope="col">标题</th>
                  <th scope="col" class="byline">作者</th>
                  <th scope="col" class="status-column">状态</th>
                  <th scope="col" class="updated">更新时间</th>
                  <th scope="col" class="actions">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="paper in papers" :key="paper.id">
                  <td v-if="compareMode" class="compare-column">
                    <input type="checkbox" :disabled="compareCount >= 5 && !isCompared(paper)" :checked="isCompared(paper)" :aria-label="'选择比较：' + paper.title" @change="toggleCompareSelect(paper)" />
                  </td>
                  <td>
                    <RouterLink class="paper-link" :to="{ name: 'paper', params: { paperId: paper.id } }" :title="paper.title">
                      <span class="paper-icon"><Document /></span>
                      <span class="paper-title">{{ paper.title }}</span>
                      <StarFilled v-if="isFavorite(paper)" class="paper-favorite" aria-label="已收藏" />
                    </RouterLink>
                  </td>
                  <td class="byline" :title="paper.authors">{{ paper.authors || '—' }}</td>
                  <td class="status-column">
                    <span class="paper-status">{{ paperStatus(paper) }}</span>
                  </td>
                  <td class="updated">
                    <time :datetime="paper.updatedAt">{{ formatDate(paper.updatedAt) }}</time>
                  </td>
                  <td class="actions">
                    <RouterLink class="read-link" :to="{ name: 'reader', params: { paperId: paper.id } }" :aria-label="'打开论文 ' + paper.title">
                      阅读 <ArrowRight />
                    </RouterLink>
                  </td>
                </tr>
              </tbody>
            </table>
          </template>
          <div v-if="total > pageSize && !error" class="pagination">
            <el-pagination :current-page="page" :total="total" :page-size="pageSize" :disabled="loading" layout="prev, pager, next" @update:current-page="changePage" />
          </div>
        </div>
      </section>

      <PaperForm v-model:open="uploadOpen" @saved="router.push({ name: 'paper', params: { paperId: $event.id } })" />
      <ComparePapersDialog v-if="compareOpen" v-model:open="compareOpen" :papers="compareSelection" />
    </template>
  </CollectionPage>
</template>

<style scoped>
.library { --accent: #8b6848; --muted: #81776d; }
.recent { margin-bottom: 29px; }
.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.section-heading h2 { display: flex; align-items: baseline; gap: 9px; margin: 0; font: 700 22px/1.3 var(--display); }
.section-heading small { color: var(--muted); font: 400 12px/1.3 system-ui, sans-serif; }
.recent-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
.recent-card { position: relative; display: grid; grid-template-rows: auto 1fr; min-width: 0; overflow: hidden; border-radius: 12px; border: 1px solid #e9dcc9; background: #f3e9da; transition: transform 170ms ease, background-color 170ms ease, box-shadow 170ms ease; }
.recent-card:hover { transform: translateY(-2px); background: #f5ecdf; box-shadow: 0 5px 13px #4c341911; }
.recent-cover { position: relative; display: grid; justify-items: center; align-items: end; height: clamp(135px, 14vw, 177px); padding-top: 12px; overflow: hidden; background: #faf3e9; }
.recent-cover::after { content: ""; position: absolute; inset: auto 0 0; height: 28%; background: #eadac4; clip-path: polygon(0 0, 50% 72%, 100% 0, 100% 100%, 0 100%); opacity: .76; pointer-events: none; }
.cover { height: 100%; max-height: 157px; width: clamp(72px, 8vw, 112px); }
.recent-copy { min-width: 0; display: flex; flex-direction: column; justify-content: space-between; gap: 8px; min-height: 98px; padding: 13px 15px 12px; }
.recent-copy h3 { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; margin: 0; font: 700 clamp(16px, 1.5vw, 21px)/1.25 Georgia, var(--display); }
.page-total { padding-right: 32px; color: #756756; font-size: 12px; }
.card-arrow { display: grid; place-items: center; position: absolute; bottom: 12px; right: 13px; width: 27px; height: 27px; background: #fff8ee; color: #765435; border: 1px solid #e7d4be; border-radius: 50%; transition: background-color 170ms ease, border-color 170ms ease, color 170ms ease; }
.recent-card:hover .card-arrow, .recent-card:focus-visible .card-arrow { background: var(--accent); border-color: var(--accent); color: #fff; }
.recent-empty, .recent-skeleton { padding: 17px; min-height: 95px; margin: 0; border: 1px solid var(--line); border-radius: 11px; background: #fff; color: var(--muted); font-size: 13px; }
.recent-skeleton { min-height: 233px; }

.library-papers { scroll-margin-top: 16px; }
.papers-heading { min-height: 37px; flex-wrap: wrap; }
.scope { width: auto; padding: 6px 8px; background: #fff; color: #615649; font-size: 12px; border-color: var(--line); border-radius: 7px; transition: border-color 160ms ease; }
.tag-filter {
  width: 132px;
  --el-border-radius-base: 7px;
  --el-border-color: var(--line);
  --el-color-primary: var(--accent);
  --el-text-color-placeholder: #615649;
}
.tag-filter :deep(.el-select__wrapper) { font-size: 12px; }
.scope:hover { border-color: #cbbcaa; }
.heading-controls { display: flex; flex-wrap: wrap; align-items: center; gap: 9px; }
.favorites-toggle { display: inline-flex; align-items: center; gap: 6px; min-height: 32px; padding: 6px 12px; border: 1px solid var(--line); border-radius: 7px; background: #fff; color: #615649; font-size: 12px; transition: border-color 160ms ease, background-color 160ms ease; }
.favorites-toggle:hover { border-color: #cbbcaa; }
.favorites-toggle[aria-pressed='true'] { background: #f6e7cd; color: #9a6a1f; border-color: #e3cdab; }
.paper-list { border: 1px solid var(--line); border-radius: 11px; overflow: hidden; background: #fff; }
.compare-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 10px; padding: 10px 13px; border: 1px solid #e7d9c8; border-radius: 9px; background: #faf1e5; color: #583e29; font-size: 13px; }
.compare-bar-status { margin: 0; flex: 1 1 200px; }
.compare-bar-status span { color: var(--muted); }
.compare-bar-actions { display: flex; align-items: center; gap: 8px; }
.compare-column { width: 44px; text-align: center; padding: 0 8px !important; }
.compare-column input[type='checkbox'] { width: 16px; height: 16px; accent-color: var(--accent); cursor: pointer; vertical-align: middle; }
table { border-collapse: collapse; width: 100%; table-layout: fixed; }
th, td { text-align: left; padding: 0 13px; border-bottom: 1px solid #efede9; }
th:first-child, td:first-child { padding-left: 16px; }
th { height: 38px; font-size: 12px; font-weight: 600; color: #776d62; background: #fafbf9; border-bottom-color: var(--line); }
td { height: 54px; font-size: 13px; }
tr:last-child td { border-bottom: 0; }
tbody tr { transition: background-color 150ms ease; }
tbody tr:hover, tbody tr:focus-within { background: #faf8f4; }
.byline { width: 18%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.status-column { width: 96px; white-space: nowrap; }
.paper-status { display: inline-block; padding: 3px 6px; border-radius: 4px; background: #f5f1eb; color: #795737; font-size: 12px; }
.updated { width: 162px; white-space: nowrap; }
td.byline, td.updated { color: var(--muted); font-variant-numeric: tabular-nums; }
.actions { width: 82px; text-align: right; padding-right: 16px; }
.paper-link { display: flex; align-items: center; gap: 10px; padding-block: 7px; width: fit-content; max-width: 100%; font-weight: 600; }
.paper-title { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.paper-link:hover { color: #714e30; }
.paper-icon { display: grid; place-items: center; width: 26px; height: 28px; background: #f5f1eb; color: var(--accent); border-radius: 5px; flex: none; font-size: 14px; }
.paper-favorite { color: #c8901c; font-size: 14px; flex: none; margin-left: 2px; }
.read-link { display: inline-flex; align-items: center; gap: 3px; padding: 5px 1px; color: #795737; white-space: nowrap; font-size: 12px; }
.read-link svg { transition: transform 160ms ease; }
.read-link:hover svg, .read-link:focus-visible svg { transform: translateX(2px); }
.pagination, .list-skeleton { padding: 15px; }
.pagination { display: flex; justify-content: flex-end; border-top: 1px solid var(--line); }

@media (max-width: 980px) {
  .recent-copy h3 { font-size: 17px; }
  .updated { width: 143px; }
}
@media (max-width: 760px) {
  .recent-grid { gap: 9px; }
  .recent-copy { padding-inline: 10px; }
  .recent-copy h3 { font-size: 15px; }
  .card-arrow { bottom: 9px; right: 9px; }
  th.updated, td.updated { display: none; }
  .status-column { width: 88px; }
}
@media (max-width: 600px) {
  .section-heading h2 { font-size: 19px; }
  .recent-grid { grid-template-columns: 1fr; }
  .recent-card {
    grid-template-columns: 64px minmax(0, 1fr) 24px;
    grid-template-rows: 1fr;
    align-items: center;
    gap: 10px;
    padding: 8px 10px 8px 8px;
  }
  .recent-cover { height: 76px; place-items: center; padding: 0; border-radius: 7px; }
  .recent-cover::after { height: 22%; clip-path: polygon(0 0, 50% 45%, 100% 0, 100% 100%, 0 100%); }
  .cover { width: 40px; height: 57px; }
  .recent-copy { justify-content: center; gap: 5px; min-height: 0; padding: 0; }
  .recent-copy h3 { font-size: clamp(15px, 3.9vw, 17px); }
  .page-total { padding-right: 0; }
  .card-arrow { position: static; width: 24px; height: 24px; }
  .recent-skeleton { min-height: 94px; padding: 12px; }
  th, td { padding-inline: 7px; }
  th:first-child, td:first-child { padding-left: 9px; }
  .byline { display: none; }
  .paper-icon { display: none; }
  .actions { width: 56px; padding-right: 8px; }
}
</style>
