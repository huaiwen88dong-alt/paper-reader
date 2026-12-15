<script setup>
import { computed, onBeforeUnmount, reactive, ref, useId, watch } from 'vue'
import { Close, Document, UploadFilled } from '@element-plus/icons-vue'
import { updatePaper, uploadPaper } from '../api/papers'

const props = defineProps({ open: Boolean, paper: Object })
const emit = defineEmits(['update:open', 'saved'])
const formId = useId()
const form = reactive({ title: '', authors: '', abstractText: '', keywords: '', file: null })
const filePicker = ref(null)
const pending = ref(false)
const dragging = ref(false)
const error = ref('')
const fileError = ref('')
const metadataStatus = ref('')
const manualFields = new Set()
const automaticFields = new Map()
const maxFileSize = 20 * 1024 * 1024
let extraction

const submitLabel = computed(() => {
  if (pending.value) return '提交中…'
  return props.paper ? '保存' : '添加到论文库'
})

const fileSize = computed(() => {
  const size = form.file?.size || 0
  if (size >= 1024 * 1024) return (size / (1024 * 1024)).toFixed(1) + ' MB'
  return Math.max(1, Math.round(size / 1024)) + ' KB'
})

function stopExtraction() {
  extraction?.abort()
  extraction = null
  metadataStatus.value = ''
}

function clearAutomaticFields() {
  for (const [field, value] of automaticFields) {
    if (!manualFields.has(field) && form[field] === value) form[field] = ''
  }
  automaticFields.clear()
}

watch(() => props.open, (open) => {
  stopExtraction()
  dragging.value = false
  if (!open) return
  form.title = props.paper?.title || ''
  form.authors = props.paper?.authors || ''
  form.abstractText = props.paper?.abstractText || ''
  form.keywords = props.paper?.keywords || ''
  form.file = null
  error.value = ''
  fileError.value = ''
  manualFields.clear()
  automaticFields.clear()
})
onBeforeUnmount(stopExtraction)

async function selectFile(files) {
  if (!files.length || pending.value) return
  if (files.length > 1) {
    fileError.value = '每次选择一篇 PDF。'
    return
  }
  const file = files[0]
  if (!/\.pdf$/i.test(file.name) || !file.size || file.size > maxFileSize) {
    fileError.value = '请选择 20 MB 以内的有效 PDF 文件。'
    return
  }

  stopExtraction()
  clearAutomaticFields()
  manualFields.clear()
  form.file = file
  fileError.value = ''
  error.value = ''
  const controller = new AbortController()
  extraction = controller
  metadataStatus.value = '正在读取论文信息…'
  try {
    const { extractPaperMetadata } = await import('../paperMetadata')
    const fields = await extractPaperMetadata(file, controller.signal)
    if (extraction !== controller) return
    for (const [field, value] of Object.entries(fields)) {
      if (!value || form[field] || manualFields.has(field)) continue
      form[field] = value
      automaticFields.set(field, value)
    }
    metadataStatus.value = automaticFields.size
      ? '已填入可读取的信息，可在下方核对和修改。'
      : '这份 PDF 暂无可填入的信息，请手动填写。'
  } catch {
    if (extraction === controller) metadataStatus.value = '暂时无法从 PDF 读取信息，请手动填写。'
  } finally {
    if (extraction === controller) extraction = null
  }
}

function pickFile(event) {
  selectFile(event.target.files)
  event.target.value = ''
}

function dropFile(event) {
  dragging.value = false
  selectFile(event.dataTransfer.files)
}

function removeFile() {
  stopExtraction()
  clearAutomaticFields()
  form.file = null
  fileError.value = ''
  error.value = ''
}

