import { request } from './client'

/** @typedef {{id: string, kind: string, sourceType: string|null, sourceId: string|null, content: string, read: boolean, createdAt: string}} Notification */

export function listNotifications(params) {
  return request('get', '/notifications', { params })
}

export function unreadCount() {
  return request('get', '/notifications/unread-count')
}

export function markRead(notificationId) {
  return request('post', '/notifications/' + notificationId + '/read')
}

export function readAll() {
  return request('post', '/notifications/read-all')
}
