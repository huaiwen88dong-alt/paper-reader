import { onBeforeUnmount, onMounted, ref } from 'vue'
import { getPaper, parseStatus } from './papers'

const processing = ['PENDING', 'PARSING', 'INDEXING']

export function usePaper(paperId) {
  const paper = ref(null)
  const loading = ref(true)
  const error = ref('')
  const accessDenied = ref(false)
  const statusError = ref('')
  const checkingStatus = ref(false)
  let timer
  let disposed = false
  let requestNumber = 0

  function denyAccess(failure) {
    accessDenied.value = failure.status === 403 || failure.status === 404
    if (accessDenied.value) paper.value = null
  }

  async function refreshStatus() {
    if (!paper.value || checkingStatus.value) return
    const active = requestNumber
    clearTimeout(timer)
    checkingStatus.value = true
    try {
      const status = await parseStatus(paperId)
      if (disposed || active !== requestNumber) return
      statusError.value = ''
      Object.assign(paper.value, status)
      schedule()
    } catch (failure) {
      if (disposed || active !== requestNumber) return
      denyAccess(failure)
      if (accessDenied.value) error.value = failure.message
      else statusError.value = failure.message
    } finally {
      if (!disposed && active === requestNumber) checkingStatus.value = false
    }
  }

  function schedule() {
    clearTimeout(timer)
    const { parseStatus: parsed, indexStatus } = paper.value
    if (processing.includes(parsed) || (parsed === 'READY' && processing.includes(indexStatus))) {
      timer = setTimeout(refreshStatus, 2500)
    }
  }

  async function load() {
    const active = ++requestNumber
    clearTimeout(timer)
    error.value = ''
    accessDenied.value = false
    statusError.value = ''
    checkingStatus.value = false
    loading.value = true
    try {
      const result = await getPaper(paperId)
      if (disposed || active !== requestNumber) return
      paper.value = result
      schedule()
    } catch (failure) {
      if (disposed || active !== requestNumber) return
      denyAccess(failure)
      error.value = failure.message
    } finally {
      if (!disposed && active === requestNumber) loading.value = false
    }
  }

  onMounted(load)
  onBeforeUnmount(() => {
    disposed = true
    clearTimeout(timer)
  })

  return { paper, loading, error, accessDenied, statusError, checkingStatus, load, refreshStatus }
}
