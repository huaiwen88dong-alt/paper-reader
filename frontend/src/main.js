import { createApp } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import {
  ElConfigProvider, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu, ElPagination,
  ElPopconfirm, ElPopover, ElSkeleton, ElTabPane, ElTabs, ElTree,
} from 'element-plus'
import 'element-plus/dist/index.css'
import './style.css'
import { currentUser } from './api/auth'
import App from './App.vue'
import { mockEnabled, openDemoSession, session, setSession } from './api/client'

async function restoreSession() {
  if (mockEnabled) {
    if (!session.value && !sessionStorage.getItem('paper-reader-demo-started')) await openDemoSession()
    return
  }

  const savedSession = session.value
  if (!savedSession) return

  try {
    const user = await currentUser()
    setSession({ ...savedSession, user })
  } catch (failure) {
    // The client clears expired credentials. The initial route guard preserves the requested URL.
    if (failure.status !== 401) console.warn('暂时无法校验登录状态，后续请求将继续验证。')
  }
}

await restoreSession()

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/papers' },
    { path: '/login', name: 'login', component: () => import('./views/AuthView.vue') },
    { path: '/papers', name: 'library', component: () => import('./views/LibraryView.vue') },
    { path: '/papers/:paperId', name: 'paper', component: () => import('./views/PaperView.vue') },
    { path: '/papers/:paperId/read', name: 'reader', component: () => import('./views/ReaderView.vue') },
    { path: '/records/:paperId(\\d+)?', name: 'records', component: () => import('./views/PrivateRecordsView.vue') },
    { path: '/notes', name: 'notes', component: () => import('./views/NotesView.vue') },
    { path: '/groups/:groupId?', name: 'groups', component: () => import('./views/GroupsView.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/papers' },
  ],
  scrollBehavior() {
    return { top: 0 }
  },
})

router.beforeEach((to) => {
  if (!session.value && to.name !== 'login') return { name: 'login', query: { next: to.fullPath } }
  if (session.value && to.name === 'login') return { name: 'library' }
})

window.addEventListener('session-expired', () => {
  router.replace({ name: 'login', query: { next: router.currentRoute.value.fullPath } })
})

const app = createApp(App)
for (const component of [
  ElConfigProvider, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu, ElPagination,
  ElPopconfirm, ElPopover, ElSkeleton, ElTabPane, ElTabs, ElTree,
]) {
  app.use(component)
}
app.use(router).mount('#app')
