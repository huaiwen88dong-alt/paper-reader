<script setup>
import { p1Enabled } from '../features'
import { ref } from 'vue'

defineProps({ draft: Object, pending: Boolean, error: String, inline: Boolean })
const title = defineModel('title', { type: String })
const content = defineModel('content', { type: String })
const type = defineModel('type', { type: String })
const titleInput = ref(null)
const typeOptions = [
  { value: 'INSIGHT', label: '个人思考' },
  { value: 'QUESTION', label: '问题笔记' },
  { value: 'GENERAL', label: '普通笔记' },
]
if (p1Enabled) typeOptions.push({ value: 'READING_CARD', label: '阅读卡片' })

function focusTitle() {
  titleInput.value?.focus({ preventScroll: true })
}

defineExpose({ focusTitle })
</script>

<template>
  <div :class="inline ? 'editor-fields' : 'form-stack'">
    <p v-if="draft?.pageNo" class="muted editor-page">第 {{ draft.pageNo }} 页</p>
    <blockquote v-if="draft?.location?.kind === 'thought'" class="note-source">{{ draft.location.excerpt }}</blockquote>
    <div class="editor-meta">
      <label class="field">
        标题<input ref="titleInput" v-model="title" maxlength="200" :readonly="pending" />
      </label>
      <label class="field">
        类型
        <select v-model="type" :disabled="pending" class="type-select">
          <option v-for="option in typeOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </label>
    </div>
    <label class="field editor-content">
      内容<textarea v-model="content" required maxlength="10000" :readonly="pending" />
    </label>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
  </div>
</template>

<style scoped>
.note-source { margin: 0; padding: 8px 12px; border-left: 2px solid var(--line); color: var(--muted); font-size: 13px; max-height: 130px; overflow: auto; line-height: 1.6; overflow-wrap: anywhere; }
.editor-fields { display: flex; flex: 1; flex-direction: column; gap: 10px; min-height: 0; overflow: auto; padding: 2px 2px 4px; }
.editor-fields > * { flex-shrink: 0; }
.editor-fields :is(input, textarea) { font-weight: 400; }
.editor-fields :is(input, textarea):focus-visible { outline-offset: -2px; }
.editor-page { margin: 0; font-size: 13px; }
.editor-meta { display: grid; gap: 10px; grid-template-columns: minmax(0, 1fr) 104px; }
.editor-meta .field { min-width: 0; }
.editor-meta select { padding-inline: 6px; }
.editor-content { min-width: 0; }
.editor-fields .editor-content { flex: 1 0 auto; display: flex; flex-direction: column; }
.editor-fields textarea { flex: 1; min-height: 100px; resize: none; line-height: 1.6; }
@media (max-width: 915px) {
  .editor-fields :is(input, textarea) { font-size: 16px; }
  .editor-fields { gap: 6px; }
  .editor-fields .note-source { max-height: 70px; }
  .editor-fields .field { gap: 4px; }
  .editor-fields textarea { min-height: 80px; }
}
</style>
