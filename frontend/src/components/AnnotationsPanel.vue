<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { createAnnotation, deleteAnnotation, listAnnotations, updateAnnotation } from '../api/annotations'
import { formatDate } from '../format'

const props = defineProps({ paperId: String, currentPage: Number, incomingSelection: Object })
const emit = defineEmits(['page', 'selection-consumed'])

const colorOptions = [
  { value: 'yellow', label: '黄色' },
  { value: 'green', label: '绿色' },
  { value: 'blue', label: '蓝色' },
  { value: 'pink', label: '粉色' },
]
const colorPalette = {
  yellow: '#f5d76e',
  green: '#a8d08d',
  blue: '#8fb6e0',
  pink: '#f2a6c0',
}

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const pending = ref(false)
const error = ref('')

const showForm = ref(false)
const formContent = ref('')
const formColor = ref('yellow')
const formQuote = ref('')
const formPageNo = ref('')
const creating = ref(false)

const editing = ref(null)
const editingContent = ref('')
const editingColor = ref('yellow')
const removing = ref(null)

const grouped = computed(() => {
  const groups = []
  const index = new Map()
  for (const item of items.value) {
    let group = index.get(item.pageNo)
    if (!group) {
      group = { pageNo: item.pageNo, items: [] }
      index.set(item.pageNo, group)
      groups.push(group)
    }
    group.items.push(item)
  }
  return groups
})

function colorLabel(value) {
  return colorOptions.find((option) => option.value === value)?.label || '无'
}

