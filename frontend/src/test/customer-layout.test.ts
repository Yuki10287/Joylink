import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { OrderStatus } from '../domain/enums'
import { cart, customer, deferred, game, order, page, rejectResponse, response } from './fixtures'
import type { Order, OrderListItem } from '../domain/types'
import App from '../App.vue'
import OrderCartridges from '../components/OrderCartridges.vue'

let pinia: Pinia, wrapper: VueWrapper | undefined
const original = http.defaults.adapter
let orderQueries: string[]
beforeEach(() => {
  pinia = createPinia()
  orderQueries = []
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, cart)
    if (config.url?.startsWith('/api/orders?')) { orderQueries.push(config.url); return response(config, page([order])) }
    return response(config, config.url?.startsWith('/api/games') ? page([game]) : [])
  }
})
afterEach(() => { wrapper?.unmount(); disposePinia(pinia); http.defaults.adapter = original; vi.restoreAllMocks(); document.body.innerHTML = '' })
async function start(path: string) {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(path)
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  return router
}
it('租赁车在当前目录打开，关闭保留搜索和路由，进入结算才切换页面', async () => {
  const router = await start('/catalog')
  await wrapper!.get('input[type="search"]').setValue('冒险')
  await wrapper!.get('.cart-float').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/catalog')
  expect(document.querySelector('.cart-drawer .cart-item')?.textContent).toContain(game.name)
  expect(document.querySelector('.cart-drawer .order-submit')).toBeNull()
  document.querySelector<HTMLButtonElement>('.drawer-footer-note .el-button')!.click(); await flushPromises()
  expect((wrapper!.get('input[type="search"]').element as HTMLInputElement).value).toBe('冒险')
  await wrapper!.get('.cart-float').trigger('click'); await flushPromises()
  document.querySelector<HTMLButtonElement>('.drawer-summary .el-button')!.click(); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/cart')
  expect(useCartStore(pinia).drawerOpen).toBe(false)
  expect(wrapper!.get('h1').text()).toBe('确认订单')
})
it('我的状态图标按既有状态向服务端筛选，重置分页并高亮对应入口', async () => {
  await start('/account')
  expect(wrapper!.findAll('.order-shortcuts button')).toHaveLength(5)
  await wrapper!.get('.order-shortcuts button:nth-child(4)').trigger('click'); await flushPromises()
  const query = new URL(orderQueries.at(-1)!, 'http://localhost').searchParams
  expect(query.get('status')).toBe(OrderStatus.RENTING)
  expect(query.get('page')).toBe('1')
  expect(wrapper!.get('.order-shortcuts button[aria-pressed="true"]').text()).toBe('待寄回')
  expect(wrapper!.get('.site-nav a.is-current').text()).toBe('我的')
})
it('会话失效关闭已展开租赁车并清空私人内容', async () => {
  const router = await start('/catalog')
  await wrapper!.get('.cart-float').trigger('click'); await flushPromises()
  useSessionStore(pinia).clear(true)
  await flushPromises()
  expect(useCartStore(pinia).drawerOpen).toBe(false)
  expect(useCartStore(pinia).cart).toBeNull()
  expect(router.currentRoute.value.path).toBe('/login')
  expect(document.querySelector('.cart-drawer .cart-item')).toBeNull()
})

it.each([1, 2, 3, 5])('订单包含 %i 款时按真实封面叠放，最多三张并保留总数', count => {
  const games = Array.from({ length: count }, (_, index) => ({ gameId: String(index), gameName: `快照游戏 ${index}`, coverUrl: `/cover-${index}.jpg` }))
  wrapper = mount(OrderCartridges, { props: { games } })
  expect(wrapper.findAll('.order-cartridge')).toHaveLength(Math.min(count, 3))
  expect(wrapper.get('.order-cartridge-count').text()).toBe(`${count} 款卡带`)
  expect(wrapper.get('[aria-label]').attributes('aria-label')).toBe(`本订单共 ${count} 款卡带`)
  expect(wrapper.findAllComponents({ name: 'GameCover' }).map(cover => cover.props('src'))).toEqual(games.slice(0, 3).map(game => game.coverUrl))
})

