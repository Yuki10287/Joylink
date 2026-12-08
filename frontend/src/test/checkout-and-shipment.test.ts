import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, RouterView } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { ErrorCode, MailAttemptState, OrderStatus } from '../domain/enums'
import type { CheckoutInput } from '../domain/types'
import { address, admin, cart, customer, delivery, order, page, rejectResponse, response } from './fixtures'
import CheckoutPanel from '../views/cart/CheckoutPanel.vue'
import OrdersView from '../views/orders/OrdersView.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
 document.cookie = 'XSRF-TOKEN=test-token; path=/'
 pinia = createPinia(); setActivePinia(pinia)
})
afterEach(() => { wrapper?.unmount(); wrapper = undefined; disposePinia(pinia); http.defaults.adapter = original })

it('建单响应丢失后读取确认结果，不重复建单；刷新保留确认标识', async () => {
 useSessionStore(pinia).currentUser = customer
 let saved: CheckoutInput | undefined
 let createCount = 0
 http.defaults.adapter = async config => {
  if (config.url === '/api/cart') return response(config, cart)
  if (config.url === '/api/account/addresses') return response(config, [address])
  if (config.url?.startsWith('/api/checkout-confirmations/')) {
   if (config.method === 'put') saved = { confirmationKey: config.url.split('/').at(-1)!, content: JSON.parse(config.data) }
   return response(config, { ...saved, orderId: createCount ? order.id : null })
  }
  if (config.url === '/api/orders') {
   createCount++
   throw new TypeError('network interrupted')
  }
  throw new Error('未预期请求：' + config.url)
 }
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/cart')
 wrapper = mount(CheckoutPanel, { global: { plugins: [pinia, router] } })
 await flushPromises()
 await wrapper.get('.order-submit').trigger('click'); await flushPromises()
 expect(createCount).toBe(1)
 expect(router.currentRoute.value.query.confirmation).toBe(saved?.confirmationKey)
 wrapper.unmount()
 wrapper = mount(CheckoutPanel, { global: { plugins: [pinia, router] } })
 await flushPromises()
 expect(router.currentRoute.value.name).toBe('orders')
 expect(router.currentRoute.value.query.created).toBe(order.id)
 expect(createCount).toBe(1)
})

it('租期未选择或游戏不可租时禁用建单', async () => {
 useSessionStore(pinia).currentUser = customer
 http.defaults.adapter = async config => response(config, config.url === '/api/cart' ? { ...cart, rentalDays: null, rentAmount: null, totalAmount: null } : [address])
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/cart')
 wrapper = mount(CheckoutPanel, { global: { plugins: [pinia, router] } })
 await flushPromises()
 expect(wrapper.get('.order-submit').attributes('disabled')).toBeDefined()
 useCartStore(pinia).cart = { ...cart, items: cart.items.map(item => ({ ...item, rentable: false })) }
 await flushPromises()
 expect(wrapper.get('.order-submit').attributes('disabled')).toBeDefined()
})

it('一次建单完成后返回租赁车再次下单，使用新的确认标识', async () => {
 useSessionStore(pinia).currentUser = customer
 const keys: string[] = []
 http.defaults.adapter = async config => {
  if (config.url === '/api/cart') return response(config, cart)
  if (config.url === '/api/account/addresses') return response(config, [address])
  if (config.url?.startsWith('/api/checkout-confirmations/')) {
   const key = config.url.split('/').at(-1)!
   keys.push(key)
   return response(config, { confirmationKey: key, content: JSON.parse(config.data), orderId: null })
  }
  if (config.url === '/api/orders') return response(config, order)
  throw new Error('未预期请求：' + config.url)
 }
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/cart')
 wrapper = mount(CheckoutPanel, { global: { plugins: [pinia, router] } }); await flushPromises()
 await wrapper.get('.order-submit').trigger('click'); await flushPromises()
 expect(router.currentRoute.value.name).toBe('orders')
 await router.push('/cart'); await flushPromises()
 await wrapper.get('.order-submit').trigger('click'); await flushPromises()
 expect(keys).toHaveLength(2)
 expect(keys[0]).not.toBe(keys[1])
})

it('没有收货地址时仍展示费用汇总，提供添加地址入口并禁用建单', async () => {
 useSessionStore(pinia).currentUser = customer
 http.defaults.adapter = async config => response(config, config.url === '/api/cart' ? cart : [])
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/cart')
 wrapper = mount(CheckoutPanel, { global: { plugins: [pinia, router] } })
 await flushPromises()
 expect(wrapper.get('.order-summary').text()).toContain(cart.totalAmount)
 expect(wrapper.get('a[href="/account?section=addresses"]').text()).toBe('添加收货地址')
 expect(wrapper.get('.order-submit').attributes('disabled')).toBeDefined()
})

