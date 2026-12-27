<script setup>
import { computed, onMounted, ref } from 'vue'
import { createConversation, deleteConversation, listPaperConversations, renameConversation } from '../api/conversations'
import { formatDate } from '../format'

const props = defineProps({ paperId: { type: String, required: true }, modelValue: String })
const emit = defineEmits(['update:modelValue'])

const items = ref([])
const loading = ref(false)
const error = ref('')
const creating = ref(false)
const pending = ref(false)
const renaming = ref(null)
const renameInput = ref('')

const current = computed(() => items.value.find((item) => item.id === props.modelValue) || null)

function conversationLabel(item) {
  const title = item.title?.trim()
  return title ? title : '未命名会话 · ' + formatDate(item.updatedAt)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await listPaperConversations(props.paperId, { page: 1, pageSize: 100 })
    const sorted = [...result.items].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
    items.value = sorted
    if (!props.modelValue || !sorted.some((item) => item.id === props.modelValue)) {
      emit('update:modelValue', sorted[0]?.id || '')
    }
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

async function create() {
  if (creating.value) return
  creating.value = true
  error.value = ''
  try {
    const conversation = await createConversation(props.paperId, {})
    items.value = [conversation, ...items.value]
    emit('update:modelValue', conversation.id)
  } catch (failure) {
    error.value = failure.message
  } finally {
    creating.value = false
  }
}

function startRename() {
  if (!current.value) return
  renaming.value = current.value.id
  renameInput.value = current.value.title || ''
}

function cancelRename() {
  renaming.value = null
  renameInput.value = ''
}

async function saveRename() {
  if (pending.value || !renaming.value) return
  const title = renameInput.value.trim()
  if (!title) {
    error.value = '会话标题不能为空。'
    return
  }
  if (title.length > 200) {
    error.value = '会话标题不能超过 200 字。'
    return
  }
  pending.value = true
  error.value = ''
  const id = renaming.value
  try {
    const updated = await renameConversation(id, { title })
    items.value = items.value.map((item) => (item.id === id ? updated : item))
    cancelRename()
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

async function remove() {
  if (pending.value || !current.value) return
  const id = current.value.id
  pending.value = true
  error.value = ''
  try {
    await deleteConversation(id)
    const remaining = items.value.filter((item) => item.id !== id)
    items.value = remaining
    if (props.modelValue === id) emit('update:modelValue', remaining[0]?.id || '')
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="conversation-bar">
    <div class="conversation-row">
      <select
        class="conversation-select" :value="modelValue" :disabled="pending || !items.length"
        aria-label="切换会话" @change="emit('update:modelValue', $event.target.value)"
      >
        <option v-if="loading" value="">正在加载会话…</option>
        <option v-else-if="!items.length" value="">暂无会话</option>
        <option v-for="item in items" :key="item.id" :value="item.id">{{ conversationLabel(item) }}</option>
      </select>
      <button class="button" type="button" :disabled="creating" @click="create">
        {{ creating ? '新建中…' : '新建会话' }}
      </button>
    </div>

    <form v-if="renaming" class="rename-form" @submit.prevent="saveRename">
      <input v-model.trim="renameInput" maxlength="200" :readonly="pending" placeholder="会话标题（最多 200 字）" aria-label="会话标题" />
      <button class="button primary" type="submit" :disabled="pending || !renameInput.trim()">保存</button>
      <button class="button" type="button" :disabled="pending" @click="cancelRename">取消</button>
    </form>
    <div v-else-if="current" class="conversation-tools">
      <button class="button" type="button" :disabled="pending" @click="startRename">重命名</button>
      <el-popconfirm title="删除该会话及其全部消息？" @confirm="remove">
        <template #reference>
          <button class="button danger" type="button" :disabled="pending">删除</button>
        </template>
      </el-popconfirm>
    </div>

    <p v-if="error" class="error" role="alert">
      {{ error }} <button class="button" @click="load">重试</button>
    </p>
  </div>
</template>

<style scoped>
.conversation-bar { padding: 9px 12px; border-bottom: 1px solid var(--line); display: grid; gap: 8px; background: #fdf9f2; }
.conversation-row { display: flex; gap: 7px; align-items: center; }
.conversation-select { flex: 1; min-width: 0; padding: 6px 8px; border: 1px solid #ded4c8; border-radius: 8px; background: #fff; color: var(--ink); font-size: 13px; }
.conversation-select:disabled { opacity: .58; }
.conversation-row .button { min-height: 30px; padding: 4px 10px; font-size: 12px; white-space: nowrap; }
.rename-form { display: flex; gap: 7px; align-items: center; }
.rename-form input { flex: 1; min-width: 0; padding: 6px 9px; border: 1px solid #ded4c8; border-radius: 8px; font-size: 13px; }
.rename-form .button { min-height: 30px; padding: 4px 10px; font-size: 12px; }
.conversation-tools { display: flex; gap: 7px; }
.conversation-tools .button { min-height: 28px; padding: 3px 9px; font-size: 12px; }
.conversation-bar .error { margin: 0; padding: 8px 10px; font-size: 12px; }
</style>
