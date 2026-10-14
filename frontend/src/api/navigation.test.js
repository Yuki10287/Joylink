import test from 'node:test'
import assert from 'node:assert/strict'
import { allowedView, siteViews, viewFromHash } from './navigation.js'

test('site pages are addressable by hash and unknown paths return to catalog', () => {
  for (const view of siteViews) assert.equal(viewFromHash(`#/${view}`), view)
  assert.equal(viewFromHash(''), 'catalog')
  assert.equal(viewFromHash('#/missing'), 'catalog')
})

test('admin view waits for session verification and requires administrator role', () => {
  assert.equal(allowedView('admin', null, true), 'admin')
  assert.equal(allowedView('admin', null, false), 'catalog')
  assert.equal(allowedView('admin', { role: 'CUSTOMER' }), 'catalog')
  assert.equal(allowedView('admin', { role: 'ADMIN' }), 'admin')
})

test('public page navigation remains available after logout', () => {
  for (const view of ['catalog', 'cart', 'orders', 'account']) assert.equal(allowedView(view, null), view)
  assert.equal(allowedView('unknown', { role: 'ADMIN' }), 'catalog')
})
