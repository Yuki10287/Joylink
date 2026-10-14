import { requestJson } from './http'
import type { Id, Order, OrderSummary, Page } from '../domain/types'
export function createOrder(addressId: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders', { method: 'POST', body: { addressId }, signal }) }
export function fetchOrders(page = 1, size = 10, signal?: AbortSignal) { return requestJson<Page<OrderSummary>>('/api/orders?page=' + page + '&size=' + size, { signal }) }
export function fetchOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id), { signal }) }
export function confirmOrderReceipt(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/receipt', { method: 'POST', signal }) }
