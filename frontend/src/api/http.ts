import axios, { type Method } from 'axios'
import { ErrorCode } from '../domain/enums'
import type { ApiResponse, ValidationError } from '../domain/types'

export class ApiError extends Error {
 constructor(public readonly status: number, public readonly code: ErrorCode | undefined,
   message: string, public readonly requestId?: string, public readonly serverCode?: string,
   public readonly errors: ValidationError[] = []) {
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
 withXSRFToken: true,
 headers: { Accept: 'application/json' },
})
let csrfRequest: Promise<null> | undefined
http.interceptors.request.use(async config => {
 if (!['get', 'head', 'options'].includes(config.method ?? 'get') &&
     !document.cookie.split(';').some(cookie => /^XSRF-TOKEN=.+/.test(cookie.trim()))) {
  csrfRequest ??= requestJson<null>('/api/auth/csrf').finally(() => { csrfRequest = undefined })
  await csrfRequest
 }
 return config
})
const expiredListeners = new Set<() => void>()
export function onSessionExpired(listener: () => void): () => void {
 expiredListeners.add(listener)
 return () => expiredListeners.delete(listener)
}
http.interceptors.response.use(response => response, (cause: unknown) => {
 if (axios.isCancel(cause)) return Promise.reject(cause)
 if (!axios.isAxiosError(cause)) return Promise.reject(asError(cause))
 if (!cause.response) return Promise.reject(new ApiError(0, undefined,
  cause.code === 'ECONNABORTED' || cause.code === 'ETIMEDOUT' ? '请求超时，请核对结果后再操作。' : '无法连接服务，请检查网络后重试。'))
 const payload = record(cause.response.data)
 const code = parseCode(payload.code)
 const errors = Array.isArray(payload.errors) ? payload.errors.filter((item): item is ValidationError =>
  typeof item === 'object' && item !== null && typeof item.field === 'string' && typeof item.message === 'string') : []
 const error = new ApiError(cause.response.status, code,
  payload.code === 'SUCCESS' ? '接口响应与 HTTP 状态不一致，请刷新核对结果。' :
   typeof payload.code === 'string' && typeof payload.message === 'string' ? payload.message : '接口返回 HTTP ' + cause.response.status,
  typeof payload.requestId === 'string' ? payload.requestId : undefined,
  typeof payload.code === 'string' ? payload.code : undefined, errors)
 if (error.status === 401 && code !== ErrorCode.INVALID_CREDENTIALS) {
  expiredListeners.forEach(listener => listener())
 }
 return Promise.reject(error)
})

interface RequestOptions { method?: Method; body?: unknown; signal?: AbortSignal }
export async function requestJson<T>(path: string, { method = 'GET', body, signal }: RequestOptions = {}): Promise<T> {
 const response = await http.request<ApiResponse<T>>({ url: path, method, data: body, signal })
 const payload = record(response.data)
 if (payload.code !== 'SUCCESS' || !Object.hasOwn(payload, 'data') ||
     typeof payload.requestId !== 'string' || typeof payload.message !== 'string') {
  throw new ApiError(response.status, undefined, '接口响应格式不符合约定，请刷新核对结果。')
 }
 return response.data.data
}
