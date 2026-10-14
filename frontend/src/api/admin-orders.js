import { requestJson } from './order.js'

export function fetchAdminOrders({ status = '', page = 1, size = 10 } = {}, signal) {
  const params = new URLSearchParams({ page, size })
  if (status) params.set('status', status)
  return requestJson(`/api/admin/orders?${params}`, { signal })
}

export function fetchAdminOrder(id, signal) {
  return requestJson(`/api/admin/orders/${encodeURIComponent(id)}`, { signal })
}

export function fetchShipmentEmail(id, signal) {
  return requestJson(`/api/admin/orders/${encodeURIComponent(id)}/shipment-email`, { signal })
}

export function sendShipmentEmail(id, signal) {
  return requestJson(`/api/admin/orders/${encodeURIComponent(id)}/shipment-email`, { method: 'POST', signal })
}

export function shipAdminOrder(id, { carrier, trackingNo }, signal) {
  return requestJson(`/api/admin/orders/${encodeURIComponent(id)}/shipment`, {
    method: 'POST', body: { carrier: carrier.trim(), trackingNo: trackingNo.trim() }, signal,
  })
}
