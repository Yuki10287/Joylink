import { requestJson } from './http'
import type { LoginInput, RegisterInput, User } from '../domain/types'
export function register(payload: RegisterInput, signal?: AbortSignal) { return requestJson<User>('/api/auth/register', { method: 'POST', body: payload, signal }) }
export function login(payload: LoginInput, signal?: AbortSignal) { return requestJson<User>('/api/auth/login', { method: 'POST', body: payload, signal }) }
export function fetchCurrentUser(signal?: AbortSignal) { return requestJson<User>('/api/account', { signal }) }
export function logout(signal?: AbortSignal) { return requestJson<null>('/api/auth/logout', { method: 'POST', signal }) }
