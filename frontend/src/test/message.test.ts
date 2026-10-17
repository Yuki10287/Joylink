import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { nextTick } from 'vue'
import { createMemoryHistory } from 'vue-router'
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { showMessage } from '../shared/message'
import { ErrorCode } from '../domain/enums'
import { cart, customer, deferred, game, page, rejectResponse, response } from './fixtures'
import App from '../App.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  useSessionStore(pinia).currentUser = customer
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, { ...cart, items: [] })
    if (config.method === 'put') return response(config, cart)
    if (config.url === '/api/games/1') return response(config, game)
    if (config.url === '/api/categories' || config.url === '/api/account/addresses') return response(config, [])
    return response(config, page([game]))
  }
})
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  disposePinia(pinia)
  http.defaults.adapter = original
  vi.useRealTimers()
})

it('加入租赁车只显示一条顶部消息，切换详情和租赁车不重复出现横栏', async () => {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  await wrapper.get('.cart-icon-button').trigger('click'); await flushPromises()
  const message = document.querySelector('.joylink-message')
  expect(message?.textContent).toContain('已将“测试卡带”加入租赁车')
  expect(document.body.contains(message)).toBe(true)
  expect(wrapper.element.contains(message)).toBe(false)
  expect(wrapper.find('.el-alert--success').exists()).toBe(false)
  await router.push('/catalog/1'); await flushPromises()
  await router.push('/cart'); await flushPromises()
  expect(document.querySelectorAll('.joylink-message')).toHaveLength(1)
  expect(document.querySelector('.joylink-message')).toBe(message)
  expect(wrapper.find('.el-alert--success').exists()).toBe(false)
})

it('加入失败显示顶部错误消息，不显示成功提示或改变租赁车', async () => {
  const adapter = http.defaults.adapter as AxiosAdapter
  http.defaults.adapter = async config => config.method === 'put'
    ? rejectResponse(config, 409, { code: ErrorCode.INVALID_REQUEST, message: '这款卡带暂时无库存' })
    : adapter(config)
  const store = useCartStore(pinia)
  await flushPromises()
  await store.addToCart(game); await nextTick()
  expect(document.querySelector('.el-message--error')?.textContent).toContain('暂时无库存')
  expect(document.querySelector('.el-message--success')).toBeNull()
  expect(store.cartItemCount).toBe(0)
})

it('退出后忽略未完成的加入请求，不再弹出成功提示', async () => {
  const pending = deferred<ReturnType<typeof response>>()
  let mutation: InternalAxiosRequestConfig | undefined
  const store = useCartStore(pinia)
  await flushPromises()
  http.defaults.adapter = config => { mutation = config; return pending.promise }
  const adding = store.addToCart(game)
  await flushPromises()
  useSessionStore(pinia).clear()
  expect(mutation?.signal?.aborted).toBe(true)
  pending.resolve(response(mutation!, cart)); await adding; await nextTick()
  expect(document.querySelector('.joylink-message')).toBeNull()
  expect(store.cartItemCount).toBe(0)
})

it('相同消息合并显示，成功消息三秒后自动收起', async () => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  showMessage('资料已保存。')
  showMessage('资料已保存。')
  await nextTick()
  expect(document.querySelectorAll('.joylink-message')).toHaveLength(1)
  const message = document.querySelector<HTMLElement>('.joylink-message')!
  expect(message.style.top).toBe('84px')
  await vi.advanceTimersByTimeAsync(3100)
  await nextTick()
  vi.useRealTimers()
  await expect.poll(() => message.style.display === 'none' || !message.isConnected).toBe(true)
})
