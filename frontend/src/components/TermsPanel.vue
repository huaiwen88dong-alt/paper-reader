<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Collection, Plus, Search } from '@element-plus/icons-vue'
import { createTerm, deleteTerm, listTerms, updateTerm } from '../api/terms'
import { formatDate } from '../format'

const props = defineProps({ paperId: String, incomingSelection: Object })
const emit = defineEmits(['selection-consumed'])

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const pending = ref(false)
const error = ref('')
const query = ref('')
const listArea = ref(null)
const termInput = ref(null)
const definitionInput = ref(null)
const draft = ref(null)
const saveError = ref('')
const removing = ref(null)
let timer
let requestNumber = 0

async function load() {
  const current = ++requestNumber
  loading.value = true
  error.value = ''
  try {
    const params = { page: page.value, pageSize: 20 }
    if (query.value) params.q = query.value
    const result = await listTerms(props.paperId, params)
    if (current !== requestNumber) return
    items.value = result.items
    total.value = result.total
    if (listArea.value) listArea.value.scrollTop = 0
  } catch (failure) {
    if (current === requestNumber) error.value = failure.message
  } finally {
    if (current === requestNumber) loading.value = false
  }
}

function refreshFromFirstPage() {
  clearTimeout(timer)
  if (page.value === 1) load()
  else page.value = 1
}

async function openEditor(item) {
  saveError.value = ''
  draft.value = { id: item.id, term: item.term, definition: item.definition }
  await nextTick()
  if (item.term && !item.definition) definitionInput.value.focus({ preventScroll: true })
  else termInput.value.focus({ preventScroll: true })
}

function addTerm() {
  openEditor({ term: '', definition: '' })
}

watch(() => props.incomingSelection, (selection) => {
  if (!selection) return
  if (draft.value && (draft.value.id || draft.value.term || draft.value.definition)) {
    ElMessage.info('已保留当前术语草稿。请先保存或取消，再添加新术语。')
  } else if (selection.excerpt.length > 200) {
    openEditor({ term: '', definition: selection.excerpt })
    ElMessage.info('选区超过 200 字，已放入定义栏。')
  } else {
    openEditor({ term: selection.excerpt, definition: '' })
  }
  emit('selection-consumed')
}, { immediate: true })

