import { requestJson } from './http'
import type { LoginInput, RegisterInput, User, ProfileInput, PasswordInput } from '../domain/types'
export function register(payload: RegisterInput, signal?: AbortSignal) { return requestJson<User>('/api/auth/register', { method: 'POST', body: payload, signal }) }
export function login(payload: LoginInput, signal?: AbortSignal) { return requestJson<User>('/api/auth/login', { method: 'POST', body: payload, signal }) }
export function fetchCurrentUser(signal?: AbortSignal) { return requestJson<User>('/api/account', { signal }) }
export function logout(signal?: AbortSignal) { return requestJson<null>('/api/auth/logout', { method: 'POST', signal }) }
export function updateProfile(payload: ProfileInput, signal?: AbortSignal) { return requestJson<User>('/api/account/profile', { method: 'PUT', body: payload, signal }) }
export function changePassword(payload: PasswordInput, signal?: AbortSignal) { return requestJson<null>('/api/account/password', { method: 'PUT', body: payload, signal }) }
