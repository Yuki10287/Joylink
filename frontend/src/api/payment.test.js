import { test } from 'node:test'
import assert from 'node:assert/strict'

const json = (body, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { 'Content-Type': 'application/json' },
})

test('failed payment then fresh page module recovers the server request number', async (t) => {
  const attempts = []
  let requests = 0
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(options.credentials, 'include')
    if (url.endsWith('/request')) {
      requests++
      assert.equal(options.method, 'GET')
      return json({ requestNo: 'legacy-request' })
    }
    assert.equal(options.method, 'POST')
    attempts.push(JSON.parse(options.body).requestNo)
    return attempts.length === 1
      ? json({ code: 'INSUFFICIENT_STOCK', message: 'No stock' }, 409)
      : json({ paymentStatus: 'SUCCESS' })
  })
  const firstPage = await import('./payment.js?page=1')
  await assert.rejects(firstPage.payOrder(101), { code: 'INSUFFICIENT_STOCK' })
  const refreshedPage = await import('./payment.js?page=2')
  assert.equal((await refreshedPage.payOrder(101)).paymentStatus, 'SUCCESS')
  assert.deepEqual(attempts, ['legacy-request', 'legacy-request'])
  assert.equal(requests, 2)
})

test('expired session while fetching request number prevents payment POST', async (t) => {
  let calls = 0
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    calls++
    assert.equal(options.method, 'GET')
    return json({ code: 'AUTHENTICATION_REQUIRED' }, 401)
  })
  const { payOrder } = await import('./payment.js')
  await assert.rejects(payOrder(101), { status: 401, code: 'AUTHENTICATION_REQUIRED' })
  assert.equal(calls, 1)
})
