import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { ErrorCode } from '../domain/enums'
import { game, rejectResponse, response } from './fixtures'
import App from '../App.vue'

const originalAdapter = http.defaults.adapter
let pinia: Pinia
let wrapper: VueWrapper
let observers: { callback: IntersectionObserverCallback; disconnect: ReturnType<typeof vi.fn> }[]
let requests: number[]
let failNext: boolean

beforeEach(async () => {
  observers = []
  requests = []
  failNext = false
  vi.stubGlobal('IntersectionObserver', class {
    disconnect = vi.fn()
    observe = vi.fn()
    constructor(callback: IntersectionObserverCallback) { observers.push({ callback, disconnect: this.disconnect }) }
  })
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url === '/api/categories') return response(config, [])
    const pageNumber = Number(new URL(config.url!, 'http://localhost').searchParams.get('page'))
    requests.push(pageNumber)
    if (pageNumber === 2 && failNext) return rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '后续卡带暂时无法读取' })
    return response(config, {
      list: Array.from({ length: pageNumber === 1 ? 12 : 1 }, (_, index) => ({ ...game, id: String((pageNumber - 1) * 12 + index), name: `游戏 ${(pageNumber - 1) * 12 + index}` })),
      page: pageNumber, pageSize: 12, total: 13,
    })
  }
  pinia = createPinia()
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
})

afterEach(() => {
  wrapper.unmount()
  disposePinia(pinia)
  http.defaults.adapter = originalAdapter
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

function reachBottom() {
  const observer = observers.at(-1)!
  observer.callback([{ isIntersecting: true } as IntersectionObserverEntry], {} as IntersectionObserver)
}

it('接近底部自动追加，加载完毕移除按钮并停止观察，首页卡带保持原位', async () => {
  expect(wrapper.findAll('.game-card')).toHaveLength(12)
  const firstCard = wrapper.get('.game-card').element
  reachBottom()
  await flushPromises()
  expect(requests).toEqual([1, 2])
  expect(wrapper.findAll('.game-card')).toHaveLength(13)
  expect(wrapper.get('.game-card').element).toBe(firstCard)
  expect(wrapper.get('.catalog-load-more').text()).toContain('已显示全部 13 款卡带')
  expect(wrapper.find('.catalog-load-more button').exists()).toBe(false)
  expect(observers[0]!.disconnect).toHaveBeenCalled()
})

it('追加失败停止自动请求，在列表底部重试且不重复或跳过页码', async () => {
  failNext = true
  reachBottom()
  await flushPromises()
  expect(wrapper.findAll('.game-card')).toHaveLength(12)
  expect(wrapper.get('.catalog-load-more [role="alert"]').text()).toContain('后续卡带暂时无法读取')
  expect(observers).toHaveLength(1)
  expect(observers[0]!.disconnect).toHaveBeenCalled()
  failNext = false
  await wrapper.get('.catalog-load-more button').trigger('click')
  await flushPromises()
  expect(requests).toEqual([1, 2, 2])
  expect(wrapper.findAll('.game-card')).toHaveLength(13)
})

it.each([false, true])('回到顶部将焦点放回搜索框，减少动态效果=%s', async reduceMotion => {
  vi.stubGlobal('scrollY', 600)
  const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  const media = window.matchMedia('(prefers-reduced-motion: reduce)')
  vi.spyOn(window, 'matchMedia').mockReturnValue({ ...media, matches: reduceMotion })
  window.dispatchEvent(new Event('scroll'))
  await flushPromises()
  await wrapper.get('button[aria-label="回到顶部"]').trigger('click')
  expect(scrollTo).toHaveBeenLastCalledWith({ top: 0, behavior: reduceMotion ? 'instant' : 'smooth' })
  expect(document.activeElement).toBe(wrapper.get('input[type="search"]').element)
})

it('离开缓存目录页停止观察和滚动监听，返回后恢复观察', async () => {
  await wrapper.get('.site-nav a[href="/"]').trigger('click')
  await flushPromises()
  expect(observers[0]!.disconnect).toHaveBeenCalled()
  expect(wrapper.find('.catalog-back-top').exists()).toBe(false)
  await wrapper.get('.site-nav a[href="/catalog"]').trigger('click')
  await flushPromises()
  expect(observers).toHaveLength(2)
  expect(wrapper.findAll('.game-card')).toHaveLength(12)
})
