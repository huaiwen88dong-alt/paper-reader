<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mockEnabled, openDemoSession, request, setSession } from '../api/client'

const route = useRoute()
const router = useRouter()
const register = ref(false)
const pending = ref(false)
const error = ref('')
const form = reactive({ username: '', password: '', displayName: '' })
const submitLabel = computed(() => {
  if (pending.value) return '提交中…'
  return register.value ? '注册并登录' : '登录'
})

function enter(result) {
  setSession(result)
  const next = route.query.next
  return router.replace(typeof next === 'string' && next.startsWith('/') && !next.startsWith('//') ? next : '/papers')
}

async function submit() {
  if (pending.value) return
  error.value = ''
  const { username, password, displayName } = form
  const passwordBytes = new TextEncoder().encode(password).length
  if (passwordBytes < 8 || passwordBytes > 72) {
    error.value = '密码应为 8–72 字节。'
    return
  }

  pending.value = true
  try {
    if (register.value) await request('post', '/auth/register', { data: { username, password, displayName } })
    const result = await request('post', '/auth/login', { data: { username, password } })
    await enter(result)
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

function toggleRegister() {
  register.value = !register.value
  error.value = ''
}

async function demo() {
  await openDemoSession()
  await router.replace('/papers')
}
</script>

<template>
  <div class="auth-page">
    <section class="auth-card surface" aria-labelledby="auth-heading">
      <div class="auth-visual" aria-hidden="true">
        <div class="photo-print">
          <img class="reading-photo" src="/images/paperlark-reading-desk.webp" alt="" width="768" height="1152" />
          <div class="photo-binding">
            <span v-for="ring in 7" :key="ring"></span>
          </div>
          <div class="photo-stamp">
            <img src="/brand/paperlark-symbol.svg" alt="" width="30" height="30" />
          </div>
        </div>
      </div>

      <div class="auth-body">
        <img class="auth-brand" src="/brand/paperlark-lockup.svg" alt="云笺 Paperlark" />
        <h1 id="auth-heading">{{ register ? '创建账号' : '登录云笺' }}</h1>
        <form class="form-stack" @submit.prevent="submit">
          <label class="field">
            用户名<input v-model.trim="form.username" autocomplete="username" required pattern="[A-Za-z0-9_]{3,32}" maxlength="32" />
          </label>
          <label v-if="register" class="field">
            显示名称<input v-model.trim="form.displayName" autocomplete="nickname" required maxlength="64" />
          </label>
          <label class="field">
            密码<input v-model="form.password" :autocomplete="register ? 'new-password' : 'current-password'" type="password" required />
          </label>
          <div v-if="error" class="error" role="alert">{{ error }}</div>
          <button class="button primary auth-submit" :disabled="pending" type="submit">{{ submitLabel }}</button>
        </form>

        <div class="auth-actions">
          <button type="button" class="button" :disabled="pending" @click="toggleRegister">{{ register ? '返回登录' : '创建账号' }}</button>
          <button v-if="mockEnabled" type="button" class="button" :disabled="pending" @click="demo">打开演示论文库</button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: clamp(20px, 4vw, 48px);
  background: radial-gradient(ellipse at 80% 15%, #efdfc9, transparent 56%), #f7f3ed;
}
.auth-card {
  display: grid;
  grid-template-columns: minmax(0, .94fr) minmax(0, 1fr);
  width: min(940px, 100%);
  min-height: 540px;
  overflow: hidden;
  border-radius: 20px;
  box-shadow: 0 18px 55px #60402216;
}
.auth-visual {
  display: grid;
  place-items: center;
  padding: clamp(24px, 4.7vw, 60px);
  border-right: 1px solid var(--line);
  background: radial-gradient(ellipse at 40% 25%, #fffcf5, transparent 72%), #f0e5d6;
}
.photo-print {
  position: relative;
  width: min(100%, 300px);
  padding: 10px 10px 18px 22px;
  transform: rotate(-3deg);
  border: 1px solid #e3d4c2;
  background: #fffaf1;
  box-shadow: 0 10px 26px #5c3e2330;
}
.reading-photo { display: block; width: 100%; height: auto; aspect-ratio: 3 / 4; object-fit: cover; }
.photo-binding {
  position: absolute;
  inset: 12% auto 12% -10px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.photo-binding span {
  position: relative;
  width: 24px;
  height: 9px;
  transform: rotate(-10deg);
  border: 1.5px solid #a3825e;
  border-top-color: #c6a681;
  border-radius: 50%;
  box-shadow: 0 1px 2px #60402222;
}
.photo-binding span::after {
  content: "";
  position: absolute;
  z-index: -1;
  inset: -1px -3px -1px auto;
  width: 5px;
  border-radius: 50%;
  background: #a986645e;
}
.photo-stamp {
  position: absolute;
  top: -15px;
  right: -13px;
  display: grid;
  place-items: center;
  width: 52px;
  height: 52px;
  transform: rotate(13deg);
  border: 1px dashed #ac8965;
  border-radius: 50%;
  background: #f7ebdb;
  box-shadow: 0 2px 5px #6040221a;
}
.photo-stamp::before { content: ""; position: absolute; inset: 4px; border: 1px solid #bd9e7b; border-radius: 50%; }
.photo-stamp img { opacity: .84; }
.auth-body { align-self: center; min-width: 0; padding: 42px clamp(32px, 5vw, 60px); }
.auth-brand { display: block; width: 166px; max-width: 100%; height: auto; }
h1 { font: 700 clamp(30px, 3.2vw, 38px)/1.25 var(--display); margin: 21px 0 24px; }
.auth-body .field input { min-height: 42px; }
.auth-submit { min-height: 44px; margin-top: 2px; }
.auth-actions { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 14px; }
.auth-actions .button { flex: 1 1 auto; min-height: 40px; font-size: 13px; }

@media (max-width: 720px) {
  .auth-card { grid-template-columns: minmax(0, 1fr); width: min(440px, 100%); min-height: 0; }
  .auth-visual { display: none; }
  .auth-body { padding: 34px clamp(22px, 7vw, 36px); }
}
</style>
