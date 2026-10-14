import { test } from 'node:test'
import assert from 'node:assert/strict'
import { confirmOrderReceipt, fetchOrder } from './order.js'

const json = (body, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

test('receipt sends only order ID and session, never client time or rental days', async (t) => {
  const signal = new AbortController().signal
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/orders/101/receipt')
    assert.equal(options.method, 'POST')
    assert.equal(options.body, undefined)
    assert.equal(options.credentials, 'include')
    assert.equal(options.signal, signal)
    return json({ status: 'RENTING', receivedAt: '2026-10-12T12:00:00', returnDueAt: '2026-10-15T12:00:00' })
  })
  assert.equal((await confirmOrderReceipt(101, signal)).returnDueAt, '2026-10-15T12:00:00')
})

test('receipt preserves expired session, ownership and state conflict errors', async (t) => {
  for (const [status, code] of [[401, 'AUTHENTICATION_REQUIRED'], [404, 'ORDER_NOT_FOUND'], [409, 'RECEIPT_STATE_CONFLICT']]) {
    t.mock.method(globalThis, 'fetch', async () => json({ code }, status))
    await assert.rejects(confirmOrderReceipt(101), { status, code })
  }
})

test('network failure is not automatically retried and detail can recover saved dates', async (t) => {
  let calls = 0
  t.mock.method(globalThis, 'fetch', async () => { calls++; throw new TypeError('network') })
  await assert.rejects(confirmOrderReceipt(101), TypeError)
  assert.equal(calls, 1)
  t.mock.method(globalThis, 'fetch', async () => json({ status: 'RENTING', receivedAt: '2026-10-12T12:00:00', returnDueAt: '2026-10-15T12:00:00' }))
  assert.equal((await fetchOrder(101)).status, 'RENTING')
})
