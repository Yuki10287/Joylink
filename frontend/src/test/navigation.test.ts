import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { SiteView, ErrorCode, UserRole } from '../domain/enums'
import { customer, admin, cart, game, order, page, rejectResponse, response } from './fixtures'
import App from '../App.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
 document.cookie = 'XSRF-TOKEN=test-token; path=/'
 pinia = createPinia(); setActivePinia(pinia)
 http.defaults.adapter = config => {
  if (config.url === '/api/categories') return Promise.resolve(response(config, []))
  if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
  if (config.url === '/api/cart') return Promise.resolve(response(config, cart))
  if (config.url === '/api/account/addresses') return Promise.resolve(response(config, []))
  return Promise.resolve(response(config, config.url?.startsWith('/api/games') ? page([game]) : page([order])))
 }
})
afterEach(() => { wrapper?.unmount(); wrapper = undefined; disposePinia(pinia); http.defaults.adapter = original })
describe('独立布局、角色入口与顾客页面缓存', () => {
 it.each([SiteView.CATALOG, SiteView.CART, SiteView.ORDERS, SiteView.ACCOUNT])('在顾客布局内显示 %s 页面', async view => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/' + view)
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await router.isReady(); await flushPromises()
  expect(wrapper.find('[aria-label="顾客端导航"]').exists()).toBe(true)
  expect(wrapper.find('[aria-label="管理端导航"]').exists()).toBe(false)
  expect(wrapper.find('.site-footer').exists()).toBe(true)
  const selectors = { [SiteView.CATALOG]: '.filter-panel', [SiteView.CART]: '.cart-panel', [SiteView.ORDERS]: '.orders-panel', [SiteView.ACCOUNT]: '.auth-panel' }
  for (const [pageView, selector] of Object.entries(selectors)) expect(wrapper.find(selector).exists()).toBe(pageView === view)
  expect(wrapper.find('.admin-orders').exists()).toBe(false)
 })
 it('preserves catalog filter and account form values when going back', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  await wrapper.get('input[type="search"]').setValue('冒险')
  await router.push('/account'); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('typed_user')
  router.back(); await flushPromises()
  expect((wrapper.get('input[type="search"]').element as HTMLInputElement).value).toBe('冒险')
  router.forward(); await flushPromises()
  expect((wrapper.get('input[name="username"]').element as HTMLInputElement).value).toBe('typed_user')
 })
 it('redirects unknown paths and refuses admin routes after session verification', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/missing'); expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  await router.push('/admin'); expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
  await router.push('/admin/orders'); expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
 })
 it('allows verified admins and removes admin access when the role changes', async () => {
  http.defaults.adapter = async config => response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? admin : config.url === '/api/cart' ? cart : config.url?.startsWith('/api/games') ? page([game]) : page([order]))
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/admin')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  expect(wrapper.find('.admin-orders').exists()).toBe(true)
  expect(router.currentRoute.value.path).toBe('/admin/orders')
  expect(wrapper.find('[aria-label="管理端导航"]').exists()).toBe(true)
  expect(wrapper.find('.site-nav').exists()).toBe(false)
  expect(wrapper.find('.site-footer').exists()).toBe(false)
  expect(wrapper.text()).not.toContain('继续挑选卡带')
  useSessionStore(pinia).currentUser = { ...admin, role: UserRole.CUSTOMER }
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  expect(wrapper.find('.admin-orders').exists()).toBe(false)
 })
 it('clears shared session/cart and navigates to account when a private request returns 401', async () => {
  http.defaults.adapter = async config => response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? customer : config.url === '/api/cart' ? cart : page([game]))
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  const cartStore = useCartStore(pinia)
  expect(cartStore.cartItemCount).toBe(1)
  http.defaults.adapter = config => config.url === '/api/cart'
   ? rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   : Promise.resolve(response(config, []))
  await cartStore.loadCart(); await flushPromises()
  expect(useSessionStore(pinia).currentUser).toBeNull()
  expect(cartStore.cart).toBeNull()
  expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
  expect(wrapper.text()).toContain('登录状态已失效')
 })
 it('顾客直达后台时返回目录，不读取管理订单', async () => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
   if (config.url === '/api/categories') return response(config, [])
   paths.push(config.url ?? '')
   return response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? customer : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/admin/orders')
  expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  expect(paths).toEqual(['/api/account'])
 })
 it('管理员从共用登录页登录后进入后台，仍可查看公开目录', async () => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/categories') return response(config, [])
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return response(config, config.url === '/api/auth/login' ? admin : config.url?.startsWith('/api/games') ? page([game]) : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/account')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('admin')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  await expect.poll(() => router.currentRoute.value.path).toBe('/admin/orders')
  expect(wrapper.find('.admin-site').exists()).toBe(true)
  await router.push('/catalog'); await flushPromises()
  expect(wrapper.find('.customer-site').exists()).toBe(true)
  expect(wrapper.get('.account-link').text()).toContain('进入管理后台')
  expect(wrapper.get('.site-nav').text()).not.toContain('租赁车')
  expect(wrapper.get('.site-nav').text()).not.toContain('我的订单')
  const rentalButton = wrapper.findAll('button').find(button => button.text() === '仅顾客可租赁')
  expect(rentalButton?.attributes('disabled')).toBeDefined()
  await router.push('/orders')
  expect(router.currentRoute.value.name).toBe(SiteView.ADMIN)
 })
 it.each(['/cart', '/orders', '/account'])('管理员刷新 %s 时恢复到管理端', async path => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
   if (config.url === '/api/categories') return response(config, [])
   paths.push(config.url ?? '')
   return response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? admin : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(path)
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await expect.poll(() => router.currentRoute.value.path).toBe('/admin/orders')
  expect(wrapper.find('.admin-site').exists()).toBe(true)
  expect(paths.some(url => url.startsWith('/api/cart') || url.startsWith('/api/orders') || url.startsWith('/api/account/addresses'))).toBe(false)
 })
 it.each([true, false])('后台退出登录，成功=%s 时保持对应的会话和页面', async success => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/categories') return response(config, [])
   if (config.url === '/api/auth/logout') return success ? response(config, null) : rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '退出暂时不可用' })
   return response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? admin : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/admin')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('.admin-header button').trigger('click'); await flushPromises()
  if (success) {
   expect(useSessionStore(pinia).currentUser).toBeNull()
   expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
   router.back(); await flushPromises()
   expect(wrapper.find('.admin-site').exists()).toBe(false)
  } else {
   expect(useSessionStore(pinia).currentUser?.role).toBe(UserRole.ADMIN)
   expect(wrapper.find('.admin-site').exists()).toBe(true)
   expect(wrapper.text()).toContain('退出暂时不可用')
  }
 })
 it('后台请求发现会话失效后清空管理页面并进入登录', async () => {
  let expired = false
  http.defaults.adapter = async config => {
   if (config.url === '/api/categories') return response(config, [])
   if (expired) return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return response(config, config.url === '/api/categories' ? [] : config.url === '/api/account' ? admin : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/admin/orders')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  expired = true
  await wrapper.get('.admin-toolbar').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
  expect(wrapper.find('.admin-site').exists()).toBe(false)
  expect(wrapper.text()).toContain('登录状态已失效')
 })
})