async function save() {
  if (pending.value) return
  const term = draft.value.term.trim()
  const definition = draft.value.definition.trim()
  if (!term || !definition) return
  pending.value = true
  saveError.value = ''
  try {
    if (draft.value.id) {
      await updateTerm(draft.value.id, { term, definition })
      await load()
    } else {
      await createTerm(props.paperId, { term, definition })
      if (query.value) query.value = ''
      else refreshFromFirstPage()
    }
    draft.value = null
  } catch (failure) {
    saveError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function remove() {
  if (pending.value || !removing.value) return
  pending.value = true
  try {
    await deleteTerm(removing.value.id)
    if (items.value.length === 1 && page.value > 1) page.value -= 1
    else await load()
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    removing.value = null
    pending.value = false
  }
}

watch(query, () => {
  requestNumber += 1
  clearTimeout(timer)
  timer = setTimeout(refreshFromFirstPage, 250)
})
watch(page, load)
onMounted(load)
onBeforeUnmount(() => {
  requestNumber += 1
  clearTimeout(timer)
})
</script>

<template>
  <div class="terms">
    <div v-show="!draft" ref="listArea" class="terms-list">
      <div class="terms-heading">
        <h3>术语库</h3>
        <button class="button primary" type="button" @click="addTerm">
          <Plus /> 添加术语
        </button>
      </div>

      <form v-show="total || query" class="search-row" role="search" @submit.prevent="refreshFromFirstPage">
        <input v-model.trim="query" type="search" placeholder="搜索术语…" aria-label="搜索术语" />
        <button class="icon-button" type="submit" aria-label="搜索">
          <Search />
        </button>
      </form>

      <div v-if="loading" class="empty">正在加载术语…</div>
      <div v-else-if="error" class="error" role="alert">
        {{ error }}
        <button class="button" @click="load">重试</button>
      </div>
      <div v-else-if="!items.length" class="record-empty">
        <Collection aria-hidden="true" />
        <strong>{{ query ? '没有匹配的术语' : '还没有术语' }}</strong>
        <p>{{ query ? '换个词试试。' : '在 PDF 中选中一个词，记下它在本文中的含义。' }}</p>
      </div>
      <article v-for="item in items" v-else :key="item.id" class="term">
        <h4>{{ item.term }}</h4>
        <p class="term-definition">{{ item.definition }}</p>
        <div class="term-meta">
          <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
          <button class="button" type="button" :disabled="pending" @click="openEditor(item)">编辑</button>
          <button class="button danger" type="button" :disabled="pending" @click="removing = item">删除</button>
        </div>
      </article>
      <el-pagination v-if="total > 20" v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" small />
    </div>

    <form v-if="draft" class="term-form" @submit.prevent="save">
      <h3>{{ draft.id ? '编辑术语' : '添加术语' }}</h3>
      <div class="editor-fields">
        <label class="field">
          术语
          <input ref="termInput" v-model="draft.term" required maxlength="200" :readonly="pending" placeholder="如 Transformer" />
        </label>
        <label class="field definition-field">
          定义
          <textarea ref="definitionInput" v-model="draft.definition" required maxlength="10000" :readonly="pending" placeholder="记录这个词在本文中的含义…" />
        </label>
      </div>
      <p v-if="saveError" class="error" role="alert">{{ saveError }}</p>
      <div class="button-row">
        <button class="button" type="button" :disabled="pending" @click="draft = null">取消</button>
        <button class="button primary" type="submit" :disabled="pending || !draft.term.trim() || !draft.definition.trim()">
          {{ pending ? '保存中…' : '保存术语' }}
        </button>
      </div>
    </form>

    <el-dialog
      :model-value="Boolean(removing)" class="paperlark-dialog" title="删除术语"
      width="min(420px, calc(100vw - 28px))" align-center append-to-body
      :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending"
      @update:model-value="removing = null"
    >
      <p class="muted">删除术语「{{ removing?.term }}」？</p>
      <template #footer>
        <button class="button" type="button" :disabled="pending" @click="removing = null">取消</button>
        <button class="button danger" type="button" :disabled="pending" @click="remove">确认删除</button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.terms { display: flex; flex-direction: column; min-height: 0; height: 100%; overflow: hidden; }
.terms-list { flex: 1; min-height: 0; overflow: auto; padding: 14px; }
.terms-heading { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 12px; }
h3 { margin: 0; font: 700 19px var(--display); }
.search-row { display: flex; align-items: center; gap: 8px; padding: 0 4px 0 12px; height: 35px; border: 1px solid var(--line); border-radius: 999px; background: #fff; margin-bottom: 11px; }
.search-row:focus-within { border-color: #b28c67; box-shadow: 0 0 0 3px #a47b591b; }
.search-row input { flex: 1; min-width: 0; border: 0; background: transparent; color: var(--ink); padding: 6px 0; outline: none; font-size: 13px; }
.search-row .icon-button { width: 28px; height: 28px; font-size: 15px; }
.term-form, .editor-fields { display: flex; flex: 1; flex-direction: column; min-height: 0; gap: 12px; }
.term-form { padding: 14px; }
.editor-fields { overflow: auto; padding: 2px; }
.definition-field { display: flex; flex: 1; flex-direction: column; }
.term-form textarea { flex: 1; min-height: 90px; resize: none; line-height: 1.65; }
.term-form .button-row { justify-content: flex-end; gap: 8px; }
.term-form .button { padding: 6px 13px; min-height: 33px; font-size: 13px; border-radius: 999px; }
.term { padding: 12px; margin-bottom: 10px; border: 1px solid var(--line); border-radius: 11px; }
.term h4 { margin: 0 0 6px; font: 700 16px/1.4 Georgia, var(--display); overflow-wrap: anywhere; }
.term-definition { white-space: pre-wrap; font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; margin-bottom: 9px; }
.term-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; font-size: 12px; color: var(--muted); }
.term-meta time { margin-right: auto; }
.term .button { font-size: 12px; min-height: 28px; padding: 4px 8px; }
</style>
