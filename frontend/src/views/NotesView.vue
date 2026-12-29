<script setup>
import { p1Enabled } from '../features'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowRight, Notebook } from '@element-plus/icons-vue'
import { listPapers } from '../api/papers'
import { deleteNote, listPaperNotes, loadPages, noteKind, withLocation } from '../api/notes'
import { formatDate } from '../format'
import { privateRecordLinks } from '../privateRecords'
import { recentPaperIds } from '../readingHistory'
import CollectionPage from '../components/CollectionPage.vue'
import NoteEditor from '../components/NoteEditor.vue'

const route = useRoute()
const filters = ['全部类型', '阅读摘录', '个人思考', 'AI 总结']
if (p1Enabled) filters.push('阅读卡片')
const filter = ref(filters[0])
const query = ref('')
const groups = ref([])
const loading = ref(true)
const error = ref('')
const draft = ref(null)
const removing = ref(null)
const pending = ref(false)
const removeError = ref('')
const expanded = reactive(new Set())
const all = computed(() => route.query.view === 'all')
let disposed = false

const matching = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  const result = []
  for (const group of groups.value) {
    const notes = group.notes.filter((note) => {
      const kindMatches = filter.value === filters[0] || noteKind(note, note.location) === filter.value
      return kindMatches && [group.title, note.title, note.content].some((value) => value?.toLowerCase().includes(keyword))
    })
    if (notes.length) result.push({ ...group, notes })
  }
  return result.sort((a, b) => b.notes[0].updatedAt.localeCompare(a.notes[0].updatedAt))
})
const displayed = computed(() => all.value || query.value.trim() ? matching.value : matching.value.slice(0, 3))

async function load() {
  loading.value = true
  error.value = ''
  const sources = new Map(privateRecordLinks().map((item) => [item.paperId, { id: item.paperId, title: item.title }]))
  for (const id of recentPaperIds()) {
    if (!sources.has(id)) sources.set(id, { id, title: '论文 #' + id })
  }
  try {
    const papers = await loadPages((params) => listPapers({ ...params, scope: 'all' }))
    for (const paper of papers) sources.set(paper.id, { id: paper.id, title: paper.title, readable: true })
  } catch {
    error.value = '论文列表暂时无法加载，当前可查看本浏览器已关联的记录。'
  }

  const papers = [...sources.values()]
  groups.value = []
  for (let index = 0; index < papers.length && !disposed; index += 6) {
    const results = await Promise.allSettled(papers.slice(index, index + 6).map(async (paper) => {
      const notes = await loadPages((params) => listPaperNotes(paper.id, params))
      notes.sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
      return { ...paper, notes: notes.map(withLocation) }
    }))
    if (disposed) return
    for (const result of results) {
      if (result.status === 'fulfilled') groups.value.push(result.value)
      else if (result.reason.status !== 404) error.value = '部分笔记加载失败，可以重新加载。'
    }
  }
  if (disposed) return
  loading.value = false
}

function noteTarget(paper, note) {
  if (!paper.readable) return { name: 'records', params: { paperId: paper.id } }
  return { name: 'reader', params: { paperId: paper.id }, query: note.pageNo ? { page: note.pageNo, note: note.id } : {} }
}

function saved(note) {
  const group = groups.value.find((item) => item.id === note.paperId)
  group.notes = group.notes.map((item) => item.id === note.id ? withLocation(note) : item)
  group.notes.sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
}

function toggleGroup(paperId) {
  if (expanded.has(paperId)) expanded.delete(paperId)
  else expanded.add(paperId)
}

function confirmRemoval(note) {
  removeError.value = ''
  removing.value = note
}

function closeRemoval(open) {
  if (!open) removing.value = null
}

