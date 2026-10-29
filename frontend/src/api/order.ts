import type { OrderStatus } from '../domain/enums'
import { requestJson } from './http'
import type { CheckoutConfirmation, CheckoutInput, OrderListItem, Id, Order, Page } from '../domain/types'
export function saveConfirmation(input: CheckoutInput, signal?: AbortSignal) { return requestJson<CheckoutConfirmation>('/api/checkout-confirmations/' + encodeURIComponent(input.confirmationKey), { method: 'PUT', body: input.content, signal }) }
export function fetchConfirmation(key: string, signal?: AbortSignal) { return requestJson<CheckoutConfirmation>('/api/checkout-confirmations/' + encodeURIComponent(key), { signal }) }
export function createOrder(input: CheckoutInput, signal?: AbortSignal) { return requestJson<Order>('/api/orders', { method: 'POST', body: input, signal }) }
export function fetchOrders({ page = 1, pageSize = 10, status = '', overdue }: { page?: number; pageSize?: number; status?: OrderStatus | ''; overdue?: boolean } = {}, signal?: AbortSignal) {
 const params = new URLSearchParams({ page: String(page), pageSize: String(pageSize) })
 if (status) params.set('status', status)
 if (overdue !== undefined) params.set('overdue', String(overdue))
 return requestJson<Page<OrderListItem>>('/api/orders?' + params, { signal })
}
export function fetchOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id), { signal }) }
export function confirmOrderReceipt(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/receipt', { method: 'POST', signal }) }
export function cancelOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/cancellation', { method: 'POST', signal }) }
export function submitOrderReturn(id: Id, tracking: string, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/return', { method: 'POST', body: { tracking: tracking.trim() }, signal }) }
