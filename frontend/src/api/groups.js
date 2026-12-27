import { request } from './client'

export const listGroups = (params) => request('get', '/groups', { params })
export const createGroup = (data) => request('post', '/groups', { data })
export const getGroup = (id) => request('get', '/groups/' + id)
export const listMembers = (id, params) => request('get', '/groups/' + id + '/members', { params })
export const addMember = (id, username) => request('post', '/groups/' + id + '/members', { data: { username } })
export const listPublications = (id, params) => request('get', '/groups/' + id + '/papers', { params })
export const publishPaper = (id, paperId) => request('post', '/groups/' + id + '/papers', { data: { paperId } })
export const withdrawPaper = (id, paperId) => request('delete', '/groups/' + id + '/papers/' + paperId)
export const readingList = (id, params) => request('get', '/groups/' + id + '/reading-list', { params })
