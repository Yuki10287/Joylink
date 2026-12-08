import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createWebHistory, type Router } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { ErrorCode, OrderStatus } from '../domain/enums'
import { admin, customer, game, order, page, rejectResponse, response } from './fixtures'
import App from '../App.vue'

let pinia: Pinia, router: Router, wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  useSessionStore(pinia).currentUser = admin
  window.history.replaceState(null, '', '/')
  router = createAppRouter(pinia, createWebHistory())
})
afterEach(() => {
  wrapper?.unmount(); wrapper = undefined
  router.options.history.destroy()
  disposePinia(pinia)
  http.defaults.adapter = original
  document.body.innerHTML = ''
})
async function start(path: string) {
  await router.push(path)
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  return wrapper
}
function button(text: string) {
  const found = wrapper!.findAll('button').find(item => item.text().trim() === text)
  if (!found) throw new Error('未找到按钮：' + text)
  return found
}

it('客户列表搜索后进入客户和订单，返回保留客户筛选、页码与列表搜索', async () => {
  const paths: string[] = []
  const pending = { ...order, customerId: customer.id, status: OrderStatus.PENDING_SHIPMENT }
  http.defaults.adapter = async config => {
    paths.push(config.url!)
    const url = new URL(config.url!, 'http://test')
    if (url.pathname === '/api/account') return response(config, admin)
    if (url.pathname === '/api/admin/customers') return response(config, { ...page([customer]), page: Number(url.searchParams.get('page')), total: 15 })
    if (url.pathname === '/api/admin/customers/' + customer.id) return response(config, customer)
    if (url.pathname === '/api/admin/orders') return response(config, { ...page([pending]), total: 15, page: Number(url.searchParams.get('page')) })
    if (url.pathname === '/api/admin/orders/' + order.id) return response(config, pending)
    throw new Error('未预期请求：' + config.url)
  }
  const view = await start('/admin/customers?q=顾客&page=2')
  await view.get('.customer-row').trigger('click'); await flushPromises()
  await expect.poll(() => router.currentRoute.value.path).toBe('/admin/customers/' + customer.id)
  await expect.poll(() => view.find('.customer-order-row').exists()).toBe(true)
  await router.replace({ query: { status: OrderStatus.PENDING_SHIPMENT, ordersPage: '2' } }); await flushPromises()
  await view.get('.customer-order-row').trigger('click'); await flushPromises()
  await expect.poll(() => view.text()).toContain('准备发货')
  expect(router.currentRoute.value.params.orderId).toBe(order.id)
  expect(paths.some(path => path.includes('customerId=' + customer.id) && path.includes('page=2'))).toBe(true)
  await button('返回客户记录').trigger('click')
  await expect.poll(() => router.currentRoute.value.path).toBe('/admin/customers/' + customer.id)
  await flushPromises()
  expect(router.currentRoute.value.query.ordersPage).toBe('2')
  expect(router.currentRoute.value.query.status).toBe(OrderStatus.PENDING_SHIPMENT)
  await button('← 返回').trigger('click')
  await expect.poll(() => router.currentRoute.value.path).toBe('/admin/customers')
  await flushPromises()
  expect(router.currentRoute.value.query).toEqual({ q: '顾客', page: '2' })
  expect((view.get('#customer-search').element as HTMLInputElement).value).toBe('顾客')
  expect(view.find('.el-menu-item.is-active').text()).toBe('客户管理')
})

it('资料编辑校验邮箱，失败保留输入，成功只提交昵称邮箱并恢复编辑按钮焦点', async () => {
  let fail = true
  let current = { ...customer }
  const writes: unknown[] = []
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, admin)
    if (config.method === 'put') {
      writes.push(JSON.parse(config.data))
      if (fail) return rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '暂时无法保存资料' })
      current = { ...current, ...JSON.parse(config.data) }
      return response(config, current)
    }
    return response(config, config.url?.startsWith('/api/admin/orders?') ? page([]) : current)
  }
  const view = await start('/admin/customers/' + customer.id)
  await button('编辑资料').trigger('click'); await flushPromises()
  expect(document.activeElement?.id).toBe('customer-nickname')
  await view.get('#customer-nickname').setValue('新昵称')
  await view.get('.customer-edit input[type="email"]').setValue('bad')
  await view.get('.customer-edit').trigger('submit'); await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => view.text()).toContain('请填写有效的邮箱')
  await view.get('.customer-edit input[type="email"]').setValue('new@example.com')
  await view.get('.customer-edit').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('暂时无法保存资料')
  expect((view.get('#customer-nickname').element as HTMLInputElement).value).toBe('新昵称')
  fail = false
  await view.get('.customer-edit').trigger('submit'); await flushPromises()
  expect(writes.at(-1)).toEqual({ nickname: '新昵称', email: 'new@example.com' })
  expect(view.find('.customer-edit').exists()).toBe(false)
  expect(view.get('#customer-title').text()).toBe('新昵称')
  expect(document.activeElement?.textContent?.trim()).toBe('编辑资料')
})

