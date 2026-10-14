import { requestJson } from './http'
import type { Id, EmailDelivery, Order, OrderSummary, Page, ShipmentInput } from '../domain/types'
import type { OrderStatus } from '../domain/enums'
export function fetchAdminOrders({ status = '', page = 1, size = 10 }: { status?: OrderStatus | ''; page?: number; size?: number } = {}, signal?: AbortSignal) {
 const params = new URLSearchParams({ page: String(page), size: String(size) })
 if (status) params.set('status', status)
 return requestJson<Page<OrderSummary>>('/api/admin/orders?' + params, { signal })
}
export function fetchAdminOrder(id: Id, signal?: AbortSignal) { return requestJson<Order>('/api/admin/orders/' + encodeURIComponent(id), { signal }) }
export function fetchShipmentEmail(id: Id, signal?: AbortSignal) { return requestJson<EmailDelivery>('/api/admin/orders/' + encodeURIComponent(id) + '/shipment-email', { signal }) }
export function sendShipmentEmail(id: Id, signal?: AbortSignal) { return requestJson<EmailDelivery>('/api/admin/orders/' + encodeURIComponent(id) + '/shipment-email', { method: 'POST', signal }) }
export function shipAdminOrder(id: Id, { carrier, trackingNo }: ShipmentInput, signal?: AbortSignal) {
 return requestJson<Order>('/api/admin/orders/' + encodeURIComponent(id) + '/shipment', { method: 'POST', body: { carrier: carrier.trim(), trackingNo: trackingNo.trim() }, signal })
}
