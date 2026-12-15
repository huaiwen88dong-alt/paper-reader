import { request } from './client'

export const registerUser = (data) => request('post', '/auth/register', { data })
export const login = (data) => request('post', '/auth/login', { data })
export const currentUser = () => request('get', '/users/me')
