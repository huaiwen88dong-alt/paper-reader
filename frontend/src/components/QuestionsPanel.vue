<script setup>
import { onMounted, ref, watch } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { createQuestion, deleteQuestion, listQuestions, updateQuestion } from '../api/questions'
import { formatDate } from '../format'

const props = defineProps({ paperId: String })
const emit = defineEmits(['page'])

const statusOptions = [
  { value: 'OPEN', label: '待解决' },
  { value: 'LEARNING', label: '学习中' },
  { value: 'RESOLVED', label: '已解决' },
]
const pageSize = 20

const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const pending = ref(false)
const error = ref('')
const content = ref('')
const pageNo = ref('')
const creating = ref(false)
const removing = ref(null)
const editing = ref(null)
const editingContent = ref('')

function statusLabel(status) {
  return statusOptions.find((option) => option.value === status)?.label || status
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await listQuestions(props.paperId, { page: page.value, pageSize })
    items.value = result.items
    total.value = result.total
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

async function create() {
  if (creating.value) return
  const text = content.value.trim()
  if (!text) {
    error.value = '请输入问题内容。'
    return
  }
  if (text.length > 4000) {
    error.value = '问题内容不能超过 4000 字。'
    return
  }
  const pageNumber = Number(pageNo.value)
  if (pageNo.value && (!Number.isInteger(pageNumber) || pageNumber < 1)) {
    error.value = '页码需为正整数。'
    return
  }
  creating.value = true
  error.value = ''
  const data = { content: text }
  if (pageNo.value) data.pageNo = pageNumber
  try {
    await createQuestion(props.paperId, data)
    content.value = ''
    pageNo.value = ''
    if (page.value > 1) page.value = 1
    else await load()
  } catch (failure) {
    error.value = failure.message
  } finally {
    creating.value = false
  }
}

async function changeStatus(question, status) {
  if (pending.value) return
  pending.value = true
  error.value = ''
  try {
    const updated = await updateQuestion(question.id, { status })
    items.value = items.value.map((item) => (item.id === question.id ? updated : item))
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

function startEdit(question) {
  editing.value = question
  editingContent.value = question.content
}

function cancelEdit() {
  editing.value = null
  editingContent.value = ''
}

async function saveEdit() {
  if (pending.value || !editing.value) return
  const text = editingContent.value.trim()
  if (!text) {
    error.value = '问题内容不能为空。'
    return
  }
  if (text.length > 4000) {
    error.value = '问题内容不能超过 4000 字。'
    return
  }
  pending.value = true
  error.value = ''
  const question = editing.value
  try {
    const updated = await updateQuestion(question.id, { content: text })
    items.value = items.value.map((item) => (item.id === question.id ? updated : item))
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
  const question = removing.value
  try {
    await deleteQuestion(question.id)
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

watch(page, load)
onMounted(load)
</script>

<template>
  <div class="questions">
    <div class="questions-list">
      <div class="questions-heading">
        <h3>待解决问题</h3>
      </div>

      <form class="question-form" @submit.prevent="create">
        <label class="field">
          问题内容 <span class="field-hint">必填，最多 4000 字</span>
          <textarea v-model="content" maxlength="4000" :readonly="creating" placeholder="记录阅读中尚未理解的问题…" />
        </label>
        <label class="field page-field">
          关联页码 <span class="field-hint">选填</span>
          <input v-model="pageNo" type="number" min="1" step="1" :readonly="creating" placeholder="如 3" />
        </label>
        <button class="button primary" type="submit" :disabled="creating">{{ creating ? '添加中…' : '添加问题' }}</button>
      </form>

      <div v-if="loading" class="empty">正在加载问题…</div>
      <div v-else-if="error" class="error" role="alert">{{ error }} <button class="button" @click="load">重试</button></div>
      <p v-else-if="!items.length" class="empty">还没有待解决问题。</p>
      <article v-for="item in items" v-else :key="item.id" class="question">
        <div class="question-meta">
          <select
            class="status-select" :value="item.status" :disabled="pending"
            :aria-label="'切换问题状态，当前' + statusLabel(item.status)"
            @change="changeStatus(item, $event.target.value)"
          >
            <option v-for="option in statusOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
          <button v-if="item.pageNo" class="page-link" type="button" @click="emit('page', { pageNo: item.pageNo })">第 {{ item.pageNo }} 页</button>
          <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
        </div>
        <textarea v-if="editing?.id === item.id" v-model="editingContent" class="edit-input" maxlength="4000" :readonly="pending" />
        <p v-else class="question-content">{{ item.content }}</p>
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
      <el-pagination v-if="total > pageSize" v-model:current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next" small />
    </div>

    <el-dialog :model-value="Boolean(removing)" class="paperlark-dialog" title="删除问题" width="min(420px, calc(100vw - 28px))" align-center append-to-body :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending" @update:model-value="removing = null">
      <p class="muted">删除这条待解决问题？</p>
      <template #footer>
        <button class="button" type="button" :disabled="pending" @click="removing = null">取消</button>
        <button class="button danger" type="button" :disabled="pending" @click="remove">确认删除</button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.questions { display: flex; flex-direction: column; min-height: 0; height: 100%; overflow: hidden; }
.questions-list { flex: 1; min-height: 0; overflow: auto; padding: 14px; }
.questions-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.questions-heading h3 { margin: 0; font: 700 19px var(--display); }
.question-form { display: grid; gap: 9px; padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 13px; }
.question-form .field { gap: 5px; }
.field-hint { color: var(--muted); font-size: 12px; font-weight: 400; }
.question-form textarea { min-height: 64px; }
.question-form .button { justify-self: end; }
.page-field { max-width: 180px; }
.question { padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 11px; }
.question-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 9px; font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.status-select { padding: 3px 6px; border: 1px solid #e0d1bf; border-radius: 7px; background: #fff; color: #5c432c; font-size: 12px; }
.page-link { padding: 0; border: 0; background: none; color: var(--accent); text-decoration: underline; font-size: 12px; }
.question-content { white-space: pre-wrap; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; margin-bottom: 9px; }
.edit-input { width: 100%; min-height: 84px; margin-bottom: 9px; padding: 8px 10px; background: #fff; border: 1px solid #ded4c8; border-radius: 9px; }
.question .button { font-size: 12px; min-height: 30px; padding: 4px 9px; }
</style>
