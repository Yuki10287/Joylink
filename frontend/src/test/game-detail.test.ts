import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createWebHistory, type Router } from 'vue-router'
import type { InternalAxiosRequestConfig } from 'axios'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { ErrorCode } from '../domain/enums'
import { admin, cart, customer, deferred, game, page, rejectResponse, response } from './fixtures'
import App from '../App.vue'

let pinia: Pinia
let router: Router
let wrapper: VueWrapper | undefined
const originalAdapter = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  window.history.replaceState(null, '', '/')
  router = createAppRouter(pinia, createWebHistory())
})
afterEach(() => {
  wrapper?.unmount()
  router.options.history.destroy()
  disposePinia(pinia)
  http.defaults.adapter = originalAdapter
  document.body.innerHTML = ''
})
async function start(path = '/catalog/1') {
  await router.push(path)
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  return wrapper
}

it('登录顾客每次主动进入详情只记录一次，界面刷新或查询参数变化不重复记录', async () => {
  const visits: string[] = []
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, cart)
    if (config.url?.endsWith('/visits')) { visits.push(config.url); return response(config, null) }
    if (config.url === '/api/games/1') return response(config, game)
    return response(config, config.url === '/api/categories' ? [] : page([game]))
  }
  await start()
  expect(visits).toEqual(['/api/games/1/visits'])
  await router.replace('/catalog/1?display=all'); await flushPromises()
  expect(visits).toHaveLength(1)
  await router.push('/catalog'); await flushPromises()
  expect(visits).toHaveLength(1)
  await router.push('/catalog/1'); await flushPromises()
  expect(visits).toHaveLength(2)
})

it.each([null, admin])('访客和管理员浏览不产生顾客浏览记录', async identity => {
  const visits: string[] = []
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return identity ? response(config, identity) : rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url?.endsWith('/visits')) visits.push(config.url)
    return response(config, game)
  }
  const view = await start()
  expect(view.get('h1').text()).toBe(game.name)
  expect(visits).toEqual([])
})

it('浏览记录失败不阻塞详情和加入租赁车，也不自动重试', async () => {
  let attempts = 0
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return response(config, customer)
    if (config.url === '/api/cart') return response(config, { ...cart, items: [] })
    if (config.url?.endsWith('/visits')) { attempts++; return rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE }) }
    return response(config, game)
  }
  const view = await start()
  expect(view.get('h1').text()).toBe(game.name)
  expect(view.get('.detail-cart-button').attributes('disabled')).toBeUndefined()
  expect(view.find('.game-detail-error').exists()).toBe(false)
  expect(attempts).toBe(1)
})

it('详情直接访问仅读取当前卡带，失败可重试，没有站内上一页时返回目录', async () => {
  const paths: string[] = []
  let fail = true
  http.defaults.adapter = async config => {
    paths.push(config.url!)
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url === '/api/games/1') return fail
      ? rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '卡带资料暂时无法读取' })
      : response(config, game)
    return response(config, config.url === '/api/categories' ? [] : page([game]))
  }
  const view = await start()
  expect(paths).not.toContain('/api/categories')
  expect(paths.filter(path => path.startsWith('/api/games'))).toEqual(['/api/games/1'])
  expect(view.text()).toContain('卡带资料暂时无法读取')
  expect(view.find('[role="dialog"]').exists()).toBe(false)
  fail = false
  await view.get('.game-detail-error button').trigger('click'); await flushPromises()
  expect(view.get('h1').text()).toBe(game.name)
  const historyLength = window.history.length
  await view.get('.detail-back').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/catalog')
  expect(window.history.length).toBe(historyLength)
  await view.get('.game-cover-button').trigger('click'); await flushPromises()
  await view.get('.detail-back').trigger('click')
  await expect.poll(() => router.currentRoute.value.path).toBe('/catalog')
})