function colorCss(value) {
  return colorPalette[value] || '#e0d1bf'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await listAnnotations(props.paperId, { page: page.value, pageSize: 100 })
    items.value = [...result.items].sort((a, b) => a.pageNo - b.pageNo || a.createdAt.localeCompare(b.createdAt))
    total.value = result.total
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

function openForm() {
  formContent.value = ''
  formColor.value = 'yellow'
  formQuote.value = ''
  formPageNo.value = props.currentPage ? String(props.currentPage) : ''
  showForm.value = true
}

async function create() {
  if (creating.value) return
  const content = formContent.value.trim()
  if (!content) {
    error.value = '请输入批注内容。'
    return
  }
  if (content.length > 10000) {
    error.value = '批注内容不能超过 10000 字。'
    return
  }
  const pageNumber = Number(formPageNo.value)
  if (!Number.isInteger(pageNumber) || pageNumber < 1) {
    error.value = '页码需为正整数。'
    return
  }
  creating.value = true
  error.value = ''
  const data = { pageNo: pageNumber, content, color: formColor.value || null }
  const quote = formQuote.value.trim()
  if (quote) data.quote = quote
  try {
    await createAnnotation(props.paperId, data)
    showForm.value = false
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
  editingContent.value = item.content
  editingColor.value = item.color || 'yellow'
}

function cancelEdit() {
  editing.value = null
  editingContent.value = ''
}

async function saveEdit() {
  if (pending.value || !editing.value) return
  const content = editingContent.value.trim()
  if (!content) {
    error.value = '批注内容不能为空。'
    return
  }
  if (content.length > 10000) {
    error.value = '批注内容不能超过 10000 字。'
    return
  }
  pending.value = true
  error.value = ''
  const annotation = editing.value
  try {
    const updated = await updateAnnotation(annotation.id, { content, color: editingColor.value || null })
    items.value = items.value.map((item) => (item.id === annotation.id ? updated : item))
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
  const annotation = removing.value
  try {
    await deleteAnnotation(annotation.id)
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

watch(() => props.incomingSelection, (selection) => {
  if (!selection) return
  formContent.value = ''
  formColor.value = 'yellow'
  formQuote.value = selection.quote || ''
  formPageNo.value = String(selection.pageNo || '')
  showForm.value = true
  emit('selection-consumed')
}, { immediate: true })

watch(page, load)
onMounted(load)
</script>

<template>
  <div class="annotations">
    <div class="annotations-list">
      <div class="annotations-heading">
        <h3>批注</h3>
        <button class="button" @click="openForm"><Plus /> 新建批注</button>
      </div>

      <form v-if="showForm" class="annotation-form" @submit.prevent="create">
        <label class="field">
          页码 <span class="field-hint">必填，从 1 开始</span>
          <input v-model="formPageNo" type="number" min="1" step="1" :readonly="creating" placeholder="如 3" />
        </label>
        <label class="field">
          原文引用 <span class="field-hint">选填</span>
          <textarea v-model="formQuote" maxlength="4000" :readonly="creating" placeholder="选中文本后点击「添加批注」会自动带入" />
        </label>
        <label class="field">
          批注内容 <span class="field-hint">必填，最多 10000 字</span>
          <textarea v-model="formContent" maxlength="10000" :readonly="creating" placeholder="写下你的批注…" />
        </label>
        <label class="field">
          颜色
          <select v-model="formColor" :disabled="creating">
            <option v-for="option in colorOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
        <div class="button-row">
          <button class="button" type="button" :disabled="creating" @click="showForm = false">取消</button>
          <button class="button primary" type="submit" :disabled="creating">{{ creating ? '添加中…' : '添加批注' }}</button>
        </div>
      </form>

      <div v-if="loading" class="empty">正在加载批注…</div>
      <div v-else-if="error" class="error" role="alert">{{ error }} <button class="button" @click="load">重试</button></div>
      <p v-else-if="!items.length" class="empty">还没有批注。</p>
      <template v-else>
        <section v-for="group in grouped" :key="group.pageNo" class="annotation-group">
          <div class="annotation-page">
            <button class="page-link" type="button" @click="emit('page', { pageNo: group.pageNo })">第 {{ group.pageNo }} 页</button>
          </div>
          <article v-for="item in group.items" :key="item.id" class="annotation">
            <blockquote v-if="item.quote" class="annotation-quote">{{ item.quote }}</blockquote>
            <textarea v-if="editing?.id === item.id" v-model="editingContent" class="edit-input" maxlength="10000" :readonly="pending" />
            <p v-else class="annotation-content">{{ item.content }}</p>
            <div class="annotation-meta">
              <select v-if="editing?.id === item.id" v-model="editingColor" class="color-select" :disabled="pending">
                <option v-for="option in colorOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
              <span v-else class="color-dot" :style="{ background: colorCss(item.color) }" aria-hidden="true"></span>
              <span v-if="editing?.id !== item.id" class="color-name">{{ colorLabel(item.color) }}</span>
              <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
            </div>
            <div class="button-row">
              <template v-if="editing?.id === item.id">
                <button class="button" type="button" :disabled="pending" @click="cancelEdit">取消</button>
                <button class="button primary" type="button" :disabled="pending || !editingContent.trim()" @click="saveEdit">保存</button>
              </template>
              <template v-else>
                <button class="button" type="button" :disabled="pending" @click="startEdit(item)">编辑</button>
                <button class="button danger" type="button" :disabled="pending" @click="removing = item">删除</button>
              </template>
            </div>
          </article>
        </section>
      </template>
      <el-pagination v-if="total > 100" v-model:current-page="page" :page-size="100" :total="total" layout="prev, pager, next" small />
    </div>

    <el-dialog :model-value="Boolean(removing)" class="paperlark-dialog" title="删除批注" width="min(420px, calc(100vw - 28px))" align-center append-to-body :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending" @update:model-value="removing = null">
      <p class="muted">删除这条批注？</p>
      <template #footer>
        <button class="button" type="button" :disabled="pending" @click="removing = null">取消</button>
        <button class="button danger" type="button" :disabled="pending" @click="remove">确认删除</button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.annotations { display: flex; flex-direction: column; min-height: 0; height: 100%; overflow: hidden; }
.annotations-list { flex: 1; min-height: 0; overflow: auto; padding: 14px; }
.annotations-heading { display: flex; justify-content: space-between; gap: 10px; align-items: center; margin-bottom: 12px; }
.annotations-heading h3 { margin: 0; font: 700 19px var(--display); }
.annotation-form { display: grid; gap: 9px; padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 13px; }
.annotation-form .field { gap: 5px; }
.field-hint { color: var(--muted); font-size: 12px; font-weight: 400; }
.annotation-form textarea { min-height: 60px; }
.annotation-form .button-row { justify-content: flex-end; }
.annotation-group { margin-bottom: 13px; }
.annotation-page { margin-bottom: 6px; }
.page-link { padding: 0; border: 0; background: none; color: var(--accent); text-decoration: underline; font-size: 13px; font-weight: 600; }
.annotation { padding: 11px 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 9px; border-left: 4px solid #e0d1bf; }
.annotation[data-color='yellow'] { border-left-color: #f5d76e; }
.annotation[data-color='green'] { border-left-color: #a8d08d; }
.annotation[data-color='blue'] { border-left-color: #8fb6e0; }
.annotation[data-color='pink'] { border-left-color: #f2a6c0; }
.annotation-quote { margin: 0 0 8px; padding: 7px 11px; border-left: 2px solid var(--line); color: var(--muted); font-size: 13px; max-height: 96px; overflow: auto; }
.annotation-content { white-space: pre-wrap; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; margin-bottom: 8px; }
.edit-input { width: 100%; min-height: 76px; margin-bottom: 8px; padding: 8px 10px; background: #fff; border: 1px solid #ded4c8; border-radius: 9px; }
.annotation-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 9px; font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.color-dot { width: 12px; height: 12px; border-radius: 50%; border: 1px solid #d8c9b7; }
.color-select { padding: 3px 6px; border: 1px solid #e0d1bf; border-radius: 7px; background: #fff; color: #5c432c; font-size: 12px; }
.annotation .button { font-size: 12px; min-height: 30px; padding: 4px 9px; }
</style>
