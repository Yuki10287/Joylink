import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { createMemoryHistory, type Router } from 'vue-router'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { ErrorCode, SiteView } from '../domain/enums'
import { deferred, game, page, rejectResponse, response } from './fixtures'
import App from '../App.vue'
import GameCover from '../components/GameCover.vue'
import zeldaSquareCover from '../assets/square-covers/web/zelda-tears-of-the-kingdom.webp'

const second = { ...game, id: '2', name: '双人合作卡带', minPlayers: 2, maxPlayers: 2, availableStock: 0 }
const originalAdapter = http.defaults.adapter
let pinia: Pinia
let wrapper: VueWrapper | undefined
let router: Router
let catalogGames = [game, second]
let requestedPages: number[]

beforeEach(() => {
  pinia = createPinia()
  router = createAppRouter(pinia, createMemoryHistory())
  requestedPages = []
  catalogGames = [game, second]
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url === '/api/categories') return response(config, [])
    if (config.url?.startsWith('/api/games/')) return response(config, catalogGames.find(item => config.url === '/api/games/' + item.id))
    requestedPages.push(Number(new URL(config.url!, 'http://localhost').searchParams.get('page')))
    return response(config, page(catalogGames))
  }
})
afterEach(() => { wrapper?.unmount(); disposePinia(pinia); http.defaults.adapter = originalAdapter; vi.restoreAllMocks(); vi.useRealTimers() })

async function start(path = '/') {
  await router.push(path)
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router], stubs: { transition: false } } })
  await flushPromises()
  return wrapper
}

it('手柄切换首尾卡带，资料和菜单互换，Home 返回第一款', async () => {
  const view = await start()
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.key-right').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  expect(view.get('.screen-footer').text()).toContain('暂无库存')
  await view.get('.key-a').trigger('click')
  expect(view.get('.screen-info').text()).toContain('2 人')
  expect(view.find('.screen-cover').exists()).toBe(false)
  await view.get('.key-b').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.key-x').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.key-y').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.console-plus').trigger('click')
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.console-minus').trigger('click')
  expect(view.find('.screen-cover').exists()).toBe(true)
  await view.get('.console-home').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.key-left').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(second.name)
})

it('键盘仅在机器内响应；打开卡带资料及返回时保留可用焦点', async () => {
  const view = await start()
  const device = view.get('.console-device')
  document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await device.trigger('keydown', { key: 'ArrowRight' })
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.screen-cover.is-selected').trigger('keydown', { key: 'a' })
  await flushPromises()
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  await view.get('.screen-info').trigger('keydown', { key: 'b' })
  expect(document.activeElement).toBe(view.get('.screen-cover.is-selected').element)
  const cover = view.get('.screen-cover.is-selected')
  ;(cover.element as HTMLElement).focus()
  await cover.trigger('keydown', { key: 'A' })
  await flushPromises()
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  await device.trigger('keydown', { key: 'b', ctrlKey: true })
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.screen-info').trigger('keydown', { key: 'b' })
  expect(document.activeElement).toBe(view.get('.screen-cover.is-selected').element)
  expect(view.find('.screen-cover').exists()).toBe(true)
})

it('手柄选卡同步价格库存和详情入口，键盘切换后焦点跟随选中卡带', async () => {
  const view = await start()
  const tiles = view.findAll('.screen-cover')
  expect(tiles).toHaveLength(2)
  expect(tiles[0]!.attributes('tabindex')).toBe('0')
  expect(tiles[1]!.attributes('tabindex')).toBe('-1')
  await view.get('.key-right').trigger('click')
  expect(view.get('.screen-cover.is-selected').attributes('aria-label')).toContain(second.name)
  expect(view.get('.screen-footer').text()).toContain('暂无库存')
  expect(view.get('.showcase-game').attributes('href')).toBe('/catalog/2')
  const selected = view.get('.screen-cover.is-selected')
  ;(selected.element as HTMLElement).focus()
  await selected.trigger('keydown', { key: 'ArrowLeft' })
  await flushPromises()
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  expect(document.activeElement).toBe(view.get('.screen-cover.is-selected').element)
  await view.get('.screen-action[aria-label="查看当前卡带资料"]').trigger('click')
  await flushPromises()
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  await view.get('.screen-action[aria-label="返回卡带菜单"]').trigger('click')
  expect(view.find('.screen-menu').exists()).toBe(true)
})

