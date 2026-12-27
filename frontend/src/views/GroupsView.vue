<script setup>
import { computed, ref, useId, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Plus } from '@element-plus/icons-vue'
import * as groupApi from '../api/groups'
import { listPapers } from '../api/papers'
import { formatDate } from '../format'
import CollectionPage from '../components/CollectionPage.vue'

const route = useRoute()
const router = useRouter()
const formId = useId()
const groupId = computed(() => route.params.groupId)
const group = ref(null)
const groups = ref([])
const groupFilter = ref('ALL')
const groupFilters = computed(() => [
  { role: 'ALL', title: '全部课题组', items: groups.value, empty: '你还没有加入课题组。' },
  {
    role: 'MENTOR',
    title: '我管理的',
    items: groups.value.filter((item) => item.myRole === 'MENTOR'),
    empty: '你还没有管理的课题组。',
  },
  {
    role: 'STUDENT',
    title: '我参与的',
    items: groups.value.filter((item) => item.myRole === 'STUDENT'),
    empty: '你还没有以学生身份参与课题组。',
  },
])
const members = ref([])
const publications = ref([])
const owned = ref([])
const groupListPageSize = 20
const groupsPage = ref(1)
const groupsOffset = computed(() => (groupsPage.value - 1) * groupListPageSize)
const memberPage = ref(1)
const paperPage = ref(1)
const memberTotal = ref(0)
const paperTotal = ref(0)
const readingItems = ref([])
const readingPage = ref(1)
const readingTotal = ref(0)
const readingLoading = ref(false)
const readingError = ref('')
const readingStatusText = {
  UNREAD: '未读',
  READING: '阅读中',
  READ: '已读',
  REVIEW: '待复习',
}
const tab = ref('papers')
const panel = ref('')
const name = ref('')
const description = ref('')
const username = ref('')
const chosenPaper = ref('')
const ownedQuery = ref('')
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const dialogError = ref('')
const dialogText = {
  create: { title: '创建课题组', submit: '创建' },
  member: { title: '添加成员', submit: '添加' },
  publish: { title: '发布论文', submit: '发布' },
}
const dialogTitle = computed(() => dialogText[panel.value]?.title)
const submitLabel = computed(() => {
  if (busy.value) return '提交中…'
  return dialogText[panel.value]?.submit
})
let requestNumber = 0

async function load() {
  const active = ++requestNumber
  const id = groupId.value
  loading.value = true
  error.value = ''
  try {
    if (!id) {
      group.value = null
      const firstPage = await groupApi.listGroups({ page: 1, pageSize: 100 })
      if (active !== requestNumber) return
      const items = [...firstPage.items]
      const totalPages = Math.ceil(firstPage.total / firstPage.pageSize)
      for (let page = 2; page <= totalPages; page += 1) {
        const result = await groupApi.listGroups({ page, pageSize: firstPage.pageSize })
        if (active !== requestNumber) return
        items.push(...result.items)
      }
      groups.value = items
    } else {
      const [details, people, papers] = await Promise.all([
        groupApi.getGroup(id),
        groupApi.listMembers(id, { page: memberPage.value }),
        groupApi.listPublications(id, { page: paperPage.value }),
      ])
      if (active !== requestNumber) return
      group.value = details
      members.value = people.items
      memberTotal.value = people.total
      publications.value = papers.items
      paperTotal.value = papers.total
    }
  } catch (failure) {
    if (active === requestNumber) error.value = failure.message
  } finally {
    if (active === requestNumber) loading.value = false
  }
}

async function searchOwned() {
  try {
    const result = await listPapers({ scope: 'owned', q: ownedQuery.value, pageSize: 100 })
    owned.value = result.items
    if (!owned.value.some((paper) => paper.id === chosenPaper.value)) chosenPaper.value = ''
  } catch (failure) {
    dialogError.value = failure.message
  }
}

function open(action) {
  dialogError.value = ''
  panel.value = action
  name.value = ''
  description.value = ''
  username.value = ''
  chosenPaper.value = ''
  ownedQuery.value = ''
  if (action === 'publish') searchOwned()
}