it('发货返回 503 后只读取已保存订单和通知，不再次发货或发邮件', async () => {
 useSessionStore(pinia).currentUser = admin
 let shipped = false
 const writes: string[] = []
 const shippedOrder = { ...order, status: OrderStatus.SHIPPED, shippingTracking: 'SHIP-101', shippedAt: order.createdAt }
 http.defaults.adapter = async config => {
  if (config.method === 'post') {
   writes.push(config.url ?? ''); shipped = true
   return rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '邮件服务未配置' })
  }
  if (config.url?.includes('/attempts?')) return response(config, page([delivery.latestAttempt]))
  if (config.url?.includes('?')) return response(config, page(shipped ? [] : [{ ...order, status: OrderStatus.PENDING_SHIPMENT }]))
  if (config.url?.endsWith('/shipment-notice')) return response(config, delivery)
  return response(config, shipped ? shippedOrder : { ...order, status: OrderStatus.PENDING_SHIPMENT })
 }
 const adminRouter = createAppRouter(pinia, createMemoryHistory())
 await adminRouter.push('/admin/orders')
 wrapper = mount(RouterView, { global: { plugins: [pinia, adminRouter] } }); await flushPromises()
 await wrapper.get('.admin-order-row').trigger('click'); await expect.poll(() => wrapper!.find('.admin-detail').exists()).toBe(true); await flushPromises()
 await wrapper.get('.admin-shipment-form').trigger('submit'); await flushPromises()
 expect(writes).toHaveLength(0)
 await expect.poll(() => wrapper!.text()).toContain('物流单号长度须为 1～255 个字符。')
 await wrapper.get('.admin-shipment-form input').setValue('SHIP-101')
 await wrapper.get('.admin-shipment-form').trigger('submit'); await flushPromises()
 expect(writes).toEqual(['/api/admin/orders/101/shipment'])
 expect(wrapper.get('.checklist-games img').attributes('src')).toBe(order.games[0]!.coverUrl)
 expect(wrapper.get('.mail-records').attributes('open')).toBeUndefined()
 expect(wrapper.get('.order-records').attributes('open')).toBeUndefined()
 expect(document.querySelector('.el-message')?.textContent).toContain('已核实订单已发货')
 expect(wrapper.text()).toContain('邮件服务未配置')
 expect(wrapper.text()).toContain('核实邮件结果')
 expect(wrapper.text()).not.toContain('重试发货邮件')
})

it('选择全部状态后清除状态请求参数，并保留可见的筛选标签', async () => {
 useSessionStore(pinia).currentUser = admin
 const paths: string[] = []
 http.defaults.adapter = async config => { paths.push(config.url ?? ''); return response(config, page([])) }
 const adminRouter = createAppRouter(pinia, createMemoryHistory())
 await adminRouter.push('/admin/orders')
 wrapper = mount(RouterView, { attachTo: document.body, global: { plugins: [pinia, adminRouter] } }); await flushPromises()
 expect(paths[0]).toContain('status=PENDING_SHIPMENT')
 const allStatuses = wrapper.findAll('.status-filters button').find(button => button.text() === '全部订单')!
 await allStatuses.trigger('click'); await flushPromises()
 expect(paths.at(-1)).toBe('/api/admin/orders?page=1&pageSize=10')
 expect(allStatuses.attributes('aria-pressed')).toBe('true')
 await wrapper.get('input[type="checkbox"]').setValue(true); await flushPromises()
 expect(paths.at(-1)).toContain('overdue=true')
 const returning = wrapper.findAll('.status-filters button').find(button => button.text() === '待验收')!
 await returning.trigger('click'); await flushPromises()
 expect(paths.at(-1)).toBe('/api/admin/orders?page=1&pageSize=10&status=RETURNING')
 expect(returning.attributes('aria-pressed')).toBe('true')
 expect((wrapper.get('input[type="checkbox"]').element as HTMLInputElement).checked).toBe(false)
})

it('收货确认弹层不直接写入，确认后只提交一次并更新订单', async () => {
 useSessionStore(pinia).currentUser = customer
 const writes: string[] = []
 const shipped = { ...order, status: OrderStatus.SHIPPED }
 http.defaults.adapter = async config => {
  if (config.method === 'post') {
   writes.push(config.url ?? '')
   return response(config, { ...shipped, status: OrderStatus.RENTING, receivedAt: order.createdAt, returnDueAt: order.createdAt })
  }
  return response(config, page([shipped]))
 }
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/orders')
 wrapper = mount(OrdersView, { attachTo: document.body, global: { plugins: [pinia, router] } }); await flushPromises()
 const receiveButton = wrapper.findAll('button').find(button => button.text() === '确认收货')!
 await receiveButton.trigger('click'); await flushPromises()
 expect(writes).toHaveLength(0)
 const confirmButton = () => Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find(button => button.textContent?.includes('已收到，开始租期'))
 await expect.poll(confirmButton).toBeDefined()
 confirmButton()!.click(); await flushPromises()
 expect(writes).toEqual(['/api/orders/101/receipt'])
 expect(document.querySelector('.el-message')?.textContent).toContain('已确认收货，租期已开始')
 expect(wrapper.text()).toContain('租赁中')
})

it.each([MailAttemptState.UNKNOWN, MailAttemptState.QUEUED, MailAttemptState.SUBMITTED, MailAttemptState.FAILED])('邮件状态 %s 只开放合法操作', async state => {
 useSessionStore(pinia).currentUser = admin
 const shipped = { ...order, status: OrderStatus.SHIPPED, shippingTracking: 'SHIP-101', shippedAt: order.createdAt }
 http.defaults.adapter = async config => response(config, config.url?.includes('/attempts?') ? page([{ ...delivery.latestAttempt, state }]) : config.url?.includes('?') ? page([shipped]) :
  config.url?.endsWith('/shipment-notice') ? { ...delivery, latestAttempt: { ...delivery.latestAttempt, state } } : shipped)
 const adminRouter = createAppRouter(pinia, createMemoryHistory())
 await adminRouter.push('/admin/orders')
 wrapper = mount(RouterView, { global: { plugins: [pinia, adminRouter] } }); await flushPromises()
 await wrapper.get('.admin-order-row').trigger('click'); await expect.poll(() => wrapper!.find('.admin-detail').exists()).toBe(true); await flushPromises()
 expect(wrapper.text().includes('重试发货邮件')).toBe(state === MailAttemptState.FAILED)
 expect(wrapper.text()).toContain('核实邮件结果')
})
