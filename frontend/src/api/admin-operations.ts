import { requestJson } from './http'
import type { Page } from '../domain/types'
import type { OperationLog, OperationLogQuery, OrderStatistics } from '../domain/operations'

export function fetchStatistics(signal?: AbortSignal) {
  return requestJson<OrderStatistics>('/api/admin/statistics', { signal })
}
export function fetchOperationLogs(
  { page = 1, action, entityType, entityId, result }: OperationLogQuery = {},
  signal?: AbortSignal,
) {
  const params = new URLSearchParams({ page: String(page), pageSize: '10' })
  if (action) params.set('action', action)
  if (entityType) params.set('entityType', entityType)
  if (entityId) params.set('entityId', entityId)
  if (result) params.set('result', result)
  return requestJson<Page<OperationLog>>('/api/admin/operation-logs?' + params, { signal })
}