async function save() {
  dialogError.value = ''
  if (panel.value === 'create' && !name.value) {
    dialogError.value = '请输入课题组名称。'
    return
  }
  busy.value = true
  try {
    if (panel.value === 'create') {
      const created = await groupApi.createGroup({ name: name.value, description: description.value || null })
      panel.value = ''
      await router.push('/groups/' + created.id)
      return
    }
    if (panel.value === 'member') {
      await groupApi.addMember(groupId.value, username.value)
    } else {
      await groupApi.publishPaper(groupId.value, chosenPaper.value)
    }
    panel.value = ''
    await load()
  } catch (failure) {
    dialogError.value = failure.message
  } finally {
    busy.value = false
  }
}

async function withdraw(id) {
  busy.value = true
  try {
    await groupApi.withdrawPaper(groupId.value, id)
    if (publications.value.length === 1 && paperPage.value > 1) paperPage.value -= 1
    else await load()
  } catch (failure) {
    error.value = failure.message
  } finally {
    busy.value = false
  }
}

function memberProgress(member) {
  const label = readingStatusText[member.status] || '未读'
  return member.lastPage != null ? label + ' · 第 ' + member.lastPage + ' 页' : label
}

async function loadReadingList() {
  if (!groupId.value) return
  readingLoading.value = true
  readingError.value = ''
  try {
    const result = await groupApi.readingList(groupId.value, { page: readingPage.value, pageSize: 20 })
    readingItems.value = result.items
    readingTotal.value = result.total
  } catch (failure) {
    readingError.value = failure.message
  } finally {
    readingLoading.value = false
  }
}

watch(tab, (value) => {
  if (value === 'reading') loadReadingList()
})
watch(readingPage, () => {
  if (tab.value === 'reading') loadReadingList()
})
watch(groupFilter, () => { groupsPage.value = 1 })
watch([groupId, memberPage, paperPage], ([id], previous) => {
  if (id !== previous[0]) {
    group.value = null
    tab.value = 'papers'
    memberPage.value = 1
    paperPage.value = 1
    readingPage.value = 1
    readingItems.value = []
  }
  load()
}, { immediate: true })
</script>