it('我的默认只展示最近两单，全部订单和历史筛选可进入，详情响应不丢失叠放封面', async () => {
  const entries = Array.from({ length: 5 }, (_, index) => ({ ...order, id: String(101 + index) }))
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, cart)
    if (config.url?.startsWith('/api/orders?')) { orderQueries.push(config.url); return response(config, page(entries)) }
    if (config.url === '/api/orders/101') {
      const { games, ...detail } = order
      return response(config, detail)
    }
    return response(config, [])
  }
  await start('/account')
  expect(wrapper!.findAll('.order-card')).toHaveLength(2)
  expect(wrapper!.find('.orders-toolbar').exists()).toBe(false)
  expect(wrapper!.find('.auth-action').exists()).toBe(false)
  await wrapper!.get('.order-detail-toggle').trigger('click'); await flushPromises()
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(2)
  expect(wrapper!.get('.order-game-names').text()).toBe(game.name)
  await wrapper!.get('.order-hub-heading .el-button').trigger('click'); await flushPromises()
  expect(wrapper!.findAll('.order-card')).toHaveLength(5)
  expect(wrapper!.find('.orders-toolbar .el-select').exists()).toBe(false)
  await wrapper!.get('.order-history-filters .el-button:nth-child(2)').trigger('click'); await flushPromises()
  expect(orderQueries.at(-1)).toContain('status=COMPLETED')
  await wrapper!.get('.order-list-heading .el-button').trigger('click'); await flushPromises()
  expect(wrapper!.findAll('.order-card')).toHaveLength(2)
})

function multipleCartridges(): Order & OrderListItem {
  const items = Array.from({ length: 5 }, (_, index) => ({ gameId: String(index + 1), gameName: `下单名称 ${index + 1}`, dailyRent: '0.10', deposit: '10.00' }))
  return { ...order, items, games: items.map(item => ({ gameId: item.gameId, gameName: item.gameName, coverUrl: `/cover-${item.gameId}.jpg` })).reverse(), rentAmount: '1.50', depositAmount: '50.00', totalAmount: '51.50' }
}

it('展开全部卡带按编号关联封面和快照，保留原卡带节点，收起恢复前三张', async () => {
  const detail = multipleCartridges()
  wrapper = mount(OrderCartridges, { props: { games: detail.games }, attachTo: document.body })
  const first = wrapper.get('[data-game-id="5"]').element
  await wrapper.setProps({ order: detail })
  await flushPromises()
  expect(wrapper.findAll('.order-cartridge')).toHaveLength(5)
  expect(wrapper.get('[data-game-id="5"]').element).toBe(first)
  const firstItem = wrapper.get('[data-game-id="1"]')
  expect(firstItem.get('h4').text()).toBe('下单名称 1')
  expect(firstItem.findComponent({ name: 'GameCover' }).props('src')).toBe('/cover-1.jpg')
  expect(firstItem.get('.cartridge-rent').text()).toBe('租金 ¥0.30')
  expect(firstItem.get('.cartridge-deposit').text()).toContain('¥10.00')
  await wrapper.setProps({ order: undefined })
  expect(wrapper.findAll('.order-cartridge')).toHaveLength(3)
  expect(wrapper.get('.order-cartridge-count').text()).toBe('5 款卡带')
  expect(wrapper.find('.order-cartridge-info').exists()).toBe(false)
})

