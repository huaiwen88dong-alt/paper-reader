<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Download, Reading } from '@element-plus/icons-vue'
import { session } from '../api/client'
import { deletePaper, paperFile, retryStage, savePdf } from '../api/papers'
import { usePaper } from '../api/usePaper'
import { statusText } from '../format'
import PaperDiscussion from '../components/PaperDiscussion.vue'
import PaperForm from '../components/PaperForm.vue'

const route = useRoute()
const router = useRouter()
const id = route.params.paperId
const { paper, loading, error, accessDenied, statusError, checkingStatus, load, refreshStatus } = usePaper(id)
const groupId = computed(() => typeof route.query.groupId === 'string' && /^\d+$/.test(route.query.groupId) ? route.query.groupId : '')
const owner = computed(() => paper.value?.ownerId === session.value?.user.id)
const parseLabel = computed(() => statusText[paper.value.parseStatus])
const indexLabel = computed(() => statusText[paper.value.indexStatus])
const actionError = ref('')
const pending = ref(false)
const editOpen = ref(false)

async function downloadPaper() {
  if (pending.value) return
  const filename = paper.value.originalFilename
  pending.value = true
  actionError.value = ''
  try {
    const file = await paperFile(id)
    savePdf(file, filename)
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function removePaper() {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await deletePaper(id)
    await router.replace('/papers')
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}

async function retryProcessing(stage) {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await retryStage(id, stage)
    await load()
  } catch (failure) {
    actionError.value = failure.message
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <div class="page-wrap detail-page">
    <header class="topbar">
      <RouterLink class="button" :to="groupId ? '/groups/' + groupId : '/papers'"><ArrowLeft /> {{ groupId ? '返回课题组' : '返回论文库' }}</RouterLink>
    </header>
    <div v-if="loading && !paper" class="empty" role="status">正在加载论文…</div>
    <div v-else-if="!paper" class="empty">
      <p class="error" role="alert">{{ error }}</p>
      <RouterLink v-if="accessDenied" class="button" :to="{ name: 'records', params: { paperId: id } }">查看私人记录</RouterLink>
      <button v-else class="button" @click="load">重试</button>
    </div>
    <template v-else>
      <section class="surface detail">
        <h1>{{ paper.title }}</h1>
        <p v-if="paper.authors" class="muted">{{ paper.authors }}</p>
        <div class="button-row">
          <RouterLink class="button primary" :to="{ name: 'reader', params: { paperId: id }, query: route.query }"><Reading /> 在线阅读</RouterLink>
          <button class="button" :disabled="pending" @click="downloadPaper"><Download /> 下载 PDF</button>
          <button v-if="owner" class="button" @click="editOpen = true">编辑信息</button>
          <el-popconfirm v-if="owner" title="确认删除这篇论文？" @confirm="removePaper">
            <template #reference>
              <button class="button danger" :disabled="pending">删除论文</button>
            </template>
          </el-popconfirm>
        </div>
        <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>
        <dl>
          <div>
            <dt>解析</dt>
            <dd>
              {{ parseLabel }}
              <button v-if="owner && paper.parseStatus === 'FAILED'" class="button" :disabled="pending" @click="retryProcessing('parse')">重试解析</button>
            </dd>
          </div>
          <div>
            <dt>索引</dt>
            <dd>
              {{ indexLabel }}
              <button v-if="owner && paper.parseStatus === 'READY' && paper.indexStatus === 'FAILED'" class="button" :disabled="pending" @click="retryProcessing('index')">重试索引</button>
            </dd>
          </div>
          <div v-if="paper.pageCount">
            <dt>总页数</dt>
            <dd>{{ paper.pageCount }}</dd>
          </div>
        </dl>
        <p v-if="error || paper.parseError || paper.indexError" class="error" role="alert">{{ error || paper.parseError || paper.indexError }}</p>
        <p v-if="statusError" class="error" role="alert">
          {{ statusError }} <button class="button" :disabled="checkingStatus" @click="refreshStatus">重新检查状态</button>
        </p>
        <template v-if="paper.abstractText">
          <h2>摘要</h2>
          <p class="abstract">{{ paper.abstractText }}</p>
        </template>
        <template v-if="paper.keywords">
          <h2>关键词</h2>
          <p>{{ paper.keywords }}</p>
        </template>
      </section>
      <PaperDiscussion v-if="groupId" :key="groupId" :group-id="groupId" :paper-id="id" />
      <PaperForm v-model:open="editOpen" :paper="paper" @saved="paper = $event" />
    </template>
  </div>
</template>

<style scoped>
.detail { margin-bottom: 21px; padding: clamp(18px, 4vw, 38px); }
h1 { font: 700 clamp(24px, 4vw, 42px)/1.2 Georgia, var(--display); overflow-wrap: anywhere; margin-bottom: 12px; }
h2 { font: 700 19px var(--display); margin-bottom: 8px; }
.abstract { white-space: pre-wrap; line-height: 1.7; }
dl { display: flex; flex-wrap: wrap; gap: 14px 26px; padding: 15px 0; border-block: 1px solid var(--line); margin: 23px 0 17px; }
dl div { display: flex; gap: 8px; align-items: center; }
dt { font-weight: 650; }
dd { margin: 0; color: var(--muted); }
dd .button { min-height: 28px; padding: 3px 7px; margin-left: 3px; }
.detail .error { margin: 14px 0; }
</style>