async function remove() {
  if (pending.value || !removing.value) return
  pending.value = true
  removeError.value = ''
  const note = removing.value
  try {
    await deleteNote(note)
    const group = groups.value.find((item) => item.id === note.paperId)
    group.notes = group.notes.filter((item) => item.id !== note.id)
    removing.value = null
  } catch (failure) {
    removeError.value = failure.message
  } finally {
    pending.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => { disposed = true })
</script>

<template>
  <CollectionPage v-model:query="query" title="我的笔记" search-label="搜索笔记标题、内容或论文" search-placeholder="搜索笔记标题、内容或论文…">
    <template #action>
      <RouterLink class="collection-action" :to="{ name: 'notes', query: all ? {} : { view: 'all' } }">
        <Notebook aria-hidden="true" /> {{ all ? '返回最近论文' : '全部笔记' }}
      </RouterLink>
    </template>

    <template #default>
      <div class="notes-filters" role="group" aria-label="笔记分类">
        <button v-for="kind in filters" :key="kind" type="button" :aria-pressed="filter === kind" @click="filter = kind">{{ kind }}</button>
      </div>

      <p v-if="loading" class="muted" role="status">正在加载笔记…</p>
      <template v-if="!loading || displayed.length">
        <p v-if="error && !loading" class="error" role="alert">
          {{ error }} <button class="button" @click="load">重试</button>
        </p>
        <p v-if="!displayed.length" class="notes-empty">
          {{ query || filter !== filters[0] ? '没有匹配的笔记。' : '打开一篇论文，在阅读工作台记下你的第一条笔记。' }}
        </p>
        <section v-for="paper in displayed" :key="paper.id" class="note-group" :aria-label="paper.title">
          <div class="note-group-header">
            <h2>{{ paper.title }}</h2>
            <button
              v-if="!all && paper.notes.length > 3" class="group-expand" type="button"
              :aria-expanded="expanded.has(paper.id)" @click="toggleGroup(paper.id)"
            >
              {{ expanded.has(paper.id) ? '收起笔记' : '展开全部 ' + paper.notes.length + ' 条' }}
            </button>
          </div>
          <div class="sticky-grid">
            <article
              v-for="note in all || expanded.has(paper.id) ? paper.notes : paper.notes.slice(0, 3)"
              :key="note.id" class="sticky-note" :data-kind="noteKind(note, note.location)"
            >
              <RouterLink class="sticky-body" :to="noteTarget(paper, note)">
                <p class="sticky-kind">
                  {{ noteKind(note, note.location) }}<span v-if="note.pageNo"> · 第 {{ note.pageNo }} 页</span>
                </p>
                <h3 v-if="note.title">{{ note.title }}</h3>
                <p class="sticky-content">{{ note.content }}</p>
              </RouterLink>
              <div class="sticky-footer">
                <time :datetime="note.updatedAt">{{ formatDate(note.updatedAt) }}</time>
                <div class="sticky-actions">
                  <button type="button" @click="draft = note">编辑</button>
                  <button type="button" @click="confirmRemoval(note)">删除</button>
                </div>
              </div>
            </article>
          </div>
        </section>
      </template>
      <RouterLink class="history-link" :to="{ name: 'records' }">历史问答与私人记录 <ArrowRight /></RouterLink>

      <NoteEditor :draft="draft" @close="draft = null" @saved="saved" />
      <el-dialog
        :model-value="Boolean(removing)" title="删除笔记" class="paperlark-dialog"
        width="min(420px, calc(100vw - 28px))" align-center append-to-body
        :close-on-click-modal="!pending" :close-on-press-escape="!pending" :show-close="!pending"
        @update:model-value="closeRemoval"
      >
        <p class="muted">删除这条私人笔记？</p>
        <p v-if="removeError" class="error" role="alert">{{ removeError }}</p>
        <template #footer>
          <button class="button" type="button" :disabled="pending" @click="removing = null">取消</button>
          <button class="button danger" type="button" :disabled="pending" @click="remove">确认删除</button>
        </template>
      </el-dialog>
    </template>
  </CollectionPage>
</template>

<style scoped>
.note-group-header, .sticky-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.notes-filters { display: flex; flex-wrap: wrap; gap: 4px 18px; margin-bottom: 23px; border-bottom: 1px solid var(--line); }
.notes-filters button { min-height: 36px; padding: 5px 0; border: 0; border-bottom: 2px solid transparent; background: transparent; color: var(--muted); font-size: 13px; }
.notes-filters button[aria-pressed='true'] { border-bottom-color: var(--accent); color: var(--accent); font-weight: 700; }
.note-group { margin-bottom: 24px; }
.note-group-header { align-items: baseline; flex-wrap: wrap; margin-bottom: 10px; }
.note-group-header h2 { flex: 1 1 220px; margin: 0; overflow-wrap: anywhere; font: 700 clamp(16px, 1.8vw, 21px)/1.35 Georgia, var(--display); }
.group-expand, .sticky-actions button { border: 0; padding: 3px 0; background: transparent; color: #795737; font-size: 12px; }
.group-expand:hover, .sticky-actions button:hover, .history-link:hover { text-decoration: underline; }
.sticky-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.sticky-note { position: relative; display: flex; flex-direction: column; min-width: 0; min-height: 154px; border: 1px solid #e8d9c3; border-radius: 8px 8px 13px 8px; background: #f6e9d4; box-shadow: 0 3px 8px #603a1810; overflow: hidden; }
.sticky-note[data-kind='阅读摘录'] { background: #f8eedb; }
.sticky-note[data-kind='AI 总结'] { background: #f5e8dc; }
.sticky-note::after { content: ''; position: absolute; top: 0; right: 0; width: 15px; height: 15px; background: linear-gradient(45deg, #e7d7bd 50%, #faf7f0 50%); pointer-events: none; }
.sticky-body { display: block; flex: 1; min-width: 0; padding: 14px 15px 10px; }
.sticky-body:hover h3 { color: #714e30; text-decoration: underline; }
.sticky-body h3 { margin: 0 0 5px; overflow-wrap: anywhere; font: 700 17px/1.35 var(--display); }
.sticky-kind { margin: 0 0 7px; color: #795737; font-size: 12px; font-weight: 600; }
.sticky-content { display: -webkit-box; overflow: hidden; -webkit-box-orient: vertical; -webkit-line-clamp: 3; margin: 0; color: #40352a; font-size: 13px; line-height: 1.6; white-space: pre-wrap; overflow-wrap: anywhere; }
.sticky-footer { flex-wrap: wrap; padding: 7px 15px 9px; border-top: 1px solid #88623b1c; color: #74695f; font-size: 12px; }
.sticky-actions { display: flex; gap: 10px; }
.history-link { display: inline-flex; align-items: center; gap: 5px; margin-top: 8px; color: #795737; font-size: 13px; }
.notes-empty { margin-bottom: 12px; color: var(--muted); font-size: 14px; }
@media (max-width: 820px) { .sticky-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 520px) { .sticky-grid { grid-template-columns: 1fr; } }
</style>
