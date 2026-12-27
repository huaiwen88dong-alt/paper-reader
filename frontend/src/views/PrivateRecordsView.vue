<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import AssistantPanel from '../components/AssistantPanel.vue'
import NotesPanel from '../components/NotesPanel.vue'
import { privateRecordLinks } from '../privateRecords'
import { recentPaperIds } from '../readingHistory'
import { listConversations } from '../api/ai'
import { loadPages } from '../api/notes'

const paperId = useRoute().params.paperId
const tab = ref('notes')
const records = ref(new Map(privateRecordLinks().map((record) => [record.paperId, record])))
for (const id of recentPaperIds()) {
  if (!records.value.has(id)) records.value.set(id, { paperId: id, title: '论文 #' + id })
}
const selected = computed(() => records.value.get(paperId))
const loading = ref(true)
const error = ref('')

async function loadRecords() {
  loading.value = true
  error.value = ''
  try {
    const conversations = await loadPages(listConversations)
    for (const item of conversations) {
      const previous = records.value.get(item.paperId)
      records.value.set(item.paperId, {
        paperId: item.paperId, title: previous?.title || '论文 #' + item.paperId,
        conversationId: item.id,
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
    <section v-if="paperId && !loading" class="surface saved-records" aria-label="私人记录">
      <el-tabs v-model="tab" class="records-tabs">
        <el-tab-pane label="笔记" name="notes">
          <NotesPanel :paper-id="paperId" read-only />
        </el-tab-pane>
        <el-tab-pane label="历史问答" name="conversation" lazy>
          <AssistantPanel :paper-id="paperId" :saved-conversation-id="selected?.conversationId" read-only />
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
.records-view { padding-top: 24px; }
h1 { margin: 18px 0; font: 700 clamp(24px, 4vw, 40px)/1.25 Georgia, var(--display); overflow-wrap: anywhere; }
.record-list { display: grid; gap: 10px; max-width: 780px; margin: 0; padding: 0; list-style: none; }
.record-link { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 16px; overflow-wrap: anywhere; }
.record-link:hover { color: var(--accent); }
.saved-records { max-width: 780px; padding: 0 12px; }
.records-tabs { display: flex; flex-direction: column; height: clamp(320px, 65dvh, 680px); }
.records-tabs :deep(.el-tabs__header) { flex: none; margin: 0; padding: 0 14px; }
.records-tabs :deep(.el-tabs__content), .records-tabs :deep(.el-tab-pane) { min-height: 0; height: 100%; }
</style>
