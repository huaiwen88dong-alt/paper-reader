import axios from 'axios'
import { shallowRef } from 'vue'

export const mockEnabled = import.meta.env.DEV && import.meta.env.VITE_USE_MOCK === 'true'
const sessionKey = mockEnabled ? 'paper-reader-demo-session' : 'paper-reader-session'
export const session = shallowRef(JSON.parse(sessionStorage.getItem(sessionKey) || 'null'))

export async function openDemoSession() {
  if (import.meta.env.DEV && mockEnabled) {
    const { demoSession } = await import('../mock/api.js')
    setSession(demoSession())
    sessionStorage.setItem('paper-reader-demo-started', '1')
  }
}

export function setSession(value) {
  session.value = value
  if (value) {
    sessionStorage.setItem(sessionKey, JSON.stringify(value))
  } else {
    sessionStorage.removeItem(sessionKey)
  }
}

const client = axios.create({ baseURL: '/api/v1', timeout: 15000 })

export async function request(method, url, options = {}) {
  const config = { ...options, method, url }
  config.headers = { ...options.headers }
  const activeSession = session.value
  if (activeSession) {
    config.headers.Authorization = 'Bearer ' + activeSession.token
  }

  try {
    if (import.meta.env.DEV && mockEnabled) {
      const { mockRequest } = await import('../mock/api.js')
      return await mockRequest(config)
    }

    const response = await client.request(config)
    if (config.responseType) return response.data
    if (!response.data || !Object.hasOwn(response.data, 'data')) {
      throw new Error('接口响应格式异常，请检查后端地址与 /api/v1 代理。')
    }
    return response.data.data
  } catch (error) {
    const status = error.response?.status || error.status
    if (status === 401 && activeSession && session.value === activeSession) {
      setSession(null)
      window.dispatchEvent(new Event('session-expired'))
    }

    let body = error.response?.data
    if (config.responseType === 'arraybuffer' && body instanceof ArrayBuffer) {
      try {
        body = JSON.parse(new TextDecoder().decode(body))
      } catch {
        // A proxy can return a non-JSON error page. Fall back to the request error.
        body = null
      }
    }
    const message = body?.message || error.message
    throw Object.assign(new Error(message, { cause: error }), { status })
  }
}
