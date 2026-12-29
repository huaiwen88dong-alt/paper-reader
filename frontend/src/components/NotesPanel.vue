<script setup>
import { nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Notebook } from '@element-plus/icons-vue'
import { deleteNote, listPaperNotes, noteKind, withLocation } from '../api/notes'
import { formatDate } from '../format'
import NoteEditor from './NoteEditor.vue'

const props = defineProps({ paperId: String, currentPage: Number, readOnly: Boolean, incomingDraft: Object })
const emit = defineEmits(['page', 'draft-consumed'])
const items = ref([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const pending = ref(false)
const editor = ref(null)
const draft = ref(null)
const newButton = ref(null)
const removing = ref(null)
const error = ref('')
let editorTrigger

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await listPaperNotes(props.paperId, { page: page.value })
    items.value = result.items.map(withLocation)
    total.value = result.total
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

function edit(note, trigger) {
  editorTrigger = trigger
  draft.value = note || { paperId: props.paperId, pageNo: props.currentPage || null }
}

async function closeEditor() {
  draft.value = null
  const trigger = editorTrigger
  editorTrigger = null
  await nextTick()
  const focusTarget = trigger?.isConnected ? trigger : newButton.value
  focusTarget?.focus({ preventScroll: true })
}

function refreshAfterSave(_note, savedDraft) {
  if (!savedDraft.id && page.value > 1) page.value = 1
  else load()
}

watch(() => props.incomingDraft, (incoming) => {
  if (!incoming || props.readOnly) return
  if (editor.value?.hasChanges()) {
    ElMessage.info('当前笔记尚未保存，已保留你的内容。')
    emit('draft-consumed')
    return
  }
  editorTrigger = null
  draft.value = { ...incoming, paperId: props.paperId }
  emit('draft-consumed')
}, { immediate: true })

async function remove() {
  pending.value = true
  error.value = ''
  try {
    await deleteNote(removing.value)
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

function refreshNotes() {
  if (page.value === 1) load()
  else page.value = 1
}

defineExpose({ refreshNotes })
watch(page, load)
onMounted(load)
</script>

<template>
  <div class="notes">
    <div v-show="!draft" class="notes-list">
      <div class="notes-heading">
        <h3>{{ readOnly ? '我的笔记' : '本篇摘记' }}</h3>
        <button v-if="!readOnly" ref="newButton" class="button primary" @click="edit(null, $event.currentTarget)"><Plus /> 新建笔记</button>
      </div>
      <div v-if="loading" class="empty">正在加载笔记…</div>
      <div v-else-if="error" class="error" role="alert">{{ error }} <button class="button" @click="load">重试</button></div>
      <p v-else-if="readOnly && !items.length" class="empty">还没有笔记。</p>
      <div v-else-if="!items.length" class="record-empty">
        <Notebook aria-hidden="true" />
        <strong>还没有摘记</strong>
        <p>选中原文添加摘录，或把 AI 回答存为笔记。</p>
      </div>
      <article v-for="item in items" v-else :key="item.id" class="note">
        <h4 v-if="item.title">{{ item.title }}</h4>
        <p>{{ item.content }}</p>
        <div class="muted note-meta">
          <span v-if="item.pageNo && readOnly">第 {{ item.pageNo }} 页</span>
          <button v-else-if="item.pageNo" class="page-link" @click="$emit('page', { pageNo: item.pageNo, ...item.location })">第 {{ item.pageNo }} 页</button>
          <span>{{ noteKind(item, item.location) }}</span>
          <time :datetime="item.updatedAt">{{ formatDate(item.updatedAt) }}</time>
        </div>
        <div v-if="!readOnly" class="button-row">
          <button class="button" @click="edit(item, $event.currentTarget)">编辑</button>
          <button class="button danger" @click="removing = item">删除</button>
        </div>
      </article>
      <el-pagination v-if="total > 20" v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" small />
    </div>

    <NoteEditor v-if="draft" ref="editor" inline :draft="draft" @close="closeEditor" @saved="refreshAfterSave" />

    <el-dialog :model-value="Boolean(removing)" class="paperlark-dialog" title="删除笔记" width="min(420px, calc(100vw - 28px))" align-center append-to-body :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending" @update:model-value="removing = null">
      <p class="muted">删除这条私人笔记？</p>
      <template #footer>
        <button class="button" type="button" :disabled="pending" @click="removing = null">取消</button>
        <button class="button danger" type="button" :disabled="pending" @click="remove">确认删除</button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.notes { display: flex; flex-direction: column; min-height: 0; height: 100%; overflow: hidden; }
.notes-list { flex: 1; min-height: 0; overflow: auto; padding: 14px; }
.notes-heading { display: flex; justify-content: space-between; gap: 10px; align-items: center; margin-bottom: 12px; }
.notes-heading h3 { margin: 0; font: 700 19px var(--display); }
.note { padding: 12px; border: 1px solid #ecdfd0; background: #fbf5ec; border-radius: 11px; margin-bottom: 11px; }
.note h4 { margin: 0 0 6px; }
.note p { white-space: pre-wrap; font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; margin-bottom: 9px; }
.note-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 9px; font-size: 12px; margin-bottom: 9px; }
.page-link { padding: 0; border: 0; background: none; color: var(--accent); text-decoration: underline; }
.note .button { font-size: 12px; min-height: 30px; padding: 4px 9px; }
</style>
