import { requestJson } from './http'
import type { Id, Page, ProfileInput, User } from '../domain/types'

export interface GameVisit { id: Id; gameId: Id; gameName: string; coverUrl: string; occurredAt: string }
export function fetchCustomers(keyword = '', page = 1, signal?: AbortSignal) {
  const params = new URLSearchParams({ keyword, page: String(page), pageSize: '10' })
  return requestJson<Page<User>>('/api/admin/customers?' + params, { signal })
}
export function fetchCustomer(id: Id, signal?: AbortSignal) {
  return requestJson<User>('/api/admin/customers/' + encodeURIComponent(id), { signal })
}
export function updateCustomer(id: Id, input: ProfileInput, signal?: AbortSignal) {
  return requestJson<User>('/api/admin/customers/' + encodeURIComponent(id) + '/profile', {
    method: 'PUT', body: { nickname: input.nickname.trim(), email: input.email.trim() }, signal,
  })
}
export function fetchCustomerVisits(id: Id, query: { page: number; startDate?: string; endDate?: string }, signal?: AbortSignal) {
  const params = new URLSearchParams({ page: String(query.page), pageSize: '10' })
  if (query.startDate) params.set('startDate', query.startDate)
  if (query.endDate) params.set('endDate', query.endDate)
  return requestJson<Page<GameVisit>>('/api/admin/customers/' + encodeURIComponent(id) + '/visits?' + params, { signal })
}
