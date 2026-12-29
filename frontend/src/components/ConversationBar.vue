<script setup>
import { computed, onMounted, ref } from 'vue'
import { MoreFilled, Plus } from '@element-plus/icons-vue'
import { createConversation, deleteConversation, listPaperConversations, renameConversation } from '../api/conversations'
import { loadPages } from '../api/notes'
import { formatDate } from '../format'

const props = defineProps({ paperId: { type: String, required: true }, modelValue: String })
const emit = defineEmits(['update:modelValue', 'available'])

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
  return title ? title : '会话 #' + item.id + ' · ' + formatDate(item.updatedAt)
}

async function load() {
  emit('available', false)
  loading.value = true
  error.value = ''
  try {
    items.value = await loadPages((params) => listPaperConversations(props.paperId, params))
    if (!items.value.some((item) => item.id === props.modelValue)) {
      emit('update:modelValue', items.value[0]?.id || '')
    }
    emit('available', true)
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}

async function create() {
  if (creating.value) return
  cancelRename()
  emit('available', false)
  creating.value = true
  error.value = ''
  try {
    const conversation = await createConversation(props.paperId, {})
    addConversation(conversation)
  } catch (failure) {
    error.value = failure.message
  } finally {
    creating.value = false
    emit('available', true)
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

function addConversation(conversation) {
  items.value.unshift(conversation)
  emit('update:modelValue', conversation.id)
}

defineExpose({ addConversation })
onMounted(load)
</script>

<template>
  <div v-if="items.length || loading || error" class="conversation-bar">
    <div v-if="!renaming" class="conversation-row">
      <select
        class="conversation-select" :value="modelValue" :disabled="pending || creating || renaming || !items.length"
        aria-label="切换会话" @change="emit('update:modelValue', $event.target.value)"
      >
        <option v-if="loading" value="">正在加载会话…</option>
        <option v-else-if="!items.length" value="">新对话</option>
        <option v-for="item in items" :key="item.id" :value="item.id">{{ conversationLabel(item) }}</option>
      </select>
      <button class="new-chat" type="button" :disabled="creating || loading || pending" aria-label="新建会话" @click="create">
        <Plus /> {{ creating ? '创建中' : '新会话' }}
      </button>
      <el-popover v-if="current" trigger="click" placement="bottom-end" :width="124" :show-arrow="false">
        <template #reference>
          <button class="icon-button" aria-label="会话操作" :disabled="pending || creating"><MoreFilled /></button>
        </template>
        <div class="conversation-tools">
          <button class="button" type="button" :disabled="pending" @click="startRename">重命名</button>
          <el-popconfirm title="删除该会话及其全部消息？" confirm-button-text="删除" cancel-button-text="取消" @confirm="remove">
            <template #reference>
              <button class="button danger" type="button" :disabled="pending">删除会话</button>
            </template>
          </el-popconfirm>
        </div>
      </el-popover>
    </div>

    <form v-if="renaming" class="rename-form" @submit.prevent="saveRename">
      <input v-model.trim="renameInput" maxlength="200" :readonly="pending" placeholder="会话标题（最多 200 字）" aria-label="会话标题" />
      <button class="button primary" type="submit" :disabled="pending || !renameInput.trim()">保存</button>
      <button class="button" type="button" :disabled="pending" @click="cancelRename">取消</button>
    </form>
    <p v-if="error" class="error" role="alert">
      {{ error }} <button class="button" @click="load">重试</button>
    </p>
  </div>
</template>

<style scoped>
.conversation-bar { padding: 9px 12px; border-bottom: 1px solid var(--line); display: grid; grid-template-columns: minmax(0, 1fr); gap: 8px; background: #fdf9f2; }
.conversation-row { display: flex; gap: 7px; align-items: center; }
.conversation-select { flex: 1; min-width: 0; padding: 6px 4px; border: 0; border-radius: 7px; background: transparent; color: var(--ink); font-size: 13px; text-overflow: ellipsis; }
.conversation-select:hover:not(:disabled) { background: #f4ebdf; }
.new-chat { display: flex; align-items: center; gap: 4px; min-height: 30px; padding: 4px 9px; border-radius: 999px; border: 1px solid var(--line); background: var(--paper); color: var(--accent); font-size: 12px; white-space: nowrap; transition: background 150ms ease; }
.new-chat:hover { background: var(--accent-light); }
.conversation-row .icon-button { width: 25px; height: 30px; }
.rename-form { display: flex; gap: 7px; align-items: center; }
.rename-form input { flex: 1; min-width: 0; padding: 6px 9px; border: 1px solid #ded4c8; border-radius: 8px; font-size: 13px; }
.rename-form .button { min-height: 30px; padding: 4px 10px; font-size: 12px; }
.conversation-tools { display: grid; gap: 7px; }
.conversation-tools .button { min-height: 28px; padding: 3px 9px; font-size: 12px; }
.conversation-bar .error { margin: 0; padding: 8px 10px; font-size: 12px; }
</style>
