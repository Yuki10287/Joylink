import { afterEach, beforeEach, describe, expect, it, onTestFinished } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createWebHistory } from 'vue-router'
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
  if (config.url === '/api/games/' + game.id) return Promise.resolve(response(config, game))
  return Promise.resolve(response(config, config.url?.startsWith('/api/games') ? page([game]) : page([order])))
 }
})
afterEach(() => { wrapper?.unmount(); wrapper = undefined; disposePinia(pinia); http.defaults.adapter = original })
describe('独立布局、角色入口与顾客页面缓存', () => {

 it('访客可从首页进入卡带库，并通过导航和品牌返回首页', async () => {
  window.history.replaceState(null, '', '/')
  const history = createWebHistory()
  onTestFinished(() => history.destroy())
  const router = createAppRouter(pinia, history)
  await router.push('/')
  wrapper = mount(App, { global: { plugins: [pinia, router], stubs: { transition: false } } }); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.HOME)
  expect(wrapper.get('h1').text()).toBe('下一段冒险，不必买下。')
  expect(wrapper.get('.site-nav a[aria-current="page"]').text()).toBe('首页')
  expect(wrapper.find('.home-library').exists()).toBe(true)
  expect(wrapper.find('.home-rental-process').exists()).toBe(false)
  expect(wrapper.findAll('.site-nav .site-icon')).toHaveLength(3)
  expect(wrapper.find('.filter-form').exists()).toBe(false)
  expect(wrapper.get('.showcase-game').attributes('href')).toBe('/catalog/' + game.id)
  await wrapper.get('.hero-cta').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  expect(wrapper.get('.site-nav a[aria-current="page"]').text()).toBe('卡带库')
  expect(wrapper.find('.home-hero').exists()).toBe(false)
  await wrapper.get('input[type="search"]').setValue('冒险')
  await wrapper.get('.site-nav a[href="/"]').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.HOME)
  await wrapper.get('.showcase-game').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.GAME_DETAIL)
  expect(router.currentRoute.value.params.gameId).toBe(game.id)
  expect(wrapper.text()).toContain(game.description)
  expect(document.querySelector('.el-overlay:not([style*="display: none"]) [role="dialog"]')).toBeNull()
  await wrapper.get('.detail-back').trigger('click'); await flushPromises()
  await expect.poll(() => router.currentRoute.value.name).toBe(SiteView.HOME)
  await flushPromises()
  expect(wrapper.find('.home-hero').exists()).toBe(true)
  await wrapper.get('.hero-cta').trigger('click'); await flushPromises()
  expect((wrapper.get('input[type="search"]').element as HTMLInputElement).value).toBe('冒险')
  await wrapper.get('.site-logo').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.HOME)
 })
 it('首页封面读取失败时显示错误，并允许重新读取', async () => {
  let fail = true
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return fail
    ? rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '展示卡带暂时无法读取' })
    : response(config, page([game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toContain('展示卡带暂时无法读取')
  expect(wrapper.get('.hero-cta').attributes('href')).toBe('/catalog')
  fail = false
  await wrapper.get('[role="alert"] button').trigger('click'); await flushPromises()
  expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  expect(wrapper.get('.showcase-caption').text()).toContain(game.name)
 })
 it.each(['/cart?confirmation=checkout-1', '/orders', '/account', '/admin/catalog', '/admin/password'])('访客直接访问 %s 时进入登录，不加载受限页面或业务数据', async target => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
   paths.push(config.url ?? '')
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return response(config, page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(target)
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe(target)
  expect(wrapper.find('.auth-page').exists()).toBe(true)
  expect(wrapper.find('.customer-site').exists()).toBe(false)
  expect(wrapper.find('.admin-site').exists()).toBe(false)
  expect(paths).toEqual(['/api/account'])
 })
 it.each(['/cart', '/orders?from=menu'])('顾客从 %s 进入登录，失败时保留目的地，成功后返回原页', async target => {
  let successful = false
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   if (config.url === '/api/auth/login') return successful ? response(config, customer) : rejectResponse(config, 401, { code: ErrorCode.INVALID_CREDENTIALS, message: '用户名或密码错误。' })
   if (config.url === '/api/cart') return response(config, cart)
   return response(config, config.url === '/api/account/addresses' ? [] : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(target)
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('customer')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe(target)
  expect(wrapper.text()).toContain('用户名或密码错误')
  successful = true
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.fullPath).toBe(target)
  expect(wrapper.find('.auth-page').exists()).toBe(false)
  expect(wrapper.find('.signin-prompt').exists()).toBe(false)
 })
 it.each([
  { user: customer, redirect: 'https://example.test' },
  { user: customer, redirect: '//example.test' },
  { user: customer, redirect: '/missing' },
  { user: customer, redirect: '/login' },
  { user: customer, redirect: '/register' },
  { user: customer, redirect: '/admin/catalog' },
  { user: admin, redirect: '/cart' },
 ])('拒绝 $user.role 的无效或越权登录返回地址 $redirect', async ({ user, redirect }) => {
  http.defaults.adapter = async config => response(config, config.url === '/api/account' ? user : [])
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push({ name: SiteView.LOGIN, query: { redirect } })
  expect(router.currentRoute.value.name).toBe(user.role === UserRole.ADMIN ? SiteView.ADMIN : SiteView.ACCOUNT)
 })
 it('管理员从目录管理入口登录后回到目录管理', async () => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return response(config, config.url === '/api/auth/login' ? admin : config.url === '/api/admin/categories' ? [] : page([]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/admin/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('admin')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  await expect.poll(() => router.currentRoute.value.name).toBe(SiteView.ADMIN_CATALOG)
  await flushPromises()
 })
 it('访客点击目录的加入按钮直接登录，返回目录后由顾客确认加入', async () => {
  const writes: string[] = []
  http.defaults.adapter = async config => {
   if (config.method === 'post') writes.push(config.url ?? '')
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   if (config.url === '/api/auth/login') return response(config, customer)
   if (config.url === '/api/cart') return response(config, { ...cart, items: [] })
   return response(config, config.url === '/api/categories' ? [] : page([game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  const addButton = wrapper.get('button[aria-label="加入租赁车"]')
  await addButton.trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/catalog')
  expect(writes).toEqual([])
  await wrapper.get('input[name="username"]').setValue('customer')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  expect(writes).toEqual(['/api/auth/login'])
  expect(wrapper.text()).not.toContain('请先登录后加入租赁车')
 })
 it('访客的登录入口进入独立页面，账户地址不能作为登录表单显示', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  expect(wrapper.get('.login-link').attributes('href')).toBe('/login')
  expect(wrapper.find('.account-link').exists()).toBe(false)
  await router.push('/account'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(wrapper.find('.auth-page').exists()).toBe(true)
  expect(wrapper.find('.auth-form').exists()).toBe(true)
  expect(wrapper.find('.site-nav').exists()).toBe(false)
  expect(wrapper.find('.site-footer').exists()).toBe(false)
  expect(wrapper.find('.account-panel').exists()).toBe(false)
  expect(wrapper.get('.auth-back').attributes('href')).toBe('/catalog')
 })
 it('登录与注册通过底部链接切换，页面没有标签栏且不会跨页保留密码', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/login')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  expect(wrapper.get('h1').text()).toBe('登录 JoyLink')
  expect(wrapper.find('[role="tablist"]').exists()).toBe(false)
  expect(wrapper.get('.auth-alternative a').attributes('href')).toBe('/register')
  await wrapper.get('input[name="password"]').setValue('login-password')
  await wrapper.get('.auth-alternative a').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.REGISTER)
  expect(wrapper.get('h1').text()).toBe('创建顾客账户')
  expect(wrapper.find('[role="tablist"]').exists()).toBe(false)
  expect(wrapper.find('.site-nav').exists()).toBe(false)
  expect(wrapper.find('.site-footer').exists()).toBe(false)
  expect(wrapper.find('input[name="email"]').exists()).toBe(true)
  expect((wrapper.get('input[name="password"]').element as HTMLInputElement).value).toBe('')
  expect(wrapper.get('.auth-alternative a').attributes('href')).toBe('/login')
  await wrapper.get('input[name="password"]').setValue('register-password')
  await wrapper.get('.auth-alternative a').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(wrapper.find('input[name="email"]').exists()).toBe(false)
  expect((wrapper.get('input[name="password"]').element as HTMLInputElement).value).toBe('')
  router.back(); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.REGISTER)
  expect((wrapper.get('input[name="password"]').element as HTMLInputElement).value).toBe('')
 })
 it('已登录顾客在目录与订单之间导航时保留筛选', async () => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return response(config, customer)
   if (config.url === '/api/cart') return response(config, cart)
   return response(config, config.url === '/api/categories' ? [] : config.url?.startsWith('/api/games') ? page([game]) : page([order]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[type="search"]').setValue('冒险')
  await router.push('/orders'); await flushPromises()
  router.back(); await flushPromises()
  expect((wrapper.get('input[type="search"]').element as HTMLInputElement).value).toBe('冒险')
 })
 it('离开独立登录页后不缓存凭据', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/login')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('typed_user')
  await wrapper.get('input[name="password"]').setValue('private-password')
  await router.push('/catalog'); await router.push('/login'); await flushPromises()
  expect((wrapper.get('input[name="username"]').element as HTMLInputElement).value).toBe('')
  expect((wrapper.get('input[name="password"]').element as HTMLInputElement).value).toBe('')
 })
 it('顾客登录后进入我的，订单优先显示，资料和地址分别进入', async () => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
   return response(config, config.url === '/api/auth/login' ? customer : config.url === '/api/cart' ? cart : config.url?.startsWith('/api/orders') ? page([]) : [])
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/login')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('input[name="username"]').setValue('customer')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('.auth-form').trigger('submit'); await flushPromises()
  await expect.poll(() => router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
  expect(wrapper.find('.order-shortcuts').exists()).toBe(true)
  expect(wrapper.find('.profile-settings').exists()).toBe(false)
  await wrapper.get('.mine-settings').trigger('click'); await flushPromises()
  expect(wrapper.find('.profile-settings').exists()).toBe(true)
  await wrapper.get('.account-panel .el-button').trigger('click'); await flushPromises()
  await wrapper.get('.mine-services button:first-child').trigger('click'); await flushPromises()
  expect(wrapper.find('.address-panel').exists()).toBe(true)
  expect(wrapper.find('.auth-form').exists()).toBe(false)
  expect(wrapper.find('.auth-page').exists()).toBe(false)
  expect(wrapper.get('.account-link').text()).toBe(customer.nickname)
  expect(wrapper.find('.login-link').exists()).toBe(false)
  await router.push('/login')
  expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
 })
 it.each([customer, admin].flatMap(user => ['/login', '/register'].map(path => ({ user, path }))))('已有 $user.role 会话访问 $path 时进入对应工作页面', async ({ user, path }) => {
  http.defaults.adapter = async config => response(config, config.url === '/api/account' ? user : config.url === '/api/cart' ? cart : [])
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(path)
  expect(router.currentRoute.value.name).toBe(user.role === UserRole.ADMIN ? SiteView.ADMIN : SiteView.ACCOUNT)
 })
 it.each([true, false])('顾客退出登录，成功=%s 时保持对应页面与会话', async success => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/auth/logout')
    return success ? response(config, null) : rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '退出暂时不可用' })
   return response(config, config.url === '/api/account' ? customer : config.url === '/api/cart' ? cart : config.url?.startsWith('/api/orders') ? page([]) : [])
  }
  const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/account')
  wrapper = mount(App, { global: { plugins: [pinia, router] } }); await flushPromises()
  await wrapper.get('.mine-settings').trigger('click'); await flushPromises()
  await wrapper.get('.auth-action').trigger('click'); await flushPromises()
  if (success) {
   expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
   expect(useSessionStore(pinia).currentUser).toBeNull()
   expect(wrapper.find('.profile-settings').exists()).toBe(false)
   await router.push('/account')
   expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  } else {
   expect(router.currentRoute.value.name).toBe(SiteView.ACCOUNT)
   expect(useSessionStore(pinia).currentUser?.id).toBe(customer.id)
   expect(wrapper.text()).toContain('退出暂时不可用')
  }
 })
 it.each([SiteView.CATALOG, SiteView.CART, SiteView.ORDERS])('在顾客布局内显示 %s 页面', async view => {
  http.defaults.adapter = async config => {
   if (config.url === '/api/account') return response(config, customer)
   if (config.url === '/api/cart') return response(config, cart)
   if (config.url === '/api/categories' || config.url === '/api/account/addresses') return response(config, [])
   return response(config, config.url?.startsWith('/api/games') ? page([game]) : page([order]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/' + view)
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await router.isReady(); await flushPromises()
  expect(wrapper.find('[aria-label="顾客端导航"]').exists()).toBe(true)
  expect(wrapper.find('[aria-label="管理端导航"]').exists()).toBe(false)
  expect(wrapper.find('footer').exists()).toBe(false)
  const selectors = { [SiteView.CATALOG]: '.filter-panel', [SiteView.CART]: '.cart-panel', [SiteView.ORDERS]: '.orders-panel' }
  for (const [pageView, selector] of Object.entries(selectors)) expect(wrapper.find(selector).exists()).toBe(pageView === view)
  expect(wrapper.find('.admin-orders').exists()).toBe(false)
 })
 it('redirects unknown paths and refuses admin routes after session verification', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/missing'); expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  await router.push('/admin'); expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  await router.push('/admin/orders'); expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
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
 it('clears shared session/cart and navigates to login when a private request returns 401', async () => {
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
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/catalog')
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
  await router.push('/login')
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
  const rentalButton = wrapper.get('button[aria-label="仅顾客可租赁"]')
  expect(rentalButton.attributes('disabled')).toBeDefined()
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
   expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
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
  await wrapper.findAll('button').find(button => button.text() === '刷新订单')!.trigger('click'); await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/admin/orders')
  expect(wrapper.find('.admin-site').exists()).toBe(false)
  expect(wrapper.text()).toContain('登录状态已失效')
 })
})
