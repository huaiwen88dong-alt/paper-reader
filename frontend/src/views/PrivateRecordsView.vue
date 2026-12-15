<script setup>
import { ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import AssistantPanel from '../components/AssistantPanel.vue'
import NotesPanel from '../components/NotesPanel.vue'
import { privateRecordLinks } from '../privateRecords'
import { recentPaperIds } from '../readingHistory'

const paperId = useRoute().params.paperId
const tab = ref('notes')
const records = new Map(privateRecordLinks().map((record) => [record.paperId, record]))
for (const id of recentPaperIds()) {
  if (!records.has(id)) records.set(id, { paperId: id, title: '论文 #' + id })
}
const selected = records.get(paperId)
</script>

<template>
  <div class="page-wrap records-view">
    <RouterLink class="button" :to="{ name: paperId ? 'records' : 'notes' }"><ArrowLeft /> {{ paperId ? '全部私人记录' : '返回我的笔记' }}</RouterLink>
    <h1>{{ paperId ? selected?.title || '论文 #' + paperId : '私人记录' }}</h1>

    <section v-if="paperId" class="surface saved-records" aria-label="私人记录">
      <el-tabs v-model="tab" class="records-tabs">
        <el-tab-pane label="笔记" name="notes">
          <NotesPanel :paper-id="paperId" read-only />
        </el-tab-pane>
        <el-tab-pane label="历史问答" name="conversation" lazy>
          <AssistantPanel :paper-id="paperId" :saved-conversation-id="selected?.conversationId" read-only />
        </el-tab-pane>
      </el-tabs>
    </section>
    <ul v-else-if="records.size" class="record-list">
      <li v-for="record in records.values()" :key="record.paperId">
        <RouterLink class="record-link surface" :to="{ name: 'records', params: { paperId: record.paperId } }">
          <span>{{ record.title }}</span><ArrowRight aria-hidden="true" />
        </RouterLink>
      </li>
    </ul>
    <p v-else class="muted">在此浏览器打开过的论文会出现在这里，你可以查看自己保存的笔记和问答。</p>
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