<template>
  <CollectionPage :title="groupId ? group?.name || '课题组' : '我的课题组'" :fixed-title="!groupId" :align-action-end="Boolean(groupId)">
    <template #title-meta>
      <span v-if="groupId && group" class="group-role" :class="{ 'group-role-mentor': group.myRole === 'MENTOR' }">
        {{ group.myRole === 'MENTOR' ? '导师' : '学生' }}
      </span>
    </template>
    <template #action>
      <button v-if="!groupId" class="collection-action" type="button" @click="open('create')">
        <Plus aria-hidden="true" /> 创建课题组
      </button>
      <RouterLink v-else class="collection-action collection-action-secondary" to="/groups">
        <ArrowLeft aria-hidden="true" /> 全部课题组
      </RouterLink>
    </template>

    <p v-if="group?.description" class="group-description muted">{{ group.description }}</p>
    <p v-if="error" class="error" role="alert">
      {{ error }} <button class="button" @click="load">重试</button>
    </p>
    <div v-if="loading && !group" class="empty" role="status">正在加载课题组…</div>
    <el-tabs v-else-if="!groupId" v-model="groupFilter" class="group-filter-tabs">
      <el-tab-pane v-for="filter in groupFilters" :key="filter.role" :name="filter.role">
        <template #label>
          <span class="group-filter-label">
            {{ filter.title }} <span class="group-filter-count">{{ filter.items.length }}</span>
          </span>
        </template>
        <template v-if="filter.role === groupFilter">
          <ul v-if="filter.items.length" class="group-cards">
            <li v-for="item in filter.items.slice(groupsOffset, groupsOffset + groupListPageSize)" :key="item.id">
              <RouterLink class="group-card" :to="'/groups/' + item.id">
                <div class="group-card-main">
                  <div class="group-card-heading">
                    <h2>{{ item.name }}</h2>
                    <span class="group-role" :class="{ 'group-role-mentor': item.myRole === 'MENTOR' }">{{ item.myRole === 'MENTOR' ? '导师' : '学生' }}</span>
                  </div>
                  <p v-if="item.description" class="group-card-description">{{ item.description }}</p>
                </div>
                <span class="group-card-entry" aria-hidden="true">
                  <span>进入课题组</span>
                  <ArrowRight />
                </span>
              </RouterLink>
            </li>
          </ul>
          <p v-else-if="!error" class="group-empty">{{ filter.empty }}</p>
          <el-pagination v-if="filter.items.length > groupListPageSize" v-model:current-page="groupsPage" :total="filter.items.length" :page-size="groupListPageSize" :pager-count="5" layout="prev, pager, next" />
        </template>
      </el-tab-pane>
    </el-tabs>
    <section v-else-if="group" class="surface group-panel">
      <el-tabs v-model="tab">
        <el-tab-pane label="组内论文" name="papers">
          <div v-if="group.myRole === 'MENTOR'" class="toolbar">
            <button class="button primary" @click="open('publish')"><Plus /> 发布论文</button>
          </div>
          <p v-if="!publications.length" class="empty">还没有组内论文。</p>
          <div v-for="item in publications" :key="item.paper.id" class="line">
            <div>
              <RouterLink class="group-link" :to="{ name: 'paper', params: { paperId: item.paper.id }, query: { groupId } }">
                <strong>{{ item.paper.title }}</strong>
              </RouterLink>
              <small class="muted">{{ formatDate(item.publishedAt) }}</small>
            </div>
            <el-popconfirm v-if="group.myRole === 'MENTOR'" title="撤回这篇组内论文？" @confirm="withdraw(item.paper.id)">
              <template #reference>
                <button class="button" :disabled="busy">撤回</button>
              </template>
            </el-popconfirm>
          </div>
          <el-pagination v-if="paperTotal > 20" v-model:current-page="paperPage" :total="paperTotal" :page-size="20" layout="prev, pager, next" />
        </el-tab-pane>
        <el-tab-pane label="成员" name="members">
          <div v-if="group.myRole === 'MENTOR'" class="toolbar">
            <button class="button primary" @click="open('member')"><Plus /> 添加成员</button>
          </div>
          <div v-for="item in members" :key="item.userId" class="line">
            <div>
              <strong>{{ item.displayName }}</strong>
              <small class="muted">{{ item.username }}</small>
            </div>
            <span class="muted">{{ item.role === 'MENTOR' ? '导师' : '学生' }}</span>
          </div>
          <el-pagination v-if="memberTotal > 20" v-model:current-page="memberPage" :total="memberTotal" :page-size="20" layout="prev, pager, next" />
        </el-tab-pane>
        <el-tab-pane label="阅读清单" name="reading" lazy>
          <div v-if="readingLoading" class="empty">正在加载阅读清单…</div>
          <div v-else-if="readingError" class="error" role="alert">{{ readingError }} <button class="button" @click="loadReadingList">重试</button></div>
          <p v-else-if="!readingItems.length" class="empty">还没有阅读清单。</p>
          <template v-else>
            <div v-for="item in readingItems" :key="item.paperId" class="reading-card">
              <RouterLink class="group-link" :to="{ name: 'paper', params: { paperId: item.paperId }, query: { groupId } }">
                <strong>{{ item.title }}</strong>
              </RouterLink>
              <div class="reading-members">
                <div v-for="member in item.members" :key="member.userId" class="reading-member">
                  <span class="reading-name">{{ member.displayName }}</span>
                  <span class="muted">{{ memberProgress(member) }}</span>
                </div>
              </div>
            </div>
            <el-pagination v-if="readingTotal > 20" v-model:current-page="readingPage" :total="readingTotal" :page-size="20" layout="prev, pager, next" />
          </template>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog
      class="paperlark-dialog" :model-value="Boolean(panel)" :title="dialogTitle"
      width="min(500px, calc(100vw - 28px))" align-center append-to-body
      :show-close="!busy" :close-on-click-modal="!busy" :close-on-press-escape="!busy" @update:model-value="panel = ''"
    >
      <form :id="formId" class="form-stack" @submit.prevent="save">
        <template v-if="panel === 'create'">
          <label class="field">
            课题组名称<input v-model.trim="name" required maxlength="100" />
          </label>
          <label class="field">
            简介<textarea v-model.trim="description" maxlength="1000" />
          </label>
        </template>
        <label v-if="panel === 'member'" class="field">已有账号的用户名<input v-model.trim="username" required pattern="[A-Za-z0-9_]{3,32}" maxlength="32" /></label>
        <template v-if="panel === 'publish'">
          <div class="button-row">
            <input v-model.trim="ownedQuery" class="input owned-query" aria-label="搜索我上传的论文" placeholder="搜索我上传的论文" @keydown.enter.prevent="searchOwned" />
            <button class="button" type="button" @click="searchOwned">搜索</button>
          </div>
          <label class="field">
            论文
            <select v-model="chosenPaper" required>
              <option disabled value="">选择本人上传的论文</option>
              <option v-for="paper in owned" :key="paper.id" :value="paper.id">{{ paper.title }}</option>
            </select>
          </label>
        </template>
        <p v-if="dialogError" class="error" role="alert">{{ dialogError }}</p>
      </form>
      <template #footer>
        <button class="button" type="button" :disabled="busy" @click="panel = ''">取消</button>
        <button class="button primary" type="submit" :form="formId" :disabled="busy">{{ submitLabel }}</button>
      </template>
    </el-dialog>
  </CollectionPage>
