<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Reading } from '@element-plus/icons-vue'
import MarkdownIt from 'markdown-it'
import { comparePapers } from '../api/compare'

const props = defineProps({
  papers: { type: Array, default: () => [] },
})
const emit = defineEmits(['update:open'])
const open = defineModel('open', { type: Boolean, default: false })

const router = useRouter()
const question = ref('')
const pending = ref(false)
const error = ref('')
const result = ref(null)

const markdown = new MarkdownIt({ html: false }).disable('image')
markdown.validateLink = (url) => /^https?:\/\//i.test(url)
markdown.renderer.rules.link_open = (tokens, index, options, _env, renderer) => {
  tokens[index].attrSet('target', '_blank')
  tokens[index].attrSet('rel', 'noopener noreferrer')
  return renderer.renderToken(tokens, index, options)
}

const paperCount = computed(() => props.papers.length)
const allReady = computed(() =>
  paperCount.value >= 2 &&
  paperCount.value <= 5 &&
  props.papers.every((paper) => paper.parseStatus === 'READY' && paper.indexStatus === 'READY'))
const canSubmit = computed(() => allReady.value && !pending.value && Boolean(question.value.trim()))
const evidenceLabel = computed(() => {
  if (result.value?.evidenceStatus === 'INSUFFICIENT') return '论文证据不足'
  if (result.value?.evidenceStatus === 'PARTIAL') return '仅部分内容有论文证据支持'
  return ''
})

function createRequestId() {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  let id = ''
  for (let index = 0; index < bytes.length; index += 1) {
    if (index === 4 || index === 6 || index === 8 || index === 10) id += '-'
    id += bytes[index].toString(16).padStart(2, '0')
  }
  return id
}

async function submit() {
  if (pending.value) return
  const text = question.value.trim()
  if (!text || !allReady.value) return
  pending.value = true
  error.value = ''
  result.value = null
  try {
    result.value = await comparePapers({
      clientRequestId: createRequestId(),
      paperIds: props.papers.map((paper) => paper.id),
      question: text,
    })
  } catch (failure) {
    error.value = failure.message
  } finally {
    pending.value = false
  }
}

function followCitation(item) {
  emit('update:open', false)
  router.push({ name: 'reader', params: { paperId: item.paperId }, query: { page: item.pageNo } })
}
</script>

<template>
  <el-dialog v-model="open" class="paperlark-dialog" title="多论文比较" width="min(760px, calc(100vw - 28px))" align-center append-to-body :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending">
    <div class="compare">
      <div class="compare-papers" aria-label="参与比较的论文">
        <p class="compare-papers-label">比较 {{ paperCount }} 篇论文：</p>
        <ul>
          <li v-for="paper in papers" :key="paper.id">
            <span class="paper-title" :title="paper.title">{{ paper.title }}</span>
            <span class="paper-ready" :class="{ ok: paper.parseStatus === 'READY' && paper.indexStatus === 'READY' }">
              {{ paper.parseStatus === 'READY' && paper.indexStatus === 'READY' ? '可比较' : '未就绪' }}
            </span>
          </li>
        </ul>
        <p v-if="!allReady" class="muted notice">参与比较的论文需全部完成解析与索引后才能提交。</p>
      </div>

      <form class="compare-form" @submit.prevent="submit">
        <label class="field">
          比较问题
          <textarea v-model="question" class="input" maxlength="4000" aria-label="输入比较问题" placeholder="例如：这几篇论文在方法上有哪些异同？" :disabled="pending" />
        </label>
        <div class="button-row">
          <button class="button primary" type="submit" :disabled="!canSubmit">{{ pending ? '生成中…' : '开始比较' }}</button>
        </div>
      </form>

      <div v-if="pending" class="compare-result empty" role="status">正在比较并生成回答…</div>
      <div v-else-if="error" class="compare-result">
        <p class="error" role="alert">{{ error }}</p>
        <button class="button" :disabled="!allReady" @click="submit">重试</button>
      </div>
      <div v-else-if="result" class="compare-result">
        <div class="answer" v-html="markdown.render(result.answer)"></div>
        <p v-if="evidenceLabel" class="muted evidence">{{ evidenceLabel }}</p>
        <ul v-if="result.citations?.length" class="citations">
          <li v-for="item in result.citations" :key="item.citationNo">
            <button type="button" class="citation" @click="followCitation(item)">
              <span>
                <Reading aria-hidden="true" />
                引用 {{ item.citationNo }} · {{ item.title }} · 第 {{ item.pageNo }} 页
                <ArrowRight class="citation-arrow" aria-hidden="true" />
              </span>
              <small>{{ item.excerpt }}</small>
            </button>
          </li>
        </ul>
      </div>
    </div>
    <template #footer>
      <button class="button" type="button" :disabled="pending" @click="emit('update:open', false)">关闭</button>
    </template>
  </el-dialog>
</template>

<style scoped>
.compare { display: grid; gap: 16px; }
.compare-papers { font-size: 13px; }
.compare-papers-label { margin-bottom: 7px; color: var(--muted); }
.compare-papers ul { list-style: none; margin: 0 0 7px; padding: 0; display: grid; gap: 6px; }
.compare-papers li { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 7px 10px; border: 1px solid #eee3d5; border-radius: 8px; background: #fffaf3; }
.paper-title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-weight: 600; }
.paper-ready { flex: none; font-size: 12px; padding: 2px 7px; border-radius: 999px; background: #f5f1eb; color: #9a7a58; }
.paper-ready.ok { background: #e9f2e4; color: #4d7a34; }
.notice { margin: 0; font-size: 12px; }
.compare-form .button-row { justify-content: flex-end; }
.compare-result { border-top: 1px solid var(--line); padding-top: 14px; }
.answer { font-size: 14px; line-height: 1.65; overflow-wrap: anywhere; }
.answer :deep(p) { margin-bottom: 8px; }
.answer :deep(h1), .answer :deep(h2), .answer :deep(h3) { margin: 10px 0 5px; }
.answer :deep(a) { color: var(--accent); text-decoration: underline; }
.answer :deep(pre) { overflow: auto; padding: 10px; border-radius: 8px; background: #f6efe6; }
.answer :deep(code) { background: #f6efe6; padding: 1px 5px; border-radius: 5px; }
.evidence { font-size: 13px; }
.citations { list-style: none; margin: 10px 0 0; padding: 0; display: grid; gap: 8px; }
.citation { width: 100%; display: grid; gap: 7px; text-align: left; border: 1px solid #e9d8c4; background: #faf1e5; color: #583e29; border-radius: 9px; padding: 8px 10px; }
.citation:hover { background: #f2e4d3; }
.citation span { display: flex; align-items: center; gap: 5px; font-size: 13px; font-weight: 700; }
.citation-arrow { margin-left: auto; }
.citation small { font: italic 14px/1.4 Georgia, serif; }
</style>
