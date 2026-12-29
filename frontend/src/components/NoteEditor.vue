<script setup>
import { computed, nextTick, ref, useId, watch } from 'vue'
import { ArrowLeft } from '@element-plus/icons-vue'
import { saveNote } from '../api/notes'
import NoteEditorFields from './NoteEditorFields.vue'

const props = defineProps({ draft: Object, inline: Boolean })
const emit = defineEmits(['close', 'saved'])
const formId = useId()
const headingId = useId()
const inlineFields = ref(null)
const title = ref('')
const content = ref('')
const type = ref('INSIGHT')
const pending = ref(false)
const error = ref('')

const heading = computed(() => props.draft?.id ? '编辑笔记' : '新建笔记')
const dialogTitle = computed(() => {
  if (props.draft?.id) return heading.value
  return props.draft?.kind || heading.value
})

watch(() => props.draft, async (draft) => {
  if (!draft) return
  title.value = draft.title || ''
  content.value = draft.content || ''
  type.value = draft.type || 'INSIGHT'
  error.value = ''
  if (props.inline) {
    await nextTick()
    inlineFields.value?.focusTitle()
  }
}, { immediate: true })

function onDialogChange(open) {
  if (!open) emit('close')
}

function hasChanges() {
  const original = props.draft
  return pending.value || title.value !== (original.title || '') || content.value !== (original.content || '') || type.value !== (original.type || 'INSIGHT')
}

defineExpose({ hasChanges })

async function submit() {
  if (pending.value) return
  if (!content.value.trim() || content.value.trim().length > 10000) {
    error.value = '请输入 1–10000 字的笔记内容。'
    return
  }
  pending.value = true
  error.value = ''
  const draft = props.draft
  try {
    const note = await saveNote({ ...draft, type: type.value }, { title: title.value.trim() || (draft.id ? '' : null), content: content.value.trim() })
    emit('saved', note, draft)
    if (props.draft === draft) emit('close')
  } catch (failure) {
    if (props.draft === draft) error.value = failure.message
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section v-if="inline" class="inline-note-editor" :aria-labelledby="headingId">
    <form :id="formId" class="form-stack" @submit.prevent="submit">
      <div class="editor-heading">
        <button class="icon-button" type="button" aria-label="返回笔记列表" :disabled="pending" @click="emit('close')">
          <ArrowLeft />
        </button>
        <h3 :id="headingId">{{ dialogTitle }}</h3>
      </div>
      <NoteEditorFields
        ref="inlineFields" v-model:title="title" v-model:content="content" v-model:type="type"
        :draft="draft" :pending="pending" :error="error" inline
      />
      <div class="editor-actions">
        <button class="button" type="button" :disabled="pending" @click="emit('close')">取消</button>
        <button class="button primary" type="submit" :disabled="pending">{{ pending ? '保存中…' : '保存笔记' }}</button>
      </div>
    </form>
  </section>

  <el-dialog
    v-else class="paperlark-dialog" :model-value="Boolean(draft)" :title="dialogTitle"
    width="min(460px, calc(100vw - 28px))" align-center append-to-body
    :close-on-click-modal="!pending" :close-on-press-escape="!pending" :show-close="!pending"
    @update:model-value="onDialogChange"
  >
    <form :id="formId" class="form-stack" @submit.prevent="submit">
      <NoteEditorFields v-model:title="title" v-model:content="content" v-model:type="type" :draft="draft" :pending="pending" :error="error" />
    </form>
    <template #footer>
      <button class="button" type="button" :disabled="pending" @click="emit('close')">取消</button>
      <button class="button primary" type="submit" :form="formId" :disabled="pending">{{ pending ? '保存中…' : '保存' }}</button>
    </template>
  </el-dialog>
</template>

<style scoped>
.inline-note-editor { flex: 1; min-height: 0; padding: 12px 14px; }
.inline-note-editor form { display: flex; flex-direction: column; height: 100%; min-height: 0; gap: 10px; }
.editor-heading { display: flex; align-items: center; gap: 8px; }
.editor-heading h3 { margin: 0; font: 700 19px var(--display); }
.editor-actions { display: flex; justify-content: flex-end; gap: 8px; }
.editor-actions .button { min-height: 33px; padding: 6px 13px; border-radius: 999px; font-size: 13px; }
</style>
