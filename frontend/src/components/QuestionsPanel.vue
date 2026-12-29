<script setup>
import { nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, ChatLineSquare } from '@element-plus/icons-vue'
import { createQuestion, deleteQuestion, listQuestions, updateQuestion } from '../api/questions'
import { formatDate } from '../format'

const props = defineProps({
  paperId: String,
  pageCount: Number,
  currentPage: Number,
  incomingSelection: Object,
})
const emit = defineEmits(['page', 'selection-consumed'])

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
const draft = ref(null)
const questionInput = ref(null)
const listArea = ref(null)
const saveError = ref('')
const removing = ref(null)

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
    if (listArea.value) listArea.value.scrollTop = 0
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

async function openEditor(question) {
  saveError.value = ''
  draft.value = { id: question.id, content: question.content, pageNo: question.pageNo, originalPage: question.pageNo }
  await nextTick()
  questionInput.value.focus({ preventScroll: true })
}

function addQuestion() {
  openEditor({ content: '', pageNo: props.currentPage || '' })
}

watch(() => props.incomingSelection, (selection) => {
  if (!selection) return
  if (draft.value && (draft.value.id || draft.value.content)) {
    ElMessage.info('已保留当前问题草稿。请先保存或取消，再记录新问题。')
  } else {
    openEditor({ content: selection.excerpt, pageNo: selection.pageNo })
  }
  emit('selection-consumed')
}, { immediate: true })

async function save() {
  if (pending.value) return
  const content = draft.value.content.trim()
  if (!content || content.length > 4000) return
  const data = { content }
  if (draft.value.pageNo) data.pageNo = Number(draft.value.pageNo)
  pending.value = true
  saveError.value = ''
  try {
    if (draft.value.id) {
      const updated = await updateQuestion(draft.value.id, data)
      items.value = items.value.map((item) => item.id === updated.id ? updated : item)
    } else {
      await createQuestion(props.paperId, data)
      if (page.value > 1) page.value = 1
      else await load()
    }
    draft.value = null
  } catch (failure) {
    saveError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function changeStatus(question, event) {
  const status = event.target.value
  if (pending.value) return
  pending.value = true
  error.value = ''
  try {
    const updated = await updateQuestion(question.id, { status })
    items.value = items.value.map((item) => (item.id === question.id ? updated : item))
  } catch (failure) {
    event.target.value = question.status
    ElMessage.error(failure.message)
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
    <div v-show="!draft" ref="listArea" class="questions-list">
      <div class="questions-heading">
        <h3>问题清单</h3>
        <button class="button primary" type="button" :disabled="pending" @click="addQuestion">
          <Plus /> 添加问题
        </button>
      </div>
      <div v-if="loading" class="empty">正在加载问题…</div>
      <div v-else-if="error" class="error" role="alert">
        {{ error }}
        <button class="button" @click="load">重试</button>
      </div>
      <div v-else-if="!items.length" class="record-empty">
        <ChatLineSquare aria-hidden="true" />
        <strong>还没有问题</strong>
        <p>记下阅读时的疑问，回头可以按页码查阅原文。</p>
      </div>
      <article v-for="item in items" v-else :key="item.id" class="question">
        <div class="question-meta">
          <select
            class="status-select" :value="item.status" :disabled="pending"
            :aria-label="'切换问题状态，当前' + statusLabel(item.status)"
            @change="changeStatus(item, $event)"
          >
            <option v-for="option in statusOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
          <button v-if="item.pageNo" class="page-link" type="button" @click="emit('page', { pageNo: item.pageNo })">第 {{ item.pageNo }} 页</button>
          <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
        </div>
        <p class="question-content">{{ item.content }}</p>
        <div class="button-row">
          <button class="button" type="button" :disabled="pending" @click="openEditor(item)">编辑</button>
          <button class="button danger" type="button" :disabled="pending" @click="removing = item">删除</button>
        </div>
      </article>
      <el-pagination v-if="total > pageSize" v-model:current-page="page" :page-size="pageSize" :total="total" layout="prev, pager, next" small />
    </div>

    <form v-if="draft" class="question-form" @submit.prevent="save">
      <h3>{{ draft.id ? '编辑问题' : '添加问题' }}</h3>
      <div class="editor-fields">
        <label class="field question-field">
          问题内容
          <textarea ref="questionInput" v-model="draft.content" required maxlength="4000" :readonly="pending" placeholder="记录阅读中尚未理解的问题…" />
        </label>
        <label class="field page-field">
          关联页码
          <input v-model="draft.pageNo" type="number" min="1" :max="pageCount || undefined" step="1" :readonly="pending" :required="Boolean(draft.id && draft.originalPage)" placeholder="选填" />
        </label>
      </div>
      <p v-if="draft.content.length > 4000" class="error">选区超过 4000 字，请缩短后保存。</p>
      <p v-if="saveError" class="error" role="alert">{{ saveError }}</p>
      <div class="button-row">
        <button class="button" type="button" :disabled="pending" @click="draft = null">取消</button>
        <button class="button primary" type="submit" :disabled="pending || !draft.content.trim() || draft.content.length > 4000">
          {{ pending ? '保存中…' : '保存问题' }}
        </button>
      </div>
    </form>

    <el-dialog
      :model-value="Boolean(removing)" class="paperlark-dialog" title="删除问题"
      width="min(420px, calc(100vw - 28px))" align-center append-to-body
      :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending"
      @update:model-value="removing = null"
    >
      <p class="muted">删除这条问题？</p>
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
h3 { margin: 0; font: 700 19px var(--display); }
.question-form, .editor-fields { display: flex; flex: 1; flex-direction: column; min-height: 0; gap: 12px; }
.question-form { padding: 14px; }
.editor-fields { overflow: auto; padding: 2px; }
.question-field { display: flex; flex: 1; flex-direction: column; }
.question-form textarea { flex: 1; min-height: 80px; resize: none; line-height: 1.65; }
.question-form .field :is(input, textarea) { font-weight: 400; }
.question-form .button-row, .question .button-row { justify-content: flex-end; gap: 8px; }
.question-form .button, .questions-heading .button { padding: 6px 13px; min-height: 33px; font-size: 13px; border-radius: 999px; }
.page-field { display: flex; align-items: center; justify-content: space-between; }
.page-field input { width: 90px; }
.question { padding: 12px; margin-bottom: 10px; border: 1px solid var(--line); border-radius: 11px; }
.record-empty { padding: 32px 10px; color: var(--muted); text-align: center; font-size: 13px; line-height: 1.6; }
.record-empty svg { font-size: 22px; color: var(--accent); }
.record-empty strong { display: block; color: var(--ink); margin: 8px 0 4px; }
.question-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 9px; font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.status-select { padding: 3px 6px; border: 1px solid #e0d1bf; border-radius: 7px; background: #fff; color: #5c432c; font-size: 12px; }
.page-link { padding: 0; border: 0; background: none; color: var(--accent); text-decoration: underline; font-size: 12px; }
.question-content { white-space: pre-wrap; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; margin-bottom: 9px; }
.question .button { font-size: 12px; min-height: 30px; padding: 4px 9px; }
</style>
