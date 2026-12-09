<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Files, Notebook, User } from '@element-plus/icons-vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { session, setSession } from './api/client'

const route = useRoute()
const router = useRouter()
const railOpen = ref(false)
const railCollapsed = ref(false)
const isReader = computed(() => route.name === 'reader')
const isCollection = computed(() => ['library', 'notes', 'groups'].includes(route.name))
const isRailCollapsed = computed(() => !isReader.value && railCollapsed.value)
const railActionLabel = computed(() => {
  if (isReader.value) return '隐藏导航'
  return railCollapsed.value ? '展开导航' : '折叠导航'
})

watch(isReader, () => { railOpen.value = false })

function toggleRail() {
  if (isReader.value) railOpen.value = false
  else railCollapsed.value = !railCollapsed.value
}

function logout() {
  setSession(null)
  router.replace('/login')
}
</script>

<template>
 <el-config-provider :locale="zhCn">
  <div v-if="route.name === 'login'" class="auth-shell">
    <RouterView />
  </div>

  <div v-else class="app-shell" :class="{ 'collection-shell': isCollection, 'reader-shell': isReader, 'rail-open': railOpen, 'rail-collapsed': isRailCollapsed }">
    <aside v-if="!isReader || railOpen" class="global-rail">
      <RouterLink class="rail-brand" to="/papers" aria-label="云笺 Paperlark">
        <img class="rail-brand-symbol" src="/brand/paperlark-symbol.svg" alt="" />
        <img class="rail-brand-wordmark rail-label" src="/brand/paperlark-wordmark.svg" alt="" />
      </RouterLink>
      <nav id="main-navigation" aria-label="主导航">
        <RouterLink to="/papers" class="rail-link" :class="{ active: ['library', 'paper', 'reader'].includes(route.name) }" aria-label="我的论文">
          <Files /><span class="rail-label">我的论文</span>
        </RouterLink>
        <RouterLink to="/notes" class="rail-link" :class="{ active: route.name === 'notes' || route.name === 'records' }" aria-label="我的笔记">
          <Notebook /><span class="rail-label">我的笔记</span>
        </RouterLink>
        <RouterLink to="/groups" class="rail-link" :class="{ active: route.name === 'groups' }" aria-label="课题组">
          <User /><span class="rail-label">课题组</span>
        </RouterLink>
      </nav>
      <div class="rail-footer">
        <button class="rail-toggle" :aria-label="railActionLabel" :aria-expanded="!isRailCollapsed" aria-controls="main-navigation" @click="toggleRail">
          <ArrowRight v-if="isRailCollapsed" /><ArrowLeft v-else />
          <span class="rail-label">{{ railActionLabel }}</span>
        </button>
        <el-dropdown placement="top-start" trigger="click" class="rail-account">
          <button class="rail-profile" aria-label="账号设置">
            <span class="rail-avatar" aria-hidden="true">{{ session?.user.displayName.slice(0, 1) }}</span>
            <span class="rail-label">设置</span>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>{{ session?.user.displayName }}</el-dropdown-item>
              <el-dropdown-item @click="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </aside>

    <main class="main-view">
      <button v-if="isReader && !railOpen" class="show-rail icon-button" aria-label="展开全局导航" @click="railOpen = true"><ArrowRight /></button>
      <RouterView v-slot="{ Component }">
        <Transition name="route" mode="out-in">
          <component :is="Component" :key="route.name + (route.params.paperId || '')" />
        </Transition>
      </RouterView>
    </main>
  </div>
 </el-config-provider>
</template>
