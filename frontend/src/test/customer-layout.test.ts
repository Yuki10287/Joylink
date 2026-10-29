import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { OrderStatus } from '../domain/enums'
import { cart, customer, game, order, page, response } from './fixtures'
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
afterEach(() => { wrapper?.unmount(); disposePinia(pinia); http.defaults.adapter = original; document.body.innerHTML = '' })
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
