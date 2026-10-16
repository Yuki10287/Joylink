import { requestJson } from './http'
import type { Id, Order } from '../domain/types'
export function payOrder(id: Id, signal?: AbortSignal) {
 return requestJson<Order>('/api/orders/' + encodeURIComponent(id) + '/payment', { method: 'POST', signal })
}
