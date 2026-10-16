import { requestJson } from './http'
import type { CheckoutConfirmation, CheckoutInput, Id, Order, OrderSummary, Page } from '../domain/types'
export function saveConfirmation(input: CheckoutInput, signal?: AbortSignal) { return requestJson<CheckoutConfirmation>('/api/checkout-confirmations/' + encodeURIComponent(input.confirmationKey), { method: 'PUT', body: input.content, signal }) }
export function fetchConfirmation(key: string, signal?: AbortSignal) { return requestJson<CheckoutConfirmation>('/api/checkout-confirmations/' + encodeURIComponent(key), { signal }) }
export function createOrder(input: CheckoutInput, signal?: AbortSignal) { return requestJson<Order>('/api/orders', { method: 'POST', body: input, signal }) }
export function fetchOrders(page = 1, pageSize = 10, signal?: AbortSignal) { return requestJson<Page<OrderSummary>>('/api/orders?page=' + page + '&pageSize=' + pageSize, { signal }) }
export function fetchOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id), { signal }) }
export function confirmOrderReceipt(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/receipt', { method: 'POST', signal }) }
