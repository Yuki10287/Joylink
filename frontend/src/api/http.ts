import axios, { type Method } from 'axios'
import { ErrorCode } from '../domain/enums'

export class ApiError extends Error {
 constructor(public readonly status: number, public readonly code: ErrorCode | undefined,
   message: string, public readonly requestNo?: string, public readonly serverCode?: string) {
  super(message)
  this.name = 'ApiError'
 }
}
function record(value: unknown): Record<string, unknown> {
 return typeof value === 'object' && value !== null ? value as Record<string, unknown> : {}
}
function parseCode(value: unknown): ErrorCode | undefined {
 return Object.values(ErrorCode).find(code => code === value)
}
export function asError(cause: unknown): Error {
 return cause instanceof Error ? cause : new Error('请求暂时无法完成。')
}
export function isCancelled(cause: unknown): boolean {
 return axios.isCancel(cause) || (cause instanceof Error && cause.name === 'AbortError')
}

export const http = axios.create({
 baseURL: (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, ''),
 withCredentials: true,
 headers: { Accept: 'application/json' },
})
const expiredListeners = new Set<() => void>()
export function onSessionExpired(listener: () => void): () => void {
 expiredListeners.add(listener)
 return () => expiredListeners.delete(listener)
}
http.interceptors.response.use(response => response, (cause: unknown) => {
 if (axios.isCancel(cause)) return Promise.reject(cause)
 if (!axios.isAxiosError(cause) || !cause.response) return Promise.reject(asError(cause))
 const payload = record(cause.response.data)
 const code = parseCode(payload.code)
 const error = new ApiError(cause.response.status, code,
  typeof payload.message === 'string' ? payload.message : '接口返回 HTTP ' + cause.response.status,
  typeof payload.requestNo === 'string' ? payload.requestNo : undefined,
  typeof payload.code === 'string' ? payload.code : undefined)
 // A rejected login is a form error, not an expired authenticated session.
 const path = cause.config?.url
 if (error.status === 401 && path !== '/api/auth/login' && path !== '/api/auth/register' && path !== '/api/auth/me') {
  expiredListeners.forEach(listener => listener())
 }
 return Promise.reject(error)
})

interface RequestOptions { method?: Method; body?: unknown; signal?: AbortSignal }
export async function requestJson<T>(path: string, { method = 'GET', body, signal }: RequestOptions = {}): Promise<T> {
 const response = await http.request<T>({ url: path, method, data: body, signal })
 return response.data
}