</template>

<style scoped>
.group-role { display: inline-flex; padding: 4px 10px; border: 1px solid var(--line); border-radius: 999px; background: #f2eee7; color: #645444; font-size: 13px; font-weight: 600; white-space: nowrap; }
.group-role-mentor { border-color: #e4d0ba; border-radius: 4px; background: #f3e6d5; color: #6c492c; }
.group-description { margin: -10px 0 19px; line-height: 1.6; overflow-wrap: anywhere; }
.group-filter-tabs { max-width: 780px; }
.group-filter-tabs :deep(.el-tabs__header) { margin-bottom: 14px; }
.group-filter-tabs :deep(.el-tabs__nav-wrap::after) { height: 1px; background: var(--line); }
.group-filter-tabs :deep(.el-tabs__item) { height: 42px; padding-inline: clamp(6px, 1.2vw, 16px); color: var(--muted); }
.group-filter-tabs :deep(.el-tabs__item.is-active), .group-filter-tabs :deep(.el-tabs__item:hover) { color: var(--accent); }
.group-filter-tabs :deep(.el-tabs__active-bar) { background: var(--accent); }
.group-filter-tabs :deep(.el-tabs__content) { overflow: visible; }
.group-filter-label { display: inline-flex; align-items: baseline; gap: 5px; font-weight: 600; }
.group-filter-count { font-size: 11px; font-variant-numeric: tabular-nums; }
.group-cards { display: grid; gap: 10px; margin: 0; padding: 0; list-style: none; }
.group-card { display: flex; align-items: center; justify-content: space-between; gap: 14px; min-height: 87px; padding: 15px 16px; border: 1px solid var(--line); border-radius: 12px; background: var(--paper); transition: border-color 160ms ease, box-shadow 160ms ease; }
.group-card:hover, .group-card:focus-visible { border-color: #c9aa8b; box-shadow: 0 4px 12px #6040220d; }
.group-card-main { min-width: 0; }
.group-card-heading { display: flex; flex-wrap: wrap; align-items: center; gap: 5px 8px; }
.group-card h2 { margin: 0; font: 700 18px/1.35 var(--display); overflow-wrap: anywhere; }
.group-card .group-role { padding: 2px 8px; font-size: 12px; }
.group-card-description { display: -webkit-box; overflow: hidden; -webkit-box-orient: vertical; -webkit-line-clamp: 2; margin: 5px 0 0; color: var(--muted); font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.group-card-entry { display: inline-flex; align-items: center; flex: none; gap: 5px; color: var(--accent); font-size: 13px; font-weight: 600; }
.group-empty { margin: 0; padding: 12px 0; color: var(--muted); font-size: 13px; line-height: 1.5; }
.group-panel { padding: 15px clamp(14px, 3vw, 28px); }
.line { display: flex; align-items: center; justify-content: space-between; gap: 13px; padding: 14px 2px; border-bottom: 1px solid var(--line); overflow-wrap: anywhere; }
.line:last-child { border: 0; }
.line small { display: block; margin-top: 5px; }
.group-link:hover { color: var(--accent); text-decoration: underline; }
.reading-card { padding: 14px 2px; border-bottom: 1px solid var(--line); overflow-wrap: anywhere; }
.reading-card:last-child { border: 0; }
.reading-members { display: grid; gap: 6px; margin-top: 9px; }
.reading-member { display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 13px; }
.reading-name { font-weight: 600; }
.toolbar { display: flex; justify-content: flex-end; padding-bottom: 8px; }
.owned-query { flex: 1; min-width: 140px; }
.el-pagination { margin-top: 10px; }
@media (max-width: 600px) {
  .group-filter-tabs :deep(.el-tabs__item) { font-size: 12px; }
  .group-card { gap: 8px; padding: 12px; }
  .group-card-entry span { display: none; }
}
</style>
