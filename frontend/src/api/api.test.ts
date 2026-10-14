import { afterEach, expect, it, vi } from 'vitest'
import { CanceledError, type AxiosAdapter } from 'axios'
import { ApiError, http, isCancelled, onSessionExpired, requestJson } from './http'
import { fetchAdminOrders, fetchAdminOrder, fetchShipmentEmail, sendShipmentEmail, shipAdminOrder } from './admin-orders'
import { confirmOrderReceipt, fetchOrder } from './order'
import { payOrder } from './payment'
import { fetchGames } from './catalog'
import { ErrorCode, OrderStatus } from '../domain/enums'
import { delivery, order, page, payment, rejectResponse, response } from '../test/fixtures'
const original = http.defaults.adapter
afterEach(() => { http.defaults.adapter = original })
it('sends session credentials with admin filter and pagination', async () => {
 http.defaults.adapter = async config => {
  expect(config.withCredentials).toBe(true)
  expect(config.url).toBe('/api/admin/orders?page=2&size=10&status=PENDING_SHIPMENT')
  return response(config, { ...page([]), page: 2 })
 }
 expect((await fetchAdminOrders({ status: OrderStatus.PENDING_SHIPMENT, page: 2 })).page).toBe(2)
})
it('omits empty status and encodes catalog query values', async () => {
 const urls: string[] = []
 http.defaults.adapter = async config => { urls.push(config.url ?? ''); return response(config, page([])) }
 await fetchAdminOrders()
 await fetchGames({ keyword: 'Switch & 中文', availableOnly: true, categoryId: '' })
 expect(urls).toEqual(['/api/admin/orders?page=1&size=10', '/api/catalog/games?keyword=Switch+%26+%E4%B8%AD%E6%96%87&availableOnly=true'])
})
it('ships only trimmed logistics and forwards AbortController', async () => {
 const signal = new AbortController().signal
 http.defaults.adapter = async config => {
  expect(config.url).toBe('/api/admin/orders/101/shipment')
  expect(config.method).toBe('post')
  expect(JSON.parse(config.data)).toEqual({ carrier: 'Demo', trackingNo: 'DEMO-101' })
  expect(config.signal).toBe(signal)
  return response(config, order)
 }
 await shipAdminOrder(101, { carrier: ' Demo ', trackingNo: ' DEMO-101 ' }, signal)
})
it('receipt sends only order ID without client timestamps or rental days', async () => {
 http.defaults.adapter = async config => {
  expect(config.url).toBe('/api/orders/101/receipt')
  expect(config.method).toBe('post')
  expect(config.data).toBeUndefined()
  return response(config, { ...order, status: OrderStatus.RENTING })
 }
 expect((await confirmOrderReceipt(101)).status).toBe(OrderStatus.RENTING)
})
it('keeps email status and send requests separate without client recipient', async () => {
 const methods: string[] = []
 http.defaults.adapter = async config => {
  expect(config.url).toBe('/api/admin/orders/101/shipment-email'); expect(config.data).toBeUndefined()
  methods.push(config.method ?? ''); return response(config, delivery)
 }
 await fetchShipmentEmail(101); await sendShipmentEmail(101)
 expect(methods).toEqual(['get', 'post'])
})
it.each([401,403,409,500])('retains HTTP %i, business code, message and requestNo', async status => {
 http.defaults.adapter = config => rejectResponse(config, status, { code: ErrorCode.PAYMENT_REQUEST_CONFLICT, message: '服务端提示', requestNo: 'saved-request' })
 await expect(fetchOrder(101)).rejects.toMatchObject({ status, code: ErrorCode.PAYMENT_REQUEST_CONFLICT, message: '服务端提示', requestNo: 'saved-request' })
})
it('retains unknown raw code for diagnostics and handles non-JSON errors', async () => {
 http.defaults.adapter = config => rejectResponse(config,400,{code:'FUTURE_CODE', message:'future'})
 await expect(fetchOrder(101)).rejects.toMatchObject({code:undefined, serverCode:'FUTURE_CODE', message:'future'})
 http.defaults.adapter = config => rejectResponse(config,502,'<html>Bad gateway</html>')
 await expect(fetchAdminOrder(101)).rejects.toMatchObject({status:502, message:'接口返回 HTTP 502'})
})
it('notifies private-session expiry but treats rejected login as a form error', async () => {
 const expired=vi.fn(), unsubscribe=onSessionExpired(expired)
 try {
  http.defaults.adapter=config=>rejectResponse(config,401,{code:ErrorCode.AUTHENTICATION_REQUIRED})
  await expect(requestJson('/api/auth/login',{method:'POST'})).rejects.toBeInstanceOf(ApiError)
  expect(expired).not.toHaveBeenCalled()
  await expect(fetchOrder(101)).rejects.toBeInstanceOf(ApiError)
  expect(expired).toHaveBeenCalledTimes(1)
 } finally { unsubscribe() }
})
it('never retries a failed shipment or reports cancellation as a business error', async () => {
 const adapter=vi.fn<AxiosAdapter>(async()=>{throw new TypeError('network error')})
 http.defaults.adapter=adapter
 await expect(shipAdminOrder(101,{carrier:'Demo',trackingNo:'101'})).rejects.toThrow('network error')
 expect(adapter).toHaveBeenCalledTimes(1)
 const expired=vi.fn(), unsubscribe=onSessionExpired(expired)
 try {
  http.defaults.adapter=async()=>{throw new CanceledError()}
  expect(isCancelled(await fetchOrder(101).catch((cause: unknown)=>cause))).toBe(true)
  expect(expired).not.toHaveBeenCalled()
 } finally { unsubscribe() }
})
it('reuses the saved server payment request number after failure', async () => {
 const attempts:string[]=[]
 let requests=0
 http.defaults.adapter=async config=>{
  if(config.url?.endsWith('/request')){requests++;return response(config,{requestNo:'saved-request'})}
  attempts.push(JSON.parse(config.data).requestNo)
  return attempts.length===1?rejectResponse(config,409,{code:ErrorCode.INSUFFICIENT_STOCK,requestNo:'saved-request'}):response(config,payment)
 }
 await expect(payOrder(101)).rejects.toMatchObject({code:ErrorCode.INSUFFICIENT_STOCK})
 expect((await payOrder(101)).paymentStatus).toBe(payment.paymentStatus)
 expect(requests).toBe(2);expect(attempts).toEqual(['saved-request','saved-request'])
})
it('does not POST payment after request-number failure or cancellation', async () => {
 const adapter=vi.fn<AxiosAdapter>(config=>rejectResponse(config,401,{code:ErrorCode.AUTHENTICATION_REQUIRED}))
 http.defaults.adapter=adapter
 await expect(payOrder(101)).rejects.toMatchObject({status:401});expect(adapter).toHaveBeenCalledTimes(1)
 const controller=new AbortController()
 http.defaults.adapter=async config=>{controller.abort();return response(config,{requestNo:'saved'})}
 await expect(payOrder(101,controller.signal)).rejects.toSatisfy(isCancelled)
})