it.each([game, second])('点击《$name》封面一次就打开带封面的屏幕内资料，留在首页', async selectedGame => {
  const view = await start()
  const cover = view.get(`.screen-cover[aria-label="查看《${selectedGame.name}》资料"]`)
  await cover.trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.path).toBe('/')
  expect(view.get('.screen-info h2').text()).toBe(selectedGame.name)
  expect(view.get('.screen-info').getComponent(GameCover).props()).toMatchObject({ name: selectedGame.name, src: zeldaSquareCover })
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  expect(view.get('.showcase-game').attributes('href')).toBe(`/catalog/${selectedGame.id}`)
  await view.get('.key-b').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(selectedGame.name)
})

it('展示链接打开所选卡带最新详情，访客加入仍能进入登录并保留详情地址', async () => {
  const view = await start()
  await view.get('.key-right').trigger('click')
  catalogGames = [game, { ...second, availableStock: 4, description: '服务端更新后的简介' }]
  await view.get('.showcase-game').trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.params.gameId).toBe(second.id)
  expect(document.body.textContent).toContain('服务端更新后的简介')
  document.body.querySelector<HTMLButtonElement>('.detail-cart-button')!.click()
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/catalog/2')
})

it('菜单滚轮按方向选卡并限制连续切换，资料滚动和缩放手势不选卡', async () => {
  const view = await start()
  async function wheel(selector: string, time: number, deltaX: number, deltaY: number, ctrlKey = false) {
    const event = new WheelEvent('wheel', { deltaX, deltaY, ctrlKey, bubbles: true, cancelable: true })
    Object.defineProperty(event, 'timeStamp', { value: time })
    Object.defineProperty(event, 'ctrlKey', { value: ctrlKey })
    view.get(selector).element.dispatchEvent(event)
    await flushPromises()
    return event
  }
  expect((await wheel('.screen-menu', 1000, 0, 120)).defaultPrevented).toBe(true)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await wheel('.screen-menu', 1040, 0, 120)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await wheel('.screen-menu', 1200, -120, 0)
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  expect((await wheel('.screen-menu', 1400, 0, 120, true)).defaultPrevented).toBe(false)
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.screen-cover.is-selected').trigger('click')
  expect((await wheel('.screen-info', 1600, 0, 120)).defaultPrevented).toBe(false)
  expect(view.get('.screen-info h2').text()).toBe(game.name)
})

it('菜单每四秒轮播，悬停、设备焦点、手动暂停和查看资料时停止', async () => {
  vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
  const view = await start()
  vi.spyOn(view.get('.console-device').element, 'getBoundingClientRect').mockReturnValue({ top: 100, bottom: 400 } as DOMRect)
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.console-device').trigger('pointerenter')
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.console-device').trigger('pointerleave')
  ;(view.get('.screen-cover.is-selected').element as HTMLElement).focus()
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  const pause = view.get('.console-autoplay')
  ;(pause.element as HTMLElement).focus()
  await pause.trigger('click')
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await pause.trigger('click')
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.console-plus').trigger('click')
  ;(pause.element as HTMLElement).focus()
  await vi.advanceTimersByTimeAsync(4000)
  expect(view.get('.screen-info h2').text()).toBe(game.name)
})

