const API_BASE_URL = (import.meta.env?.VITE_API_BASE_URL || '').replace(/\/$/, '')

/**
 * 模拟支付接口错误：保留服务端状态码和稳定业务码，供页面区分库存不足、订单状态冲突等情况。
 */
export class PaymentApiError extends Error {
  constructor(status, code, message) {
    super(message || `支付接口返回 HTTP ${status}`)
    this.name = 'PaymentApiError'
    this.status = status
    this.code = code
  }
}

export async function payOrder(orderId, signal) {
  const { requestNo } = await fetchPaymentRequest(orderId, signal)
  return paymentRequest(orderId, '', 'POST', { requestNo }, signal)
}

export async function fetchPaymentRequest(orderId, signal) {
  return paymentRequest(orderId, '/request', 'GET', undefined, signal)
}

async function paymentRequest(orderId, suffix, method, body, signal) {
  const response = await fetch(
    `${API_BASE_URL}/api/orders/${encodeURIComponent(orderId)}/payment${suffix}`,
    {
      method,
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
      },
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'include',
      signal,
    },
  )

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
    throw new PaymentApiError(
      response.status,
      payload?.code,
      payload?.message || `支付接口返回 HTTP ${response.status}`,
    )
  }

  return payload
}
