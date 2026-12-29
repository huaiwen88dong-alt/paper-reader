<script setup>
import { nextTick, onMounted, ref, watch } from 'vue'
import { getGroup } from '../api/groups'
import { request, session } from '../api/client'
import { formatDate } from '../format'

const props = defineProps({ groupId: String, paperId: String, commentId: String, commentPage: Number })
const path = '/groups/' + props.groupId + '/papers/' + props.paperId
const tab = ref('comments')
const commentText = ref('')
const feedbackText = ref('')
const comments = ref([])
const feedback = ref([])
const reply = ref(null)
const mentor = ref(false)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const page = ref(props.commentPage || 1)
const pageSize = 20
const total = ref(0)
let requestNumber = 0

async function load(showLatest = false) {
  const active = ++requestNumber
  const resource = tab.value
  const resourcePath = path + '/' + resource
  loading.value = true
  error.value = ''
  try {
    let requestedPage = page.value
    let result = await request('get', resourcePath, { params: { page: requestedPage, pageSize } })
    if (active !== requestNumber) return
    if (showLatest) {
      const lastPage = Math.max(1, Math.ceil(result.total / pageSize))
      if (lastPage !== requestedPage) {
        requestedPage = lastPage
        total.value = result.total
        result = await request('get', resourcePath, { params: { page: requestedPage, pageSize } })
      }
    }
    if (active !== requestNumber) return
    page.value = requestedPage
    if (resource === 'comments') comments.value = result.items
    else feedback.value = result.items
    total.value = result.total
  } catch (failure) {
    if (active === requestNumber) error.value = failure.message
  } finally {
    if (active === requestNumber) loading.value = false
  }
}

async function submit() {
  const resource = tab.value
  const isComment = resource === 'comments'
  const content = isComment ? commentText.value : feedbackText.value
  if (!content || busy.value) return
  busy.value = true
  error.value = ''
  try {
    const data = { content }
    if (isComment && reply.value) data.parentId = reply.value.id
    await request('post', path + '/' + resource, { data })
    if (isComment) {
      commentText.value = ''
      reply.value = null
    } else {
      feedbackText.value = ''
    }
    await load(isComment)
  } catch (failure) {
    error.value = failure.message
  } finally {
    busy.value = false
  }
}

async function remove(id) {
  busy.value = true
  try {
    await request('delete', '/comments/' + id)
    if (reply.value?.id === id) reply.value = null
    await load()
  } catch (failure) {
    error.value = failure.message
  } finally {
    busy.value = false
  }
}

function changePage(nextPage) {
  if (page.value === nextPage) return
  page.value = nextPage
  load()
}

watch(tab, () => {
  page.value = 1
  load()
})
onMounted(async () => {
  try {
    const group = await getGroup(props.groupId)
    mentor.value = group.myRole === 'MENTOR'
    await load()
    if (props.commentId) {
      await nextTick()
      document.getElementById('comment-' + props.commentId)?.scrollIntoView({ block: 'center' })
    }
  } catch (failure) {
    error.value = failure.message
    loading.value = false
  }
})
</script>

<template>
  <section class="surface discussion">
    <h2>组内交流</h2>
    <el-tabs v-model="tab" :before-leave="() => !busy">
      <el-tab-pane label="讨论" name="comments">
        <div v-if="!loading && !comments.length" class="empty">还没有评论。</div>
        <article
          v-for="item in comments" :id="'comment-' + item.id" :key="item.id"
          class="entry" :class="{ mentioned: item.id === commentId }"
        >
          <strong>{{ item.authorName }}</strong>
          <time class="muted">{{ formatDate(item.createdAt) }}</time>
          <p v-if="item.parentId" class="muted">回复 #{{ item.parentId }}</p>
          <p>{{ item.deleted ? '评论已删除' : item.content }}</p>
          <div v-if="!item.deleted" class="button-row">
            <button class="button" @click="reply = item">回复</button>
            <el-popconfirm v-if="mentor || item.authorId === session?.user?.id" title="确认删除评论？" @confirm="remove(item.id)">
              <template #reference>
                <button class="button danger" :disabled="busy">删除</button>
              </template>
            </el-popconfirm>
          </div>
        </article>
        <form class="form-stack" @submit.prevent="submit">
          <label class="field">
            {{ reply ? '回复 ' + reply.authorName : '写评论' }}
            <textarea v-model.trim="commentText" required maxlength="2000" />
          </label>
          <div class="button-row">
            <button class="button primary" :disabled="busy">发表评论</button>
            <button v-if="reply" type="button" class="button" @click="reply = null">取消回复</button>
          </div>
        </form>
      </el-tab-pane>
      <el-tab-pane label="阅读反馈" name="feedback">
        <p class="muted">{{ mentor ? '当前课题组收到的阅读反馈' : '我提交的阅读反馈' }}</p>
        <div v-if="!loading && !feedback.length" class="empty">还没有反馈。</div>
        <article v-for="item in feedback" :key="item.id" class="entry">
          <strong>{{ item.displayName }}</strong>
          <time class="muted">{{ formatDate(item.createdAt) }}</time>
          <p>{{ item.content }}</p>
        </article>
        <form class="form-stack" @submit.prevent="submit">
          <label class="field">
            写反馈
            <textarea v-model.trim="feedbackText" required maxlength="4000" />
          </label>
          <div>
            <button class="button primary" :disabled="busy">提交反馈</button>
          </div>
        </form>
      </el-tab-pane>
    </el-tabs>
    <p v-if="loading" class="muted" role="status">正在加载…</p>
    <p v-if="error" class="error" role="alert">
      {{ error }} <button class="button" @click="load()">重试</button>
    </p>
    <el-pagination
      v-if="total > pageSize" :current-page="page" :total="total" :page-size="pageSize"
      :disabled="busy || loading" layout="prev, pager, next" @update:current-page="changePage"
    />
  </section>
</template>

<style scoped>
.discussion { padding: clamp(16px, 3vw, 27px); }
h2 { font: 700 24px var(--display); margin-bottom: 7px; }
.entry { padding: 9px 0 13px; border-bottom: 1px solid var(--line); margin-bottom: 12px; }
.entry.mentioned { padding-inline: 12px; background: #f8eddd; border-radius: 9px; }
.entry time { margin-left: 8px; font-size: 12px; }
.entry p { white-space: pre-wrap; margin: 7px 0; overflow-wrap: anywhere; }
.entry .button { min-height: 30px; padding: 4px 8px; font-size: 12px; }
.error, .el-pagination { margin-top: 15px; }
</style>
