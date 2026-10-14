const API_BASE_URL = (import.meta.env?.VITE_API_BASE_URL || '').replace(/\/$/, '')

/**
 * 订单接口错误：保留 HTTP 状态码和服务端稳定错误码，供页面显示简短提示。
 */
export class OrderApiError extends Error {
  constructor(status, code, message) {
    super(message || `订单接口返回 HTTP ${status}`)
    this.name = 'OrderApiError'
    this.status = status
    this.code = code
  }
}

export async function requestJson(path, { method = 'GET', body, signal } = {}) {
  const headers = { Accept: 'application/json' }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    credentials: 'include',
    signal,
  })

  if (response.status === 204) {
    return null
  }

  let payload = null
  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    try {
      payload = await response.json()
    } catch {
      payload = null
    }
  }

  if (!response.ok) {
    throw new OrderApiError(
      response.status,
      payload?.code,
      payload?.message || `订单接口返回 HTTP ${response.status}`,
    )
  }

  return payload
}

export function createOrder(addressId, signal) {
  return requestJson('/api/orders', {
    method: 'POST',
    body: { addressId },
    signal,
  })
}

export function fetchOrders(page = 1, size = 10, signal) {
  return requestJson(`/api/orders?page=${page}&size=${size}`, { signal })
}

export function fetchOrder(orderId, signal) {
  return requestJson(`/api/orders/${encodeURIComponent(orderId)}`, { signal })
}

export function confirmOrderReceipt(orderId, signal) {
  return requestJson(`/api/orders/${encodeURIComponent(orderId)}/receipt`, { method: 'POST', signal })
}