async function submit() {
  if (pending.value) return
  error.value = ''
  if (!form.title) {
    error.value = '请输入论文标题。'
    return
  }
  if (!props.paper && !form.file) {
    fileError.value = '请选择一份 PDF。'
    return
  }

  stopExtraction()
  pending.value = true
  try {
    const { title, authors, abstractText, keywords } = form
    let paper
    if (props.paper) {
      // PATCH 省略未修改字段，清空可选文本时发送空字符串。
      const changes = Object.fromEntries(
        Object.entries({ title, authors, abstractText, keywords })
          .filter(([key, value]) => value !== (props.paper[key] ?? '')),
      )
      paper = await updatePaper(props.paper.id, changes)
    } else {
      paper = await uploadPaper(form)
    }
    emit('saved', paper)
    emit('update:open', false)
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <el-dialog
    class="paperlark-dialog"
    :model-value="open" :title="paper ? '编辑论文信息' : '上传论文'"
    width="min(580px, calc(100vw - 28px))" align-center append-to-body destroy-on-close
    :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending"
    @update:model-value="$emit('update:open', $event)"
  >
    <form :id="formId" class="form-stack" @submit.prevent="submit">
      <div v-if="!paper" class="pdf-input">
        <input ref="filePicker" type="file" accept=".pdf,application/pdf" hidden @change="pickFile" />
        <button
          v-if="!form.file" class="pdf-drop" :class="{ 'is-dragging': dragging }"
          type="button" :disabled="pending" aria-label="选择 PDF 文件"
          @click="filePicker.click()" @dragenter.prevent="dragging = true"
          @dragover.prevent @dragleave="dragging = false" @drop.prevent="dropFile"
        >
          <span class="pdf-icon">
            <Document aria-hidden="true" /><small>PDF</small>
          </span>
          <span class="pdf-drop-text">将 PDF 拖到这里，或<span class="pdf-pick">选择文件</span></span>
          <span class="pdf-limit">仅支持单个 PDF，最大 20 MB</span>
        </button>
        <div v-else class="pdf-selected" @dragover.prevent @drop.prevent="dropFile">
          <span class="pdf-icon">
            <Document aria-hidden="true" /><small>PDF</small>
          </span>
          <div class="pdf-file-info">
            <strong :title="form.file.name">{{ form.file.name }}</strong>
            <span>{{ fileSize }}</span>
          </div>
          <button class="icon-button pdf-remove" type="button" aria-label="移除 PDF 文件" :disabled="pending" @click="removeFile"><Close aria-hidden="true" /></button>
        </div>
        <p v-if="fileError" class="file-error" role="alert">{{ fileError }}</p>
        <p v-if="metadataStatus" class="metadata-status" role="status">{{ metadataStatus }}</p>
      </div>
      <label class="field">
        <span>标题 <span class="field-required" aria-hidden="true">*</span></span>
        <input v-model.trim="form.title" required maxlength="300" placeholder="输入论文标题" @input="manualFields.add('title')" />
      </label>
      <div class="metadata-fields">
        <label class="field">
          <span>作者 <small class="field-optional">选填</small></span>
          <input v-model.trim="form.authors" maxlength="500" placeholder="输入作者姓名" @input="manualFields.add('authors')" />
        </label>
        <label class="field">
          <span>关键词 <small class="field-optional">选填</small></span>
          <input v-model.trim="form.keywords" maxlength="500" placeholder="用逗号分隔" />
        </label>
      </div>
      <label class="field">
        <span>摘要 <small class="field-optional">选填</small></span>
        <textarea v-model.trim="form.abstractText" rows="3" maxlength="10000" placeholder="填写论文摘要" @input="manualFields.add('abstractText')" />
      </label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
    </form>
    <template #footer>
      <button class="button" type="button" :disabled="pending" @click="$emit('update:open', false)">取消</button>
      <button class="button primary" type="submit" :form="formId" :disabled="pending">
        {{ submitLabel }}
      </button>
    </template>
  </el-dialog>
</template>

<style scoped>
.pdf-input { min-width: 0; }
.pdf-drop { width: 100%; display: grid; justify-items: center; gap: 6px; padding: 14px 12px 13px; border: 1px dashed #d6bda2; border-radius: 12px; background: #faf4eb; color: var(--ink); transition: background-color 150ms ease, border-color 150ms ease; }
.pdf-drop > * { pointer-events: none; }
.pdf-drop:hover, .pdf-drop.is-dragging { background: #f4e8d9; border-color: #9f7653; }
.pdf-icon { width: 37px; height: 41px; display: grid; place-content: center; justify-items: center; gap: 1px; flex: none; border-radius: 8px; background: #efdfcc; color: #805a39; }
.pdf-icon svg { font-size: 17px; }
.pdf-icon small { font-size: 9px; font-weight: 700; line-height: 1; }
.pdf-drop-text { font-size: 13px; }
.pdf-pick { margin-left: 3px; color: #765139; font-weight: 700; text-decoration: underline; text-underline-offset: 3px; }
.pdf-limit, .metadata-status, .pdf-file-info > span, .field-optional { color: #786a5d; font-size: 12px; font-weight: 400; }
.pdf-selected { display: flex; align-items: center; gap: 11px; min-width: 0; padding: 9px 11px; border: 1px solid #e6d6c4; border-radius: 11px; background: #faf4eb; }
.pdf-file-info { min-width: 0; flex: 1; display: grid; gap: 3px; }
.pdf-file-info strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.pdf-remove { flex: none; }
.metadata-status, .file-error { margin: 6px 0 0; line-height: 1.45; }
.file-error { color: #a1382b; font-size: 12px; }
.metadata-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.field-required { color: #a35a42; }
.field-optional { margin-left: 4px; }
@media (max-width: 360px) {
  .metadata-fields { gap: 8px; }
  .pdf-drop-text { text-wrap: balance; }
}
</style>
