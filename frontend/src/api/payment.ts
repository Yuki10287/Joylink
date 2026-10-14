import { requestJson } from './http'
import type { Id, PaymentRequest, PaymentResult } from '../domain/types'
export async function payOrder(id: Id, signal?: AbortSignal) {
 const { requestNo } = await fetchPaymentRequest(id, signal)
 return requestJson<PaymentResult>('/api/orders/' + encodeURIComponent(id) + '/payment', { method: 'POST', body: { requestNo }, signal })
}
export function fetchPaymentRequest(id: Id, signal?: AbortSignal) { return requestJson<PaymentRequest>('/api/orders/' + encodeURIComponent(id) + '/payment/request', { signal }) }
