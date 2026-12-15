<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { Document } from '@element-plus/icons-vue'
import { paperFile } from '../api/papers'

const props = defineProps({ paperId: { type: String, required: true } })
const emit = defineEmits(['loaded'])
const canvas = ref(null)
const ready = ref(false)
const failed = ref(false)
const controller = new AbortController()
let documentTask
let renderTask

onMounted(async () => {
  try {
    const [{ loadPdfDocument }, data] = await Promise.all([
      import('../pdf'),
      paperFile(props.paperId, controller.signal),
    ])
    if (controller.signal.aborted) return
    documentTask = loadPdfDocument(data)
    const pdf = await documentTask.promise
    const page = await pdf.getPage(1)
    if (controller.signal.aborted) return

    const sheet = canvas.value
    const original = page.getViewport({ scale: 1 })
    const viewport = page.getViewport({ scale: 216 / original.width })
    sheet.width = Math.ceil(viewport.width)
    sheet.height = Math.ceil(viewport.height)
    renderTask = page.render({ canvas: sheet, viewport })
    await renderTask.promise
    ready.value = true
    emit('loaded', pdf.numPages)
  } catch {
    if (!controller.signal.aborted) failed.value = true
  } finally {
    await releasePdf()
  }
})

async function releasePdf() {
  if (!documentTask) return
  const task = documentTask
  documentTask = null
  await task.destroy()
}

onBeforeUnmount(() => {
  controller.abort()
  renderTask?.cancel()
  releasePdf()
})
</script>

<template>
  <div class="thumbnail" :class="{ ready }" aria-hidden="true">
    <canvas ref="canvas"></canvas>
    <Document v-if="failed" />
  </div>
</template>

<style scoped>
.thumbnail {
  background: #fff;
  border: 1px solid #e6ddd0;
  width: 100%;
  height: 100%;
  border-radius: 5px;
  box-shadow: 0 2px 7px #49331c13;
  display: grid;
  place-items: center;
  overflow: hidden;
  color: #a59079;
}
canvas { display: none; width: 100%; height: 100%; object-fit: contain; }
.ready canvas { display: block; }
.thumbnail svg { font-size: 23px; }
</style>