it('手柄和键盘能选择全部功能入口，A 确认所选入口，B 返回当前卡带', async () => {
  const view = await start()
  await view.get('.key-down').trigger('click')
  expect(document.activeElement).toBe(view.get('[data-menu-action="0"]').element)
  await view.get('.key-a').trigger('click')
  expect(document.activeElement).toBe(view.get('.screen-cover.is-selected').element)
  await view.get('.key-down').trigger('click')
  await view.get('.key-right').trigger('click')
  expect(view.get('.screen-action.is-current').text()).toBe('卡带资料')
  await view.get('.key-a').trigger('click')
  expect(view.find('.screen-info').exists()).toBe(true)
  const scrollBy = vi.fn()
  Object.defineProperty(view.get('.screen-info').element, 'scrollBy', { value: scrollBy })
  await view.get('.key-down').trigger('click')
  expect(scrollBy).toHaveBeenCalledWith({ top: 64 })
  await view.get('.key-b').trigger('click')
  await view.get('.console-device').trigger('keydown', { key: 'ArrowDown' })
  await view.get('.console-device').trigger('keydown', { key: 'ArrowRight' })
  expect(document.activeElement).toBe(view.get('[data-menu-action="2"]').element)
  await view.get('.key-up').trigger('click')
  expect(document.activeElement).toBe(view.get('.screen-cover.is-selected').element)
  await view.get('.key-down').trigger('click')
  await view.get('.console-device').trigger('keydown', { key: 'a' })
  await flushPromises()
  expect(router.currentRoute.value.params.gameId).toBe(game.id)
  expect(router.currentRoute.value.name).toBe(SiteView.GAME_DETAIL)
})

it('左右摇杆点按不执行操作，键盘加减号打开资料和返回菜单', async () => {
  const view = await start()
  await view.get('.joycon-left .console-stick').trigger('click')
  expect(view.find('.screen-menu').exists()).toBe(true)
  await view.get('.joycon-right .console-stick').trigger('click')
  expect(view.find('.screen-menu').exists()).toBe(true)
  await view.get('.console-device').trigger('keydown', { key: '+' })
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.joycon-left .console-stick').trigger('click')
  await view.get('.joycon-right .console-stick').trigger('click')
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.console-device').trigger('keydown', { key: '-' })
  expect(view.find('.screen-menu').exists()).toBe(true)
})

it('直接打开已下架或不存在的卡带时显示错误，仍可返回目录', async () => {
  const adapter = http.defaults.adapter as AxiosAdapter
  http.defaults.adapter = config => config.url === '/api/games/missing'
    ? rejectResponse(config, 404, { code: ErrorCode.RESOURCE_NOT_FOUND, message: '卡带不存在或已下架' })
    : adapter(config)
  const view = await start('/catalog/missing')
  expect(document.body.textContent).toContain('卡带不存在或已下架')
  expect(document.querySelector('.el-overlay:not([style*="display: none"]) [role="dialog"]')).toBeNull()
  await view.get('.detail-back').trigger('click')
  await flushPromises()
  await expect.poll(() => router.currentRoute.value.params.gameId).toBeUndefined()
})

it('没有上架卡带时保留机器和目录入口，禁用所有手柄按键', async () => {
  catalogGames = []
  const view = await start()
  expect(view.get('.console-screen').text()).toContain('暂时没有上架的卡带')
  expect(view.find('.showcase-game').exists()).toBe(false)
  expect(view.findAll('.console-device button').every(button => button.attributes('disabled') !== undefined)).toBe(true)
  expect(view.get('.hero-cta').attributes('href')).toBe('/catalog')
})

it('单款目录不切换；返回首页重新读取上架数据，已下架选项不会保留', async () => {
  const view = await start()
  await view.get('.key-right').trigger('click')
  await router.push('/catalog'); await flushPromises()
  catalogGames = [game]
  await router.push('/'); await flushPromises()
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  expect(view.get('.key-x').attributes('disabled')).toBeDefined()
  expect(view.get('.key-y').attributes('disabled')).toBeDefined()
  await view.get('.key-right').trigger('click')
  await view.get('.key-down').trigger('click')
  await view.get('.key-right').trigger('click')
  expect(view.get('.screen-action.is-current').text()).toBe('卡带资料')
  expect(view.get('.screen-position').text()).toBe('1 / 1')
})