it('从筛选后的目录打开详情，返回原列表并保留搜索条件，浏览器可再次前进到详情', async () => {
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url === '/api/games/1') return response(config, game)
    return response(config, config.url === '/api/categories' ? [] : page([game]))
  }
  const view = await start('/catalog')
  await view.get('input[type="search"]').setValue('冒险')
  await view.get('.game-cover-button').trigger('click'); await flushPromises()
  await view.get('.detail-back').trigger('click')
  await expect.poll(() => router.currentRoute.value.path).toBe('/catalog')
  await flushPromises()
  expect((view.get('input[type="search"]').element as HTMLInputElement).value).toBe('冒险')
  router.forward()
  await expect.poll(() => router.currentRoute.value.path).toBe('/catalog/1')
  await flushPromises()
  expect(view.get('h1').text()).toBe(game.name)
})

it('连续打开不同卡带时取消旧请求，离开详情也取消读取', async () => {
  const first = deferred<ReturnType<typeof response>>()
  const second = deferred<ReturnType<typeof response>>()
  const third = deferred<ReturnType<typeof response>>()
  const requests: InternalAxiosRequestConfig[] = []
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url?.startsWith('/api/games/')) {
      requests.push(config)
      return config.url === '/api/games/1' ? first.promise : config.url === '/api/games/2' ? second.promise : third.promise
    }
    return response(config, config.url === '/api/categories' ? [] : page([]))
  }
  const view = await start()
  await router.push('/catalog/2'); await flushPromises()
  expect(requests[0]!.signal?.aborted).toBe(true)
  first.resolve(response(requests[0]!, game)); await flushPromises()
  expect(view.get('.game-detail-page').attributes('aria-busy')).toBe('true')
  expect(view.find('.detail-cart-button').exists()).toBe(false)
  second.resolve(response(requests[1]!, { ...game, id: '2', name: '第二款卡带' })); await flushPromises()
  expect(view.get('h1').text()).toBe('第二款卡带')
  await router.push('/catalog/3'); await flushPromises()
  await router.push('/catalog'); await flushPromises()
  expect(requests[2]!.signal?.aborted).toBe(true)
  third.resolve(response(requests[2]!, { ...game, id: '3' })); await flushPromises()
  expect(view.find('.game-detail-page').exists()).toBe(false)
})

it('详情加入按钮引导访客登录，成功后回到该详情，不自动加入租赁车', async () => {
  const writes: string[] = []
  http.defaults.adapter = async config => {
    if (config.method === 'post') writes.push(config.url!)
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.url === '/api/auth/login') return response(config, customer)
    if (config.url === '/api/cart') return response(config, { ...cart, items: [] })
    return response(config, game)
  }
  const view = await start()
  await view.get('.detail-cart-button').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.query.redirect).toBe('/catalog/1')
  await view.get('input[name="username"]').setValue('customer')
  await view.get('input[name="password"]').setValue('password')
  await view.get('.auth-form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/catalog/1')
  expect(view.get('h1').text()).toBe(game.name)
  expect(writes).toEqual(['/api/auth/login', '/api/games/1/visits'])
})

it.each(['无库存', '管理员', '已在租赁车'])('%s 时详情禁用加入按钮', async reason => {
  http.defaults.adapter = async config => {
    if (config.url === '/api/account') return reason === '无库存'
      ? rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
      : response(config, reason === '管理员' ? admin : customer)
    if (config.url === '/api/cart') return response(config, cart)
    return response(config, { ...game, availableStock: reason === '无库存' ? 0 : 4 })
  }
  const view = await start()
  expect(view.get('.detail-cart-button').attributes('disabled')).toBeDefined()
  expect(view.get('.detail-cart-button').text()).toBe(reason === '管理员' ? '仅顾客可租赁' : reason === '无库存' ? '暂无库存' : '已在租赁车')
  expect(view.find('.game-detail-actions button.inline-link').exists()).toBe(reason === '已在租赁车')
})
