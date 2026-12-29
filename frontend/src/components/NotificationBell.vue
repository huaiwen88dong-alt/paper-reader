<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Bell, Check } from '@element-plus/icons-vue'
import { loadPages } from '../api/notes'
import { formatDate } from '../format'
import { listNotifications, markRead, readAll, unreadCount } from '../api/notifications'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listGroups, listPublications } from '../api/groups'
import { request, session } from '../api/client'

const router = useRouter()

const visible = ref(false)
const items = ref([])
const count = ref(0)
const loading = ref(false)
const error = ref('')
const marking = ref(null)
const readingAll = ref(false)
let timer
let requestNumber = 0

const unreadItems = computed(() => items.value.filter((item) => !item.read).length)
const badgeText = computed(() => (count.value > 99 ? '99+' : String(count.value)))

async function refreshCount() {
  if (!session.value) return
  try {
    const result = await unreadCount()
    count.value = result.count
  } catch {
    // 未读角标静默刷新失败，打开列表时会再次完整请求并显示错误。
  }
}

async function load() {
  if (!session.value) return
  const current = ++requestNumber
  loading.value = true
  error.value = ''
  try {
    const result = await loadPages(listNotifications)
    if (current !== requestNumber) return
    items.value = result
    count.value = unreadItems.value
  } catch (failure) {
    if (current === requestNumber) error.value = failure.message
  } finally {
    if (current === requestNumber) loading.value = false
  }
}

watch(visible, (value) => {
  if (value) load()
})

// 通知只有评论 ID，点击时按当前成员权限查找，关闭弹层即停止定位。
async function findComment(commentId) {
  const groups = await loadPages(listGroups)
  for (const group of groups) {
    if (!visible.value) return
    const papers = await loadPages(params => listPublications(group.id, params))
    for (const { paper } of papers) {
      const path = '/groups/' + group.id + '/papers/' + paper.id + '/comments'
      let page = 1
      while (visible.value) {
        const result = await request('get', path, { params: { page, pageSize: 100 } })
        const index = result.items.findIndex(comment => comment.id === commentId)
        if (index >= 0) {
          const offset = (page - 1) * result.pageSize + index
          return {
            name: 'paper',
            params: { paperId: paper.id },
            query: { groupId: group.id, comment: commentId, commentPage: Math.floor(offset / 20) + 1 },
          }
        }
        if (page * result.pageSize >= result.total) break
        page += 1
      }
    }
  }
}

async function markOne(item) {
  if (marking.value || readingAll.value) return
  marking.value = item.id
  try {
    if (!item.read) {
      const updated = await markRead(item.id)
      item.read = updated.read
      if (updated.read) count.value = Math.max(0, count.value - 1)
    }
    if (item.sourceType !== 'COMMENT' || !item.sourceId) return
    const target = await findComment(item.sourceId)
    if (!visible.value) return
    if (!target) {
      ElMessage.info('当前可以访问的课题组中未找到这条评论。')
      return
    }
    visible.value = false
    await router.push(target)
    document.getElementById('comment-' + item.sourceId)?.scrollIntoView({ block: 'center' })
  } catch (failure) {
    ElMessage.error(failure.message)
  } finally {
    marking.value = null
  }
}

async function markAll() {
  if (readingAll.value) return
  readingAll.value = true
  error.value = ''
  try {
    await readAll()
    items.value = items.value.map((item) => ({ ...item, read: true }))
    count.value = 0
  } catch (failure) {
    error.value = failure.message
  } finally {
    readingAll.value = false
  }
}

onMounted(() => {
  refreshCount()
  timer = setInterval(refreshCount, 30000)
})

onBeforeUnmount(() => {
  visible.value = false
  clearInterval(timer)
})
</script>

<template>
  <el-popover v-model:visible="visible" trigger="click" placement="right-end" :width="360" :show-arrow="false" popper-class="notification-popover">
    <template #reference>
      <button class="rail-notification" type="button" :aria-label="'通知' + (count ? '，' + count + ' 条未读' : '')" :aria-haspopup="'dialog'">
        <span class="bell-wrap">
          <Bell class="bell-icon" aria-hidden="true" />
          <span v-if="count" class="bell-badge" aria-hidden="true">{{ badgeText }}</span>
        </span>
        <span class="rail-label">通知</span>
      </button>
    </template>

    <div class="notification-panel">
      <header class="notification-head">
        <strong>通知</strong>
        <button class="button mark-all" type="button" :disabled="readingAll || Boolean(marking) || !unreadItems" @click="markAll">
          <Check aria-hidden="true" />
          {{ readingAll ? '标记中…' : '全部已读' }}
        </button>
      </header>

      <div v-if="loading" class="notification-body empty" role="status">正在加载通知…</div>
      <div v-else-if="error" class="notification-body">
        <p class="error" role="alert">{{ error }}</p>
        <button class="button" @click="load">重试</button>
      </div>
      <div v-else-if="!items.length" class="notification-body empty">暂时没有通知。</div>
      <ul v-else class="notification-body notification-list">
        <li v-for="item in items" :key="item.id">
          <button
            class="notification-item" :class="{ unread: !item.read }" type="button"
            :disabled="Boolean(marking) || readingAll || (item.read && !item.sourceId)"
            :aria-label="(item.read ? '' : '未读：') + item.content"
            @click="markOne(item)"
          >
            <span class="notification-dot" aria-hidden="true" />
            <span class="notification-copy">
              <span class="notification-content">{{ item.content }}</span>
              <span v-if="marking === item.id" class="notification-time" role="status">正在定位…</span>
              <time v-else class="notification-time"  :datetime="item.createdAt">{{ formatDate(item.createdAt) }}</time>
            </span>
          </button>
        </li>
      </ul>
    </div>
  </el-popover>
</template>