it('上架游戏超过单页时继续读取，不把首页固定为前三款或前一页', async () => {
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    const pageNumber = Number(new URL(config.url!, 'http://localhost').searchParams.get('page'))
    requestedPages.push(pageNumber)
    const startId = (pageNumber - 1) * 100
    return response(config, { list: Array.from({ length: pageNumber === 1 ? 100 : 1 }, (_, index) => ({ ...game, id: String(startId + index) })), page: pageNumber, pageSize: 100, total: 101 })
  }
  const view = await start()
  expect(requestedPages).toEqual([1, 2])
  expect(view.get('.screen-position').text()).toBe('1 / 101')
  await view.get('.key-left').trigger('click')
  expect(view.get('.screen-position').text()).toBe('101 / 101')
})

it('长菜单只加载附近封面，首尾切换仍保留可见卡带和详情', async () => {
  catalogGames = Array.from({ length: 91 }, (_, index) => ({ ...game, id: String(index + 1), name: `卡带 ${index + 1}` }))
  const adapter = http.defaults.adapter as AxiosAdapter
  http.defaults.adapter = config => config.url?.startsWith('/api/games?')
    ? Promise.resolve(response(config, { list: catalogGames, page: 1, pageSize: 100, total: catalogGames.length }))
    : adapter(config)
  const view = await start()
  const tiles = view.findAll('.screen-cover')
  expect(tiles).toHaveLength(91)
  expect(view.get('.screen-game-track').findAllComponents(GameCover)).toHaveLength(5)
  expect(tiles[20]!.findComponent(GameCover).exists()).toBe(false)
  await view.get('.key-left').trigger('click')
  expect(view.get('.screen-position').text()).toBe('91 / 91')
  for (const index of [87, 88, 89, 90]) expect(tiles[index]!.findComponent(GameCover).exists()).toBe(true)
  expect(tiles[0]!.findComponent(GameCover).exists()).toBe(false)
  await view.get('.key-a').trigger('click')
  expect(view.get('.screen-info h2').text()).toBe('卡带 91')
  expect(view.get('.screen-info').getComponent(GameCover).props('src')).toBe(zeldaSquareCover)
  await view.get('.key-b').trigger('click')
  await view.get('.key-right').trigger('click')
  expect(view.get('.screen-position').text()).toBe('1 / 91')
  expect(view.get('.screen-cover.is-selected').getComponent(GameCover).props('src')).toBe(zeldaSquareCover)
})

it('首页读取期间离开会取消请求，过期结果不能覆盖返回后的卡带', async () => {
  const pending = deferred<ReturnType<typeof response>>()
  let abortedSignal: { aborted: boolean } | undefined
  let pendingConfig: InternalAxiosRequestConfig
  const adapter = http.defaults.adapter as AxiosAdapter
  http.defaults.adapter = config => {
    if (config.url?.startsWith('/api/games?') && !abortedSignal) {
      abortedSignal = config.signal as { aborted: boolean }
      pendingConfig = config
      return pending.promise
    }
    return adapter(config)
  }
  const view = await start()
  expect(view.get('.console-screen').text()).toContain('正在读取卡带')
  expect(view.get('.key-a').attributes('disabled')).toBeDefined()
  await router.push('/catalog'); await flushPromises()
  expect(abortedSignal?.aborted).toBe(true)
  await router.push('/'); await flushPromises()
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  pending.resolve(response(pendingConfig!, page([{ ...game, name: '过期卡带' }])))
  await flushPromises()
  expect(view.find('[role="alert"]').exists()).toBe(false)
})
