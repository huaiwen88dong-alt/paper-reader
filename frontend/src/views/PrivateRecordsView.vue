<script setup>
import { p1Enabled } from '../features'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Download } from '@element-plus/icons-vue'
import AssistantPanel from '../components/AssistantPanel.vue'
import NotesPanel from '../components/NotesPanel.vue'
import QuestionsPanel from '../components/QuestionsPanel.vue'
import { privateRecordLinks } from '../privateRecords'
import { recentPaperIds } from '../readingHistory'
import { listConversations } from '../api/ai'
import { loadPages } from '../api/notes'
import { exportReading } from '../api/export'

const paperId = useRoute().params.paperId
const router = useRouter()
const tab = ref('notes')
const records = ref(new Map(privateRecordLinks().map((record) => [record.paperId, record])))
for (const id of recentPaperIds()) {
  if (!records.value.has(id)) records.value.set(id, { paperId: id, title: '论文 #' + id })
}
const history = ref([])
const conversationId = ref('')
const selected = computed(() => records.value.get(paperId))
const loading = ref(true)
const error = ref('')
const exporting = ref(false)
const exportError = ref('')

async function exportRecords() {
  if (exporting.value || !paperId) return
  exporting.value = true
  exportError.value = ''
  try {
    await exportReading(paperId, selected.value?.title)
  } catch (failure) {
    exportError.value = failure.message
  } finally {
    exporting.value = false
  }
}

function openQuestionPage(target) {
  router.push({ name: 'reader', params: { paperId }, query: { page: target.pageNo } })
}

async function loadRecords() {
  loading.value = true
  error.value = ''
  try {
    const conversations = await loadPages(listConversations)
    history.value = conversations.filter((item) => item.paperId === paperId)
    conversationId.value = history.value[0]?.id || ''
    for (const item of conversations) {
      const previous = records.value.get(item.paperId)
      records.value.set(item.paperId, {
        paperId: item.paperId, title: previous?.title || '论文 #' + item.paperId,
      })
    }
  } catch (failure) {
    error.value = failure.message
  } finally {
    loading.value = false
  }
}
onMounted(loadRecords)
</script>

<template>
  <div class="page-wrap records-view">
    <RouterLink class="button" :to="{ name: paperId ? 'records' : 'notes' }"><ArrowLeft /> {{ paperId ? '全部私人记录' : '返回我的笔记' }}</RouterLink>
    <h1>{{ paperId ? selected?.title || '论文 #' + paperId : '私人记录' }}</h1>

    <p v-if="loading" class="muted" role="status">正在读取私人历史…</p>
    <p v-if="error" class="error" role="alert">{{ error }} <button class="button" @click="loadRecords">重试</button></p>
    <div v-if="paperId && !loading" class="records-actions">
      <button v-if="p1Enabled" class="button" type="button" :disabled="exporting" @click="exportRecords"><Download /> {{ exporting ? '导出中…' : '导出个人记录' }}</button>
      <p v-if="exportError" class="error" role="alert">{{ exportError }}</p>
    </div>
    <section v-if="paperId && !loading" class="surface saved-records" aria-label="私人记录">
      <el-tabs v-model="tab" class="records-tabs">
        <el-tab-pane label="笔记" name="notes">
          <NotesPanel :paper-id="paperId" read-only />
        </el-tab-pane>
        <el-tab-pane label="历史问答" name="conversation" lazy>
          <div class="history">
            <select v-if="history.length > 1" v-model="conversationId" class="input" aria-label="选择历史会话">
              <option v-for="item in history" :key="item.id" :value="item.id">
                {{ item.title || '会话 #' + item.id }}
              </option>
            </select>
            <AssistantPanel :key="conversationId" :paper-id="paperId" :saved-conversation-id="conversationId" read-only />
          </div>
        </el-tab-pane>
        <el-tab-pane v-if="p1Enabled" label="待解决问题" name="questions" lazy>
          <QuestionsPanel :paper-id="paperId" @page="openQuestionPage" />
        </el-tab-pane>
      </el-tabs>
    </section>
    <ul v-else-if="!paperId && records.size" class="record-list">
      <li v-for="record in records.values()" :key="record.paperId">
        <RouterLink class="record-link surface" :to="{ name: 'records', params: { paperId: record.paperId } }">
          <span>{{ record.title }}</span><ArrowRight aria-hidden="true" />
        </RouterLink>
      </li>
    </ul>
    <p v-else-if="!loading && !error" class="muted">还没有私人记录。保存笔记或开始论文问答后，可在这里找到记录。</p>
  </div>
</template>

<style scoped>
.history { height: 100%; display: flex; flex-direction: column; }
.history select { margin: 12px 16px 0; width: calc(100% - 32px); }
.records-view { padding-top: 24px; }
h1 { margin: 18px 0; font: 700 clamp(24px, 4vw, 40px)/1.25 Georgia, var(--display); overflow-wrap: anywhere; }
.record-list { display: grid; gap: 10px; max-width: 780px; margin: 0; padding: 0; list-style: none; }
.record-link { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 16px; overflow-wrap: anywhere; }
.record-link:hover { color: var(--accent); }
.saved-records { max-width: 780px; padding: 0 12px; }
.records-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin-bottom: 14px; }
.records-actions .error { margin: 0; }
.records-tabs { display: flex; flex-direction: column; height: clamp(320px, 65dvh, 680px); }
.records-tabs :deep(.el-tabs__header) { flex: none; margin: 0; padding: 0 14px; }
.records-tabs :deep(.el-tabs__content), .records-tabs :deep(.el-tab-pane) { min-height: 0; height: 100%; }
</style>
