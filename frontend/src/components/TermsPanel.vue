<script setup>
import { onMounted, ref, watch } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { createTerm, deleteTerm, listTerms, updateTerm } from '../api/terms'
import { formatDate } from '../format'

const props = defineProps({ paperId: String })

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const pending = ref(false)
const error = ref('')
const query = ref('')

const term = ref('')
const definition = ref('')
const creating = ref(false)

const editing = ref(null)
const editingTerm = ref('')
const editingDefinition = ref('')
const removing = ref(null)

let timer

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params = { page: page.value, pageSize: 20 }
    const keyword = query.value.trim()
    if (keyword) params.q = keyword
    const result = await listTerms(props.paperId, params)
    items.value = result.items
    total.value = result.total
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

function refreshFromFirstPage() {
  clearTimeout(timer)
  page.value = 1
  load()
}

async function create() {
  if (creating.value) return
  const termText = term.value.trim()
  const definitionText = definition.value.trim()
  if (!termText) {
    error.value = '请输入术语。'
    return
  }
  if (termText.length > 200) {
    error.value = '术语不能超过 200 字。'
    return
  }
  if (!definitionText) {
    error.value = '请输入术语定义。'
    return
  }
  if (definitionText.length > 10000) {
    error.value = '定义不能超过 10000 字。'
    return
  }
  creating.value = true
  error.value = ''
  try {
    await createTerm(props.paperId, { term: termText, definition: definitionText })
    term.value = ''
    definition.value = ''
    if (page.value > 1) page.value = 1
    else await load()
  } catch (failure) {
    error.value = failure.message
  } finally {
    creating.value = false
  }
}

function startEdit(item) {
  editing.value = item
  editingTerm.value = item.term
  editingDefinition.value = item.definition
}

function cancelEdit() {
  editing.value = null
  editingTerm.value = ''
  editingDefinition.value = ''
}

async function saveEdit() {
  if (pending.value || !editing.value) return
  const termText = editingTerm.value.trim()
  const definitionText = editingDefinition.value.trim()
  if (!termText) {
    error.value = '术语不能为空。'
    return
  }
  if (termText.length > 200) {
    error.value = '术语不能超过 200 字。'
    return
  }
  if (!definitionText) {
    error.value = '定义不能为空。'
    return
  }
  if (definitionText.length > 10000) {
    error.value = '定义不能超过 10000 字。'
    return
  }
  pending.value = true
  error.value = ''
  const item = editing.value
  try {
    const updated = await updateTerm(item.id, { term: termText, definition: definitionText })
    items.value = items.value.map((entry) => (entry.id === item.id ? updated : entry))
    cancelEdit()
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

async function remove() {
  if (pending.value || !removing.value) return
  pending.value = true
  error.value = ''
  const item = removing.value
  try {
    await deleteTerm(item.id)
    removing.value = null
    if (items.value.length === 1 && page.value > 1) page.value -= 1
    else await load()
  } catch (failure) {
    error.value = failure.message
    removing.value = null
  } finally {
    pending.value = false
  }
}

watch(query, () => {
  clearTimeout(timer)
  timer = setTimeout(refreshFromFirstPage, 250)
})
watch(page, load)
onMounted(load)
</script>

<template>
  <div class="terms">
    <div class="terms-list">
      <div class="terms-heading">
        <h3>术语库</h3>
      </div>

      <form class="search-row" role="search" @submit.prevent="refreshFromFirstPage">
        <input v-model.trim="query" type="search" placeholder="搜索术语…" aria-label="搜索术语" />
        <button class="icon-button" type="submit" aria-label="搜索"><Search /></button>
      </form>

      <form class="term-form" @submit.prevent="create">
        <label class="field">
          术语 <span class="field-hint">必填，最多 200 字</span>
          <input v-model.trim="term" maxlength="200" :readonly="creating" placeholder="如：Transformer" />
        </label>
        <label class="field">
          定义 <span class="field-hint">必填，最多 10000 字</span>
          <textarea v-model="definition" maxlength="10000" :readonly="creating" placeholder="记录术语在本文中的含义…" />
        </label>
        <button class="button primary" type="submit" :disabled="creating"><Plus /> {{ creating ? '添加中…' : '添加术语' }}</button>
      </form>

      <div v-if="loading" class="empty">正在加载术语…</div>
      <div v-else-if="error" class="error" role="alert">{{ error }} <button class="button" @click="load">重试</button></div>
      <p v-else-if="!items.length" class="empty">{{ query ? '没有匹配的术语。' : '还没有术语。' }}</p>
      <article v-for="item in items" v-else :key="item.id" class="term">
        <template v-if="editing?.id === item.id">
          <input v-model="editingTerm" class="edit-input" maxlength="200" :readonly="pending" />
          <textarea v-model="editingDefinition" class="edit-input" maxlength="10000" :readonly="pending" />
        </template>
        <template v-else>
          <h4>{{ item.term }}</h4>
          <p class="term-definition">{{ item.definition }}</p>
        </template>
        <div class="term-meta">
          <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
        </div>
        <div class="button-row">
          <template v-if="editing?.id === item.id">
            <button class="button" type="button" :disabled="pending" @click="cancelEdit">取消</button>
            <button class="button primary" type="button" :disabled="pending || !editingTerm.trim() || !editingDefinition.trim()" @click="saveEdit">保存</button>
          </template>
          <template v-else>
            <button class="button" type="button" :disabled="pending" @click="startEdit(item)">编辑</button>
            <button class="button danger" type="button" :disabled="pending" @click="removing = item">删除</button>
          </template>
        </div>
      </article>
      <el-pagination v-if="total > 20" v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" small />
    </div>

    <el-dialog :model-value="Boolean(removing)" class="paperlark-dialog" title="删除术语" width="min(420px, calc(100vw - 28px))" align-center append-to-body :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending" @update:model-value="removing = null">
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
.terms-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
.terms-heading h3 { margin: 0; font: 700 19px var(--display); }
.search-row { display: flex; align-items: center; gap: 8px; padding: 0 4px 0 12px; height: 35px; border: 1px solid var(--line); border-radius: 999px; background: #fff; margin-bottom: 11px; }
.search-row input { flex: 1; min-width: 0; border: 0; background: transparent; color: var(--ink); padding: 6px 0; outline: none; font-size: 13px; }
.search-row .icon-button { width: 28px; height: 28px; font-size: 15px; }
.term-form { display: grid; gap: 9px; padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 13px; }
.term-form .field { gap: 5px; }
.field-hint { color: var(--muted); font-size: 12px; font-weight: 400; }
.term-form textarea { min-height: 56px; }
.term-form .button { justify-self: end; }
.term { padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 11px; }
.term h4 { margin: 0 0 6px; font: 700 16px var(--display); overflow-wrap: anywhere; }
.term-definition { white-space: pre-wrap; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; margin-bottom: 8px; }
.term-meta { display: flex; align-items: center; font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.edit-input { width: 100%; margin-bottom: 7px; padding: 8px 10px; background: #fff; border: 1px solid #ded4c8; border-radius: 9px; }
textarea.edit-input { min-height: 64px; }
.term .button { font-size: 12px; min-height: 30px; padding: 4px 9px; }
</style>
