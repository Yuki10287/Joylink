import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { CanceledError, type AxiosAdapter } from 'axios'
import { ApiError, http, isCancelled, onSessionExpired } from './http'
import { fetchAdminOrders, fetchAdminOrder, fetchShipmentNotice, verifyShipmentMail, retryShipmentMail, shipAdminOrder } from './admin-orders'
import { confirmOrderReceipt, createOrder, saveConfirmation, fetchOrder } from './order'
import { payOrder } from './payment'
import { fetchGames } from './catalog'
import { fetchCurrentUser, login, logout, register } from './auth'
import { addCartItem, updateCart } from './cart'
import { createAddress, fetchAddresses, updateAddress, deleteAddress } from './address'
import { CatalogPlayerRange, ErrorCode, OrderStatus } from '../domain/enums'
import { address, customer, delivery, order, page, rawResponse, rejectResponse, response } from '../test/fixtures'
const original = http.defaults.adapter
beforeEach(() => { document.cookie = 'XSRF-TOKEN=test-token; path=/' })
afterEach(() => { http.defaults.adapter = original; document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/' })
it('使用会话凭据、当前分页字段和目录筛选参数', async () => {
 const urls: string[] = []
 http.defaults.adapter = async config => {
  expect(config.withCredentials).toBe(true); expect(config.withXSRFToken).toBe(true)
  urls.push(config.url ?? ''); return response(config, page([]))
 }
 await fetchAdminOrders({ status: OrderStatus.PENDING_SHIPMENT, page: 2 })
 await fetchGames({ name: 'Switch & 中文', available: true, categoryIds: ['9007199254740993', '42'], languages: ['中文', 'en-US'], playerRanges: [CatalogPlayerRange.ONE_TO_FOUR, CatalogPlayerRange.ONE_TO_EIGHT], pageSize: 12 })
 expect(urls).toEqual(['/api/admin/orders?page=2&pageSize=10&status=PENDING_SHIPMENT', '/api/games?name=Switch+%26+%E4%B8%AD%E6%96%87&available=true&categoryIds=9007199254740993&categoryIds=42&languages=%E4%B8%AD%E6%96%87&languages=en-US&playerRanges=ONE_TO_FOUR&playerRanges=ONE_TO_EIGHT&pageSize=12'])
})
it('发货只提交单号，保留字符串编号和取消信号', async () => {
 const signal = new AbortController().signal
 http.defaults.adapter = async config => {
  expect(config.url).toBe('/api/admin/orders/9007199254740993/shipment')
  expect(config.method).toBe('post'); expect(JSON.parse(config.data)).toEqual({ tracking: 'DEMO-101' })
  expect(config.signal).toBe(signal); return response(config, order)
 }
 await shipAdminOrder('9007199254740993', { tracking: ' DEMO-101 ' }, signal)
})
it('支付和收货直接提交订单编号，不发送旧支付请求号或客户端时间', async () => {
 const paths: string[] = []
 http.defaults.adapter = async config => {
  expect(config.method).toBe('post'); expect(config.data).toBeUndefined()
  paths.push(config.url ?? ''); return response(config, order)
 }
 await payOrder('101'); await confirmOrderReceipt('101')
 expect(paths).toEqual(['/api/orders/101/payment', '/api/orders/101/receipt'])
})
it('邮件读取、核实和重试使用明确的请求编号', async () => {
 const paths: string[] = []
 http.defaults.adapter = async config => {
  paths.push(config.method + ' ' + config.url); expect(config.data).toBeUndefined()
  return response(config, config.method === 'get' ? delivery : delivery.latestAttempt)
 }
 await fetchShipmentNotice('101'); await verifyShipmentMail('101', '201'); await retryShipmentMail('101', '201')
 expect(paths).toEqual(['get /api/admin/orders/101/shipment-notice', 'post /api/admin/orders/101/shipment-notice/attempts/201/verification', 'post /api/admin/orders/101/shipment-notice/attempts/201/retry'])
})
it('使用用户名登录并从账户接口读取身份，注册不自动登录', async () => {
 const calls: string[] = []
 http.defaults.adapter = async config => {
  calls.push(config.method + ' ' + config.url)
  if (config.url === '/api/auth/login') expect(JSON.parse(config.data)).toEqual({ username: 'customer', password: 'password' })
  return response(config, customer)
 }
 await register({ username: 'customer', password: 'password', email: customer.email })
 await login({ username: 'customer', password: 'password' }); await fetchCurrentUser(); await logout()
 expect(calls).toEqual(['post /api/auth/register', 'post /api/auth/login', 'get /api/account', 'post /api/auth/logout'])
})
it('地址和租赁车使用当前路径及请求字段', async () => {
 const calls: Array<[string, unknown]> = []
 http.defaults.adapter = async config => { calls.push([config.method + ' ' + config.url, config.data ? JSON.parse(config.data) : null]); return response(config, null) }
 const input = { recipientName: address.recipientName, phone: address.phone, addressText: address.addressText }
 await createAddress(input); await fetchAddresses(); await updateAddress('1', input); await deleteAddress('1')
 await addCartItem('9007199254740993'); await updateCart(30)
 expect(calls).toEqual([
  ['post /api/account/addresses', input], ['get /api/account/addresses', null], ['put /api/account/addresses/1', input],
  ['delete /api/account/addresses/1', null], ['put /api/cart/items/9007199254740993', null], ['put /api/cart/rental-days', { rentalDays: 30 }],
 ])
})
it('确认和建单携带相同确认标识及完整内容', async () => {
 const input = { confirmationKey: '01234567-89ab-4cde-8fab-0123456789ab', content: { gameIds: ['9007199254740993'], rentalDays: 4, addressId: '1' } }
 const calls: unknown[] = []
 http.defaults.adapter = async config => { calls.push([config.method, config.url, JSON.parse(config.data)]); return response(config, config.method === 'put' ? { ...input, orderId: null } : order) }
 await saveConfirmation(input); await createOrder(input)
 expect(calls).toEqual([['put', '/api/checkout-confirmations/' + input.confirmationKey, input.content], ['post', '/api/orders', input]])
})
it('缺少 CSRF Cookie 时先取凭据，后续写请求复用 Cookie', async () => {
 document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/'
 const paths: string[] = []
 http.defaults.adapter = async config => {
  paths.push(config.url ?? '')
  if (config.url === '/api/auth/csrf') document.cookie = 'XSRF-TOKEN=fresh-token; path=/'
  return response(config, null)
 }
 await logout(); await logout()
 expect(paths).toEqual(['/api/auth/csrf', '/api/auth/logout', '/api/auth/logout'])
})
it('登录后 Cookie 被清除时，下一次写请求重新获取 CSRF', async () => {
 const paths: string[] = []
 http.defaults.adapter = async config => {
  paths.push(config.url ?? '')
  if (config.url === '/api/auth/login') document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/'
  if (config.url === '/api/auth/csrf') document.cookie = 'XSRF-TOKEN=renewed; path=/'
  return response(config, customer)
 }
 await login({ username: 'customer', password: 'password' }); await addCartItem('1')
 expect(paths).toEqual(['/api/auth/login', '/api/auth/csrf', '/api/cart/items/1'])
})
it.each([401, 403, 409, 500])('保留 HTTP %i、服务端错误码、校验详情和 requestId', async status => {
 const errors = [{ field: 'username', message: '用户名格式不正确' }]
 http.defaults.adapter = config => rejectResponse(config, status, { code: ErrorCode.VALIDATION_FAILED, message: '请检查填写内容', errors, requestId: 'saved-request' })
 await expect(fetchOrder('101')).rejects.toMatchObject({ status, code: ErrorCode.VALIDATION_FAILED, errors, requestId: 'saved-request' })
})
it('未知错误码和非 JSON 错误保持失败，代理 HTML 不作为提示', async () => {
 http.defaults.adapter = config => rejectResponse(config, 400, { code: 'FUTURE_CODE', message: 'future' })
 await expect(fetchOrder('101')).rejects.toMatchObject({ code: undefined, serverCode: 'FUTURE_CODE', message: 'future' })
 http.defaults.adapter = config => rejectResponse(config, 502, '<html>Bad gateway</html>')
 await expect(fetchAdminOrder('101')).rejects.toMatchObject({ status: 502, message: '接口返回 HTTP 502' })
})
it.each([{}, { code: 'SUCCESS', data: {} }, { code: 'FAILED', data: order, message: '失败', requestId: 'r' }])('拒绝不符合契约的成功响应 %j', async payload => {
 http.defaults.adapter = async config => rawResponse(config, payload)
 await expect(fetchOrder('101')).rejects.toBeInstanceOf(ApiError)
})
it('会话失效才触发退出，错误密码和 CSRF 拒绝不退出也不重放请求', async () => {
 const expired = vi.fn(), unsubscribe = onSessionExpired(expired)
 try {
  const adapter = vi.fn<AxiosAdapter>(config => rejectResponse(config, 401, { code: ErrorCode.INVALID_CREDENTIALS }))
  http.defaults.adapter = adapter
  await expect(login({ username: 'customer', password: 'wrong' })).rejects.toMatchObject({ code: ErrorCode.INVALID_CREDENTIALS })
  expect(expired).not.toHaveBeenCalled()
  http.defaults.adapter = config => rejectResponse(config, 403, { code: ErrorCode.CSRF_TOKEN_INVALID })
  await expect(payOrder('101')).rejects.toMatchObject({ code: ErrorCode.CSRF_TOKEN_INVALID })
  expect(expired).not.toHaveBeenCalled()
  http.defaults.adapter = config => rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
  await expect(fetchOrder('101')).rejects.toBeInstanceOf(ApiError)
  expect(expired).toHaveBeenCalledTimes(1); expect(adapter).toHaveBeenCalledTimes(1)
 } finally { unsubscribe() }
})
it('网络故障不自动重试发货，主动取消不转为业务错误', async () => {
 const adapter = vi.fn<AxiosAdapter>(async () => { throw new TypeError('network error') })
 http.defaults.adapter = adapter
 await expect(shipAdminOrder('101', { tracking: '101' })).rejects.toThrow('network error')
 expect(adapter).toHaveBeenCalledTimes(1)
 http.defaults.adapter = async () => { throw new CanceledError() }
 expect(isCancelled(await fetchOrder('101').catch((cause: unknown) => cause))).toBe(true)
})

it('HTTP 失败但响应声称 SUCCESS 时仍拒绝，保留关联标识', async () => {
 http.defaults.adapter = config => rejectResponse(config, 500, { code: 'SUCCESS', message: '请求成功', data: order, requestId: 'inconsistent' })
 await expect(fetchOrder('101')).rejects.toMatchObject({ status: 500, requestId: 'inconsistent', message: '接口响应与 HTTP 状态不一致，请刷新核对结果。' })
})
