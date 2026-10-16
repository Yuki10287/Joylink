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
  if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
  if (config.url === '/api/cart') return Promise.resolve(response(config, cart))
  if (config.url === '/api/account/addresses') return Promise.resolve(response(config, []))
  return Promise.resolve(response(config, config.url?.startsWith('/api/games') ? page([game]) : page([order])))
 }
})
afterEach(() => { wrapper?.unmount(); wrapper = undefined; disposePinia(pinia); http.defaults.adapter = original })
describe('hash-compatible routes and retained customer pages', () => {
 it.each([SiteView.CATALOG, SiteView.CART, SiteView.ORDERS, SiteView.ACCOUNT])('renders only the requested %s page in the unchanged site shell', async view => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/' + view)
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await router.isReady(); await flushPromises()
  expect(wrapper.find('[aria-label="主导航"]').exists()).toBe(true)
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
  await router.push('/admin'); expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
 })
 it('allows verified admins and removes admin access when the role changes', async () => {
  http.defaults.adapter = async config => response(config, config.url === '/api/account' ? admin : config.url === '/api/cart' ? cart : config.url?.startsWith('/api/games') ? page([game]) : page([order]))
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/admin')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  expect(wrapper.find('.admin-orders').exists()).toBe(true)
  useSessionStore(pinia).currentUser = { ...admin, role: UserRole.CUSTOMER }
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  expect(wrapper.find('.admin-orders').exists()).toBe(false)
 })
 it('clears shared session/cart and navigates to account when a private request returns 401', async () => {
  http.defaults.adapter = async config => response(config, config.url === '/api/account' ? customer : config.url === '/api/cart' ? cart : page([game]))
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
})