it('浏览记录按需加载，校验日期范围并独立保存两个页签的页码', async () => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
    paths.push(config.url!)
    if (config.url === '/api/account') return response(config, admin)
    if (config.url?.includes('/visits?')) return response(config, { ...page([{ id: '9', gameId: game.id, gameName: game.name, coverUrl: game.coverUrl, occurredAt: '2026-11-02T23:59:59' }]), total: 12 })
    return response(config, config.url?.startsWith('/api/admin/orders?') ? page([]) : customer)
  }
  const view = await start('/admin/customers/' + customer.id + '?ordersPage=2')
  expect(paths.some(path => path.includes('/visits'))).toBe(false)
  await button('浏览记录').trigger('click'); await flushPromises()
  expect(view.get('ul[aria-label="浏览记录"]').text()).toContain(game.name)
  await view.get('#visit-start').setValue('2026-11-03')
  await view.get('#visit-end').setValue('2026-11-02')
  const before = paths.length
  await view.get('.customer-date-filter').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('结束日期不能早于开始日期')
  expect(paths).toHaveLength(before)
  await view.get('#visit-start').setValue('2026-11-01')
  await view.get('.customer-date-filter').trigger('submit'); await flushPromises()
  expect(paths.at(-1)).toContain('startDate=2026-11-01&endDate=2026-11-02')
  expect(router.currentRoute.value.query.ordersPage).toBe('2')
  await button('租赁记录').trigger('click'); await flushPromises()
  expect(paths.at(-1)).toContain('page=2')
  expect(router.currentRoute.value.query.startDate).toBe('2026-11-01')
})

it('客户不存在时显示错误和重试入口，不展示其他客户的数据', async () => {
  http.defaults.adapter = async config => config.url === '/api/account'
    ? response(config, admin) : rejectResponse(config, 404, { code: ErrorCode.RESOURCE_NOT_FOUND, message: '客户不存在' })
  const view = await start('/admin/customers/999')
  expect(view.text()).toContain('客户不存在')
  expect(button('重新读取').exists()).toBe(true)
  expect(view.find('.customer-record-tabs').exists()).toBe(false)
})

it('从客户订单点击后台订单入口后恢复全店订单，不沿用客户筛选', async () => {
  const requests: string[] = []
  const pending = { ...order, status: OrderStatus.PENDING_SHIPMENT }
  http.defaults.adapter = async config => {
    requests.push(config.url!)
    if (config.url === '/api/account') return response(config, admin)
    if (config.url === '/api/admin/orders/' + order.id) return response(config, pending)
    return response(config, page([pending]))
  }
  const view = await start('/admin/orders?customer=' + customer.id + '&orderId=' + order.id)
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  const menu = view.findAll('.el-menu-item').find(item => item.text().trim() === '订单与发货')!
  await menu.trigger('click')
  await expect.poll(() => router.currentRoute.value.fullPath).toBe('/admin/orders')
  await expect.poll(() => requests.filter(path => path.startsWith('/api/admin/orders?')).at(-1)).not.toContain('customerId=')
  expect(view.find('.admin-detail').exists()).toBe(false)
})


it('直接打开订单详情只读取该订单，刷新仍有封面且没有嵌套折叠', async () => {
  const paths: string[] = []
  const pending = { ...order, status: OrderStatus.PENDING_SHIPMENT,
    games: [{ gameId: game.id, gameName: game.name, coverUrl: '/api/media/covers/thumbnails/current.jpg' }] }
  http.defaults.adapter = async config => {
    paths.push(config.url!)
    if (config.url === '/api/account') return response(config, admin)
    if (config.url === '/api/admin/orders/' + order.id) return response(config, pending)
    throw new Error('详情不应读取列表：' + config.url)
  }
  let view = await start('/admin/orders/' + order.id)
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  expect(view.get('.checklist-games img').attributes('src')).toBe(pending.games[0]!.coverUrl)
  expect(view.find('details details').exists()).toBe(false)
  expect(view.findAll('.order-details > details')).toHaveLength(1)
  const detailUrl = router.currentRoute.value.fullPath
  wrapper!.unmount(); wrapper = undefined
  view = await start(detailUrl)
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  expect(view.get('.checklist-games img').attributes('src')).toBe(pending.games[0]!.coverUrl)
  expect(paths.filter(path => path === '/api/admin/orders/' + order.id)).toHaveLength(2)
  expect(paths.some(path => path.startsWith('/api/admin/orders?'))).toBe(false)
})

it('列表进入详情后浏览器返回和前进恢复路径与筛选，不把详情当列表查询', async () => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
    paths.push(config.url!)
    if (config.url === '/api/account') return response(config, admin)
    if (config.url === '/api/admin/orders/' + order.id) return response(config, order)
    return response(config, { ...page([order]), page: 2, total: 15 })
  }
  const source = '/admin/orders?status=all&page=2&overdue=1'
  const view = await start(source)
  await view.get('.admin-order-row').trigger('click')
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  expect(router.currentRoute.value.query.returnTo).toBe(source)
  router.back()
  await expect.poll(() => router.currentRoute.value.fullPath).toBe(source)
  await expect.poll(() => view.find('.admin-list-pane').exists()).toBe(true)
  expect((view.get('input[type="checkbox"]').element as HTMLInputElement).checked).toBe(true)
  router.forward()
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  expect(router.currentRoute.value.params.orderId).toBe(order.id)
  expect(paths.filter(path => path === '/api/admin/orders/' + order.id)).toHaveLength(2)
})

it('不存在的订单显示错误与返回入口，不残留上一个订单', async () => {
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, admin)
    if (config.url === '/api/admin/orders/' + order.id) return response(config, order)
    return rejectResponse(config, 404, { code: ErrorCode.RESOURCE_NOT_FOUND, message: '订单不存在' })
  }
  const view = await start('/admin/orders/' + order.id)
  await expect.poll(() => view.find('.admin-detail').exists()).toBe(true)
  await router.push('/admin/orders/999')
  await expect.poll(() => view.text()).toContain('订单不存在')
  expect(view.find('.admin-detail').exists()).toBe(false)
  expect(button('返回').exists()).toBe(true)
})
