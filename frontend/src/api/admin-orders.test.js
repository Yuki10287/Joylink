import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fetchAdminOrders, fetchAdminOrder, shipAdminOrder, fetchShipmentEmail, sendShipmentEmail } from './admin-orders.js'

const json = (body, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { 'Content-Type': 'application/json' },
})

test('shipment email uses separate status and send requests without client recipient', async (t) => {
  const methods = []
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/admin/orders/101/shipment-email')
    assert.equal(options.credentials, 'include')
    assert.equal(options.body, undefined)
    methods.push(options.method)
    return json({ status: 'FAILED', configured: true, attemptCount: 1 })
  })
  await fetchShipmentEmail(101)
  assert.equal((await sendShipmentEmail(101)).status, 'FAILED')
  assert.deepEqual(methods, ['GET', 'POST'])
})

test('admin list sends filter, page and session cookie', async (t) => {
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/admin/orders?page=2&size=10&status=PENDING_SHIPMENT')
    assert.equal(options.credentials, 'include')
    assert.equal(options.method, 'GET')
    return json({ items: [], total: 11, page: 2, size: 10 })
  })
  assert.equal((await fetchAdminOrders({ status: 'PENDING_SHIPMENT', page: 2 })).page, 2)
})

test('all statuses omits empty status and detail escapes order id', async (t) => {
  const urls = []
  t.mock.method(globalThis, 'fetch', async (url) => { urls.push(url); return json({}) })
  await fetchAdminOrders()
  await fetchAdminOrder('1/2')
  assert.deepEqual(urls, ['/api/admin/orders?page=1&size=10', '/api/admin/orders/1%2F2'])
})

test('shipment submits only trimmed logistics and forwards cancellation', async (t) => {
  const controller = new AbortController()
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/admin/orders/101/shipment')
    assert.equal(options.method, 'POST')
    assert.equal(options.credentials, 'include')
    assert.equal(options.signal, controller.signal)
    assert.deepEqual(JSON.parse(options.body), { carrier: 'Demo', trackingNo: 'DEMO-101' })
    return json({ status: 'SHIPPED' })
  })
  assert.equal((await shipAdminOrder(101, { carrier: ' Demo ', trackingNo: ' DEMO-101 ', adminId: 99 }, controller.signal)).status, 'SHIPPED')
})

test('authorization and conflict errors retain server status and code', async (t) => {
  for (const [status, code] of [[401,'AUTHENTICATION_REQUIRED'], [403,'ADMIN_REQUIRED'], [409,'SHIPMENT_STATE_CONFLICT']]) {
    t.mock.method(globalThis, 'fetch', async () => json({ code }, status))
    await assert.rejects(shipAdminOrder(101,{ carrier: 'Demo', trackingNo: '101' }), { status, code })
  }
})

test('network failure is not silently retried as a second shipment', async (t) => {
  let calls = 0
  t.mock.method(globalThis, 'fetch', async () => { calls++; throw new TypeError('network error') })
  await assert.rejects(shipAdminOrder(101,{ carrier: 'Demo', trackingNo: '101' }), TypeError)
  assert.equal(calls, 1)
})
