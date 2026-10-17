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
afterEach(() => { wrapper?.unmount(); disposePinia(pinia); http.defaults.adapter = originalAdapter; vi.restoreAllMocks() })

async function start(path = '/') {
  await router.push(path)
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router], stubs: { transition: false } } })
  await flushPromises()
  return wrapper
}

it('手柄切换首尾卡带，资料和封面互换，Home 返回第一款', async () => {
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
  await view.get('.key-up').trigger('click')
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.key-down').trigger('click')
  expect(view.find('.screen-cover').exists()).toBe(true)
  await view.get('.console-home').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await view.get('.key-left').trigger('click')
  expect(view.get('.showcase-caption').text()).toBe(second.name)
})

it('键盘仅在机器内响应；打开封面资料及返回时保留可用焦点', async () => {
  const view = await start()
  const device = view.get('.console-device')
  document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
  expect(view.get('.showcase-caption').text()).toBe(game.name)
  await device.trigger('keydown', { key: 'ArrowRight' })
  expect(view.get('.showcase-caption').text()).toBe(second.name)
  await view.get('.screen-cover').trigger('click')
  await flushPromises()
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  await view.get('.screen-info').trigger('keydown', { key: 'b' })
  expect(document.activeElement).toBe(device.element)
  const cover = view.get('.screen-cover')
  ;(cover.element as HTMLButtonElement).focus()
  await cover.trigger('keydown', { key: 'A' })
  await flushPromises()
  expect(document.activeElement).toBe(view.get('.screen-info').element)
  await device.trigger('keydown', { key: 'b', ctrlKey: true })
  expect(view.find('.screen-info').exists()).toBe(true)
  await view.get('.screen-info').trigger('keydown', { key: 'b' })
  expect(document.activeElement).toBe(device.element)
  expect(view.find('.screen-cover').exists()).toBe(true)
})

it('展示链接打开所选卡带最新详情，访客加入仍能进入登录并保留详情地址', async () => {
  const view = await start()
  await view.get('.key-right').trigger('click')
  catalogGames = [game, { ...second, availableStock: 4, description: '服务端更新后的简介' }]
  await view.get('.showcase-game').trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.query.game).toBe(second.id)
  expect(document.body.textContent).toContain('服务端更新后的简介')
  document.body.querySelector<HTMLButtonElement>('.detail-cart-button')!.click()
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/catalog?game=2')
})

it('直接打开已下架或不存在的卡带时显示错误，仍可关闭详情', async () => {
  const adapter = http.defaults.adapter as AxiosAdapter
  http.defaults.adapter = config => config.url === '/api/games/missing'
    ? rejectResponse(config, 404, { code: ErrorCode.RESOURCE_NOT_FOUND, message: '卡带不存在或已下架' })
    : adapter(config)
  await start('/catalog?game=missing')
  expect(document.body.textContent).toContain('卡带不存在或已下架')
  document.body.querySelector<HTMLButtonElement>('.el-dialog__headerbtn')!.click()
  await flushPromises()
  await expect.poll(() => router.currentRoute.value.query.game).toBeUndefined()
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
  expect(view.get('.key-right').attributes('disabled')).toBeDefined()
  expect(view.get('.key-left').attributes('disabled')).toBeDefined()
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
