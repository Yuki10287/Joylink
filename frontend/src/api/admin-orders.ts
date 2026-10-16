import { requestJson } from './http'
import type { Id, MailAttempt, ShipmentNotice, Order, OrderSummary, Page, ShipmentInput } from '../domain/types'
import type { OrderStatus } from '../domain/enums'
export function fetchAdminOrders({ status = '', page = 1, pageSize = 10 }: { status?: OrderStatus | ''; page?: number; pageSize?: number } = {}, signal?: AbortSignal) {
 const params = new URLSearchParams({ page: String(page), pageSize: String(pageSize) })
 if (status) params.set('status', status)
 return requestJson<Page<OrderSummary>>('/api/admin/orders?' + params, { signal })
}
export function fetchAdminOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/admin/orders/' + encodeURIComponent(id), { signal }) }
const noticePath = (id: Id) => '/api/admin/orders/' + encodeURIComponent(id) + '/shipment-notice'
export function fetchShipmentNotice(id: Id, signal?: AbortSignal) { return requestJson<ShipmentNotice>(noticePath(id), { signal }) }
export function verifyShipmentMail(id: Id, attemptId: Id, signal?: AbortSignal) { return requestJson<MailAttempt>(noticePath(id) + '/attempts/' + encodeURIComponent(attemptId) + '/verification', { method: 'POST', signal }) }
export function retryShipmentMail(id: Id, attemptId: Id, signal?: AbortSignal) { return requestJson<MailAttempt>(noticePath(id) + '/attempts/' + encodeURIComponent(attemptId) + '/retry', { method: 'POST', signal }) }
export function shipAdminOrder(id: Id, { tracking }: ShipmentInput, signal?: AbortSignal) {
 return requestJson<Order>('/api/admin/orders/' + encodeURIComponent(id) + '/shipment', { method: 'POST', body: { tracking: tracking.trim() }, signal })
}
export function completeOrderReturn(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/admin/orders/' + encodeURIComponent(id) + '/return-completion', { method: 'POST', signal }) }