it.each([
  ['堆叠卡带', '.order-cartridge-expand'],
  ['详情按钮', '.order-detail-toggle'],
])('通过%s读取订单，等待时不提前展开或重复请求，失败后可重试', async (_, triggerSelector) => {
  const detail = multipleCartridges(), pending = deferred<Order>()
  let reads = 0
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, cart)
    if (config.url?.startsWith('/api/orders?')) return response(config, page([detail]))
    if (config.url === '/api/orders/101') {
      reads++
      if (reads === 1) return rejectResponse(config, 500, { code: 'INTERNAL_ERROR', message: '详情读取失败', requestId: 'test' })
      return response(config, await pending.promise)
    }
    return response(config, [])
  }
  await start('/account')
  expect(wrapper!.get('.order-cartridge-expand').attributes('aria-label')).toBe('展开本订单的 5 款卡带')
  expect(wrapper!.get('.order-cartridge-expand').attributes('aria-controls')).toBe('order-details-101')
  await wrapper!.get(triggerSelector).trigger('click'); await flushPromises()
  expect(reads).toBe(1)
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(3)
  expect(wrapper!.get('.order-detail-toggle').attributes('aria-expanded')).toBe('false')
  expect(wrapper!.get('.order-cartridge-expand').attributes('disabled')).toBeUndefined()
  await wrapper!.get(triggerSelector).trigger('click'); await flushPromises()
  expect(wrapper!.get('.order-detail-toggle').text()).toBe('读取中…')
  expect(wrapper!.get('.order-detail-toggle').attributes('disabled')).toBeDefined()
  expect(wrapper!.get('.order-cartridge-expand').attributes('disabled')).toBeDefined()
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(3)
  await wrapper!.get('.order-cartridge-expand').trigger('click')
  await wrapper!.get('.order-detail-toggle').trigger('click'); await flushPromises()
  expect(reads).toBe(2)
  pending.resolve(detail); await flushPromises()
  expect(reads).toBe(2)
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(5)
  expect(wrapper!.find('.order-cartridge-expand').exists()).toBe(false)
  expect(wrapper!.get('.order-fee-total').text()).toContain('¥51.50')
  expect(wrapper!.get('.order-details .order-records').attributes('open')).toBeUndefined()
  await wrapper!.get('.order-detail-toggle').trigger('click'); await flushPromises()
  expect(wrapper!.get('.order-detail-toggle').attributes('aria-expanded')).toBe('false')
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(3)
  expect(wrapper!.get('.order-cartridge-expand').attributes('disabled')).toBeUndefined()
})

it('减少动态效果时直接展开，缺失封面仍展示快照与费用', async () => {
  vi.spyOn(window, 'matchMedia').mockReturnValue({ matches: true, media: '(prefers-reduced-motion: reduce)', onchange: null, addListener: vi.fn(), removeListener: vi.fn(), addEventListener: vi.fn(), removeEventListener: vi.fn(), dispatchEvent: vi.fn(() => true) })
  const animate = vi.spyOn(HTMLElement.prototype, 'animate')
  const detail = multipleCartridges()
  wrapper = mount(OrderCartridges, { props: { games: [] } })
  await wrapper.setProps({ order: detail }); await flushPromises()
  expect(animate).not.toHaveBeenCalled()
  expect(wrapper.findAll('.order-cartridge-info')).toHaveLength(5)
  expect(wrapper.get('.cover-placeholder').text()).toBe('暂无封面')
  expect(wrapper.find('button.order-cartridge').exists()).toBe(false)
})

it('堆叠卡带可展开，展开后点击封面不收起也不放大，空白可收起且选中文字不误触', async () => {
  const detail = multipleCartridges()
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, cart)
    if (config.url?.startsWith('/api/orders?')) return response(config, page([detail]))
    if (config.url === '/api/orders/101') return response(config, detail)
    return response(config, [])
  }
  await start('/account')
  await wrapper!.get('.order-cartridge-expand').trigger('click'); await flushPromises()
  const toggle = wrapper!.get('.order-detail-toggle')
  for (const selector of ['.order-cartridge', '.order-cartridge .cover-frame', '.order-cartridge-info h4', '.order-fee-total dd', '.order-details summary', '.order-card-actions']) {
    await wrapper!.get(selector).trigger('click'); await flushPromises()
    expect(toggle.attributes('aria-expanded')).toBe('true')
  }
  expect(document.querySelector('.el-image-viewer__wrapper')).toBeNull()
  expect(wrapper!.find('button.order-cartridge').exists()).toBe(false)
  const selection = window.getSelection()!
  selection.selectAllChildren(wrapper!.get('.order-address').element)
  await wrapper!.get('.order-cartridge-fan').trigger('click'); await flushPromises()
  expect(toggle.attributes('aria-expanded')).toBe('true')
  selection.removeAllRanges()
  await wrapper!.get('.order-cartridge-fan').trigger('click'); await flushPromises()
  expect(toggle.attributes('aria-expanded')).toBe('false')
  expect(wrapper!.findAll('.order-cartridge')).toHaveLength(3)
  await toggle.trigger('click'); await flushPromises()
  await wrapper!.get('.orders-panel').trigger('click'); await flushPromises()
  expect(toggle.attributes('aria-expanded')).toBe('false')
})
