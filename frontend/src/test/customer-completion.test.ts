import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { defineComponent, h, KeepAlive } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, RouterView } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { useOrders } from '../views/orders/useOrders'
import {
  ErrorCode,
  OrderStatus,
  PaymentResult,
  RefundResult,
  ReceiptSource,
  CancelReason,
} from '../domain/enums'
import type { Order } from '../domain/types'
import { orderOverdueDays } from '../shared/format'
import { admin, cart, customer, delivery, game, order, page, rejectResponse, response } from './fixtures'
import AccountView from '../views/account/AccountView.vue'
import App from '../App.vue'
import OrdersView from '../views/orders/OrdersView.vue'
import CatalogView from '../views/catalog/CatalogView.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  setActivePinia(pinia)
  const session = useSessionStore(pinia)
  session.currentUser = { ...customer }
  session.authChecking = false
})
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  disposePinia(pinia)
  http.defaults.adapter = original
  vi.useRealTimers()
  document.body.innerHTML = ''
})
function button(text: string) {
  const found = Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find(
    (item) => item.textContent?.trim() === text,
  )
  if (!found) throw new Error('未找到按钮：' + text)
  return found
}
async function mountOrders() {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/orders')
  wrapper = mount(OrdersView, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  return router
}

it('资料修改校验必填字段，保存后更新会话昵称与邮箱且保留用户名', async () => {
  const writes: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.method === 'put') {
      writes.push(JSON.parse(config.data))
      return response(config, { ...customer, nickname: '新的昵称', email: 'new@example.test' })
    }
    return response(config, config.url === '/api/account' ? customer : [])
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/account?section=profile')
  wrapper = mount(AccountView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  await wrapper.get('input[name="profileNickname"]').setValue(' ')
  await wrapper.get('.profile-form').trigger('submit')
  await flushPromises()
  expect(writes).toHaveLength(0)
  await wrapper.get('input[name="profileNickname"]').setValue(' 新的昵称 ')
  await wrapper.get('input[name="profileEmail"]').setValue('new@example.test')
  await wrapper.get('.profile-form').trigger('submit')
  await flushPromises()
  expect(writes).toEqual([{ nickname: '新的昵称', email: 'new@example.test' }])
  expect(useSessionStore(pinia).currentUser).toMatchObject({
    username: customer.username,
    nickname: '新的昵称',
    email: 'new@example.test',
  })
  expect(wrapper.get('.auth-user-name').text()).toBe('新的昵称')
})

it.each([customer, admin])('$role 改密失败保留会话；确认密码不一致不提交；成功后清空私有数据并返回登录', async user => {
  useSessionStore(pinia).currentUser = { ...user }
  let accepted = false
  const writes: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.url === '/api/account/password') {
      writes.push(JSON.parse(config.data))
      return accepted
        ? response(config, null)
        : rejectResponse(config, 400, {
            code: ErrorCode.CURRENT_PASSWORD_INCORRECT,
            message: '当前密码不正确',
          })
    }
    return response(config, config.url === '/api/cart' ? cart : config.url === '/api/account' ? user : [])
  }
  const cartStore = useCartStore(pinia)
  if (user === customer) await cartStore.loadCart()
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push(user === admin ? '/admin/password' : '/account?section=profile')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  if (user === admin) expect(wrapper.get('.admin-password-link').attributes('href')).toBe('/admin/password')
  expect(wrapper.get('input[name="currentPassword"]').attributes('type')).toBe('password')
  await wrapper.get('input[name="currentPassword"]').setValue('old-password')
  await wrapper.get('input[name="newPassword"]').setValue('new-password')
  await wrapper.get('input[name="confirmNewPassword"]').setValue('different')
  await wrapper.get('.password-form').trigger('submit')
  await flushPromises()
  expect(writes).toHaveLength(0)
  await wrapper.get('input[name="confirmNewPassword"]').setValue('new-password')
  await wrapper.get('.password-form').trigger('submit')
  await flushPromises()
  expect(wrapper.text()).toContain('当前密码不正确')
  expect(useSessionStore(pinia).currentUser?.id).toBe(user.id)
  accepted = true
  await wrapper.get('.password-form').trigger('submit')
  await flushPromises()
  expect(writes).toEqual(Array(2).fill({ currentPassword: 'old-password', newPassword: 'new-password' }))
  expect(useSessionStore(pinia).currentUser).toBeNull()
  expect(cartStore.cartItems).toHaveLength(0)
  expect(router.currentRoute.value.path).toBe('/login')
  expect(document.querySelector('.el-message')?.textContent).toContain('密码已修改，所有旧登录会话已失效')
  expect(wrapper.find('.password-form').exists()).toBe(false)
  expect(wrapper.get('input[name="password"]').element).toHaveProperty('value', '')
})

it('分类、语言和人数复选按重复参数查询，无库存卡带保持禁用', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url ?? '')
    return response(
      config,
      config.url === '/api/categories'
        ? [{ id: '42', name: '动作冒险', enabled: true }, { id: '43', name: '聚会', enabled: true }]
        : config.url === '/api/cart'
          ? cart
          : page([{ ...game, availableStock: 0 }]),
    )
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(
    defineComponent({ setup: () => () => h(KeepAlive, null, { default: () => h(CatalogView) }) }),
    { attachTo: document.body, global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  await wrapper.get('.filter-toggle').trigger('click')
  await vi.advanceTimersByTimeAsync(0)
  await wrapper.get('[aria-label="游戏分类"] button:nth-child(1)').trigger('click')
  await wrapper.get('[aria-label="游戏分类"] button:nth-child(2)').trigger('click')
  await wrapper.get('[aria-label="游戏语言"] button:nth-child(1)').trigger('click')
  await wrapper.get('[aria-label="游戏语言"] button:nth-child(3)').trigger('click')
  await wrapper.get('[aria-label="支持人数"] button:nth-child(1)').trigger('click')
  await wrapper.get('[aria-label="支持人数"] button:nth-child(2)').trigger('click')
  await flushPromises()
  expect(wrapper.get('#results-title').text()).toBe('在架卡带')
  const query = new URL(paths.at(-1)!, 'http://localhost').searchParams
  expect(query.getAll('categoryIds')).toEqual(['42', '43'])
  expect(query.getAll('languages')).toEqual(['zh-CN', 'en-US'])
  expect(query.getAll('playerRanges')).toEqual(['SINGLE', 'ONE_TO_TWO'])
  expect(wrapper.get('.filter-toggle').attributes('aria-expanded')).toBe('true')
  expect(wrapper.findAll('[aria-label="支持人数"] button').map(label => label.text())).toEqual(['1 人', '1–2 人', '1–4 人', '1–8 人', '2 人', '2–8 人'])
  expect(wrapper.findAll('.filter-choice[aria-pressed="true"]')).toHaveLength(6)
  expect(wrapper.find('.filter-options input').exists()).toBe(false)
  expect(wrapper.find('input[type="number"]').exists()).toBe(false)
  await wrapper.get('button[aria-label="人数不限"]').trigger('click')
  await flushPromises()
  const cleared = new URL(paths.at(-1)!, 'http://localhost').searchParams
  expect(cleared.getAll('playerRanges')).toEqual([])
  expect(cleared.getAll('categoryIds')).toEqual(['42', '43'])
  expect(cleared.getAll('languages')).toEqual(['zh-CN', 'en-US'])
  expect(wrapper.get('button[aria-label="人数不限"]').attributes('aria-pressed')).toBe('true')
  await wrapper.get('[aria-label="游戏分类"] button:nth-child(1)').trigger('click')
  await flushPromises()
  expect(new URL(paths.at(-1)!, 'http://localhost').searchParams.getAll('categoryIds')).toEqual(['43'])
  expect(wrapper.get('.card-actions .el-button--primary').element).toHaveProperty('disabled', true)
})

it('目录空结果可清除筛选，结果标题只反映已完成的查询', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url ?? '')
    if (config.url === '/api/categories') return response(config, [])
    if (config.url === '/api/cart') return response(config, cart)
    return response(config, page(config.url?.includes('name=missing') ? [] : [game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(
    defineComponent({ setup: () => () => h(KeepAlive, null, { default: () => h(CatalogView) }) }),
    { attachTo: document.body, global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  await wrapper.get('input[type="search"]').setValue('missing')
  expect(wrapper.get('#results-title').text()).toBe('在架卡带')
  await vi.advanceTimersByTimeAsync(300)
  await flushPromises()
  expect(wrapper.text()).toContain('没有匹配的卡带')
  await wrapper.get('input[type="search"]').setValue('')
  expect(wrapper.get('#results-title').text()).toBe('在架卡带')
  await wrapper.get('.el-empty button').trigger('click')
  await flushPromises()
  expect(paths.at(-1)).not.toContain('name=missing')
  expect(wrapper.get('#results-title').text()).toBe('在架卡带')
  expect(wrapper.findAll('.game-card')).toHaveLength(1)
})

it('筛选默认收起，收起后可逐项移除或清除筛选并保留搜索词', async () => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
    paths.push(config.url ?? '')
    return response(config, config.url === '/api/categories' ? [] : page([game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(
    defineComponent({ setup: () => () => h(KeepAlive, null, { default: () => h(CatalogView) }) }),
    { attachTo: document.body, global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  const search = wrapper.get('input[name="game-name"]')
  const toggle = wrapper.get('.filter-toggle')
  expect(search.attributes('aria-label')).toBe('搜索游戏')
  expect(toggle.attributes('aria-expanded')).toBe('false')
  expect(wrapper.find('.filter-options').exists()).toBe(false)
  expect(wrapper.find('.active-filters').exists()).toBe(false)
  const initialRequests = paths.length
  await search.setValue('塞尔达')
  await toggle.trigger('click')
  await vi.advanceTimersByTimeAsync(0)
  expect(toggle.attributes('aria-expanded')).toBe('true')
  expect(wrapper.get('.filter-options').isVisible()).toBe(true)
  expect(paths).toHaveLength(initialRequests)
  await wrapper.get('input[name="available-only"]').setValue(true)
  await flushPromises()
  expect(paths).toHaveLength(initialRequests + 1)
  await wrapper.get('[aria-label="支持人数"] button:nth-child(2)').trigger('click')
  await flushPromises()
  expect(toggle.text()).toBe('筛选 · 1')
  await toggle.trigger('click')
  await vi.advanceTimersByTimeAsync(0)
  expect(toggle.attributes('aria-expanded')).toBe('false')
  expect(wrapper.get('.active-filters').isVisible()).toBe(true)
  await wrapper.get('button[aria-label="移除筛选：1–2 人"]').trigger('click')
  await flushPromises()
  expect(toggle.text()).toBe('筛选')
  expect(paths.at(-1)).not.toContain('playerRanges=')
  expect(paths.at(-1)).toContain('available=true')
  await toggle.trigger('click')
  await vi.advanceTimersByTimeAsync(0)
  await wrapper.get('[aria-label="支持人数"] button:nth-child(1)').trigger('click')
  await wrapper.get('.clear-filters').trigger('click')
  await flushPromises()
  expect(search.element).toHaveProperty('value', '塞尔达')
  expect(decodeURIComponent(paths.at(-1)!)).toContain('name=塞尔达')
  expect(paths.at(-1)).toContain('available=true')
  expect(wrapper.find('.active-filters').exists()).toBe(false)
  expect(toggle.text()).toBe('筛选')
  const completedRequests = paths.length
  await vi.advanceTimersByTimeAsync(300)
  expect(paths).toHaveLength(completedRequests)
})

it('搜索输入法确认不提前查询，回车立即查询且更新期间保留列表', async () => {
  const paths: string[] = []
  http.defaults.adapter = async config => {
    paths.push(config.url ?? '')
    return response(config, config.url === '/api/categories' ? [] : config.url === '/api/cart' ? cart : page([game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(
    defineComponent({ setup: () => () => h(KeepAlive, null, { default: () => h(CatalogView) }) }),
    { global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  const search = wrapper.get('input[type="search"]')
  const initialRequests = paths.length
  await search.trigger('compositionstart')
  await search.setValue('zelda')
  await search.trigger('keydown', { key: 'Enter', isComposing: true })
  await vi.advanceTimersByTimeAsync(300)
  expect(paths).toHaveLength(initialRequests)
  await search.trigger('compositionend')
  await search.setValue('塞尔达')
  expect(wrapper.findAll('.game-card')).toHaveLength(1)
  expect(wrapper.find('.catalog-loading').exists()).toBe(false)
  expect(wrapper.get('.result-count').text()).toBe('正在更新…')
  await search.trigger('keydown', { key: 'Enter' })
  await flushPromises()
  expect(paths).toHaveLength(initialRequests + 1)
  expect(decodeURIComponent(paths.at(-1)!)).toContain('name=塞尔达')
  await vi.advanceTimersByTimeAsync(300)
  expect(paths).toHaveLength(initialRequests + 1)
  expect(wrapper.text()).not.toContain('查询目录')
  await wrapper.get('.filter-toggle').trigger('click')
  await vi.advanceTimersByTimeAsync(0)
  await wrapper.get('input[name="available-only"]').setValue(true)
  await flushPromises()
  expect(paths.at(-1)).toContain('available=true')
})

it.each(['.game-cover-button', '.game-title-button'])('精简列表通过 %s 打开完整卡带详情并读取最新资料', async entry => {
  const paths: string[] = []
  const latestGame = { ...game, description: '最新游戏简介。', availableStock: 5 }
  http.defaults.adapter = async config => {
    paths.push(config.url ?? '')
    if (config.url === '/api/categories') return response(config, [])
    if (config.url === '/api/cart') return response(config, cart)
    return response(config, config.url === '/api/games/' + game.id ? latestGame : page([game]))
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router] } })
  await flushPromises()
  const card = wrapper.get('.game-card')
  expect(card.text()).toContain(game.name)
  expect(card.text()).toContain('¥3.00')
  expect(card.text()).not.toContain(game.description)
  expect(card.get('.card-deposit').text()).toBe('押金 ¥100.00')
  expect(card.get('.game-facts').text()).toContain('简体中文')
  expect(card.get('.game-facts').text()).toContain('1–4 人')
  await card.get(entry).trigger('click')
  await flushPromises()
  expect(paths).toContain('/api/games/' + game.id)
  const detail = document.querySelector('.game-detail-page')!
  expect(router.currentRoute.value.path).toBe('/catalog/' + game.id)
  expect(document.querySelector('.el-overlay:not([style*="display: none"]) [role="dialog"]')).toBeNull()
  expect(detail.textContent).toContain(latestGame.description)
  expect(detail.textContent).toContain('同机游玩')
  expect(detail.textContent).toContain('1–4 人')
  expect(detail.textContent).toContain('可租 5 张')
  expect(detail.querySelector('.detail-deposit')?.textContent).toBe('¥100.00')
  expect(detail.textContent).toContain('简体中文')
})

it('目录优先显示已有中文语言，并按最少和最多人数显示范围或固定人数', async () => {
  const games = [
    { ...game, id: '1', languages: ['en-US', 'zh-CN'], minPlayers: 1, maxPlayers: 4 },
    { ...game, id: '2', languages: ['zh-TW'], minPlayers: 2, maxPlayers: 8 },
    { ...game, id: '3', languages: ['en-US'], minPlayers: 2, maxPlayers: 2 },
    { ...game, id: '4', languages: [], minPlayers: 1, maxPlayers: 1 },
    { ...game, id: '5', languages: ['zh-CN'], minPlayers: 1, maxPlayers: 2 },
  ]
  http.defaults.adapter = async config => response(
    config,
    config.url === '/api/categories' ? [] : config.url === '/api/cart' ? cart : page(games),
  )
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/catalog')
  wrapper = mount(
    defineComponent({ setup: () => () => h(KeepAlive, null, { default: () => h(CatalogView) }) }),
    { global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  expect(wrapper.findAll('.game-facts').map(facts => facts.text())).toEqual([
    '简体中文1–4 人',
    '繁体中文2–8 人',
    '英语2 人',
    '语言信息待补充1 人',
    '简体中文1–2 人',
  ])
})

it('支付倒计时使用保存期限，重开继续减少，到期显示零且禁用支付', async () => {
  vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
  vi.setSystemTime(new Date('2026-10-16T00:00:00'))
  http.defaults.adapter = async (config) =>
    response(config, page([{ ...order, paymentDueAt: '2026-10-16T00:00:05' }]))
  await mountOrders()
  expect(wrapper!.text()).toContain('剩余支付时间 00:05')
  await vi.advanceTimersByTimeAsync(2000)
  wrapper!.unmount()
  wrapper = undefined
  await mountOrders()
  expect(wrapper!.text()).toContain('剩余支付时间 00:03')
  await vi.advanceTimersByTimeAsync(5000)
  expect(wrapper!.text()).toContain('剩余支付时间 00:00')
  expect(button('模拟支付').disabled).toBe(true)
  expect(wrapper!.get('.order-card').text()).not.toContain('已取消')
})

it('取消已支付订单须确认，并展示原租金与押金的模拟退款结果', async () => {
  const writes: string[] = []
  const paid = {
    ...order,
    status: OrderStatus.PENDING_SHIPMENT,
    paymentResult: PaymentResult.SUCCESS,
    paidAt: order.createdAt,
  }
  const cancelled: Order = {
    ...paid,
    status: OrderStatus.CANCELLED,
    cancelledAt: order.createdAt,
    cancelReason: CancelReason.CUSTOMER,
    refundResult: RefundResult.SUCCESS,
    refundAmount: paid.totalAmount,
    refundedAt: order.createdAt,
  }
  http.defaults.adapter = async (config) => {
    if (config.method === 'post') {
      writes.push(config.url ?? '')
      return response(config, cancelled)
    }
    return response(config, page([paid]))
  }
  await mountOrders()
  button('取消订单').click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => button('确认取消订单')).toBeDefined()
  button('确认取消订单').click()
  await flushPromises()
  expect(writes).toEqual(['/api/orders/101/cancellation'])
  expect(wrapper!.text()).toContain('已取消')
  expect(wrapper!.get('.order-details').text()).toContain('退款成功 · ¥109.00')
  expect(wrapper!.text()).toContain('本人取消')
  expect(wrapper!.find('.order-cancel-button').exists()).toBe(false)
})

it('整单归还校验单号，成功后保留首次单号与逾期天数并等待收齐', async () => {
  const writes: unknown[] = []
  const renting: Order = {
    ...order,
    status: OrderStatus.RENTING,
    receivedAt: order.createdAt,
    receiptSource: ReceiptSource.CUSTOMER,
    returnDueAt: '2026-10-15T00:00:00',
  }
  http.defaults.adapter = async (config) => {
    if (config.method === 'post') {
      writes.push({ url: config.url, body: JSON.parse(config.data) })
      return response(config, {
        ...renting,
        status: OrderStatus.RETURNING,
        returnTracking: 'RETURN-101',
        returnSubmittedAt: '2026-10-16T00:00:00',
        overdueDays: 1,
      })
    }
    return response(config, page([renting]))
  }
  await mountOrders()
  button('提交整单归还').click()
  await flushPromises()
  expect(document.querySelector('.el-overlay:not([style*="display: none"]) [role="dialog"]')).toBeNull()
  expect(wrapper!.get('.order-return-panel').text()).toContain('归还订单 #101')
  button('确认提交归还').click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => document.body.textContent).toContain('请填写 1～255 个字符的归还单号')
  const input = wrapper!.get('input[name="returnTracking"]')
  await input.setValue(' RETURN-101 ')
  button('确认提交归还').click()
  await flushPromises()
  expect(writes).toEqual([{ url: '/api/orders/101/return', body: { tracking: 'RETURN-101' } }])
  expect(wrapper!.text()).toContain('归还中')
  expect(wrapper!.text()).toContain('RETURN-101')
  expect(wrapper!.text()).toContain('逾期 1 天')
  expect(wrapper!.get('.order-card').text()).toContain('等待商家收齐后退押金')
  expect(wrapper!.text()).not.toContain('退款成功')
})

it.each(['payment', 'cancellation', 'return'] as const)(
  '%s 响应丢失后只读取保存结果，不自动重发操作',
  async (kind) => {
    const initial = {
      ...order,
      status: kind === 'return' ? OrderStatus.RENTING : OrderStatus.PENDING_PAYMENT,
    }
    const saved: Order = {
      ...initial,
      status:
        kind === 'payment'
          ? OrderStatus.PENDING_SHIPMENT
          : kind === 'return'
            ? OrderStatus.RETURNING
            : OrderStatus.CANCELLED,
      paymentResult: kind === 'payment' ? PaymentResult.SUCCESS : null,
      paidAt: kind === 'payment' ? order.createdAt : null,
      returnTracking: kind === 'return' ? 'RETURN-101' : null,
      returnSubmittedAt: kind === 'return' ? order.createdAt : null,
    }
    http.defaults.adapter = async (config) => response(config, page([initial]))
    let model!: ReturnType<typeof useOrders>
    const router = createAppRouter(pinia, createMemoryHistory())
    await router.push('/orders')
    wrapper = mount(
      defineComponent({
        setup() {
          model = useOrders()
          return () => h('div')
        },
      }),
      { global: { plugins: [pinia, router] } },
    )
    await flushPromises()
    const calls: string[] = []
    http.defaults.adapter = async (config) => {
      calls.push(config.method + ' ' + config.url)
      if (config.method === 'post') throw new TypeError('network interrupted')
      return response(config, saved)
    }
    if (kind === 'payment') await model.payPendingOrder(initial)
    else if (kind === 'cancellation') await model.cancelCustomerOrder(initial)
    else {
      model.openReturn(initial)
      model.returnTracking.value = 'RETURN-101'
      await model.returnCustomerOrder()
    }
    expect(calls).toEqual(['post /api/orders/101/' + kind, 'get /api/orders/101'])
    expect(model.orderList.value[0]).toEqual(saved)
    expect(document.querySelector('.el-message')?.textContent).toContain('已重新读取订单')
  },
)

it.each([
  [-1000, 0],
  [0, 0],
  [1000, 1],
  [86400000, 1],
  [86401000, 2],
  [172800000, 2],
])('逾期边界：超出截止 %s 毫秒时为 %s 天，提交后不继续增长', (delta, expected) => {
  const due = Date.parse('2026-10-16T00:00:00')
  const renting = { ...order, status: OrderStatus.RENTING, returnDueAt: '2026-10-16T00:00:00' }
  expect(orderOverdueDays(renting, due + delta)).toBe(expected)
  expect(
    orderOverdueDays(
      { ...renting, status: OrderStatus.RETURNING, overdueDays: expected },
      due + 10 * 86400000,
    ),
  ).toBe(expected)
})

it('管理员确认整单收齐后显示完成时间和原押金退款，不重复确认', async () => {
  useSessionStore(pinia).currentUser = admin
  const returning: Order = {
    ...order,
    status: OrderStatus.RETURNING,
    returnTracking: 'RETURN-101',
    returnSubmittedAt: order.createdAt,
    shippedAt: order.createdAt,
    overdueDays: 2,
  }
  const writes: string[] = []
  http.defaults.adapter = async (config) => {
    if (config.method === 'post') {
      writes.push(config.url ?? '')
      return response(config, {
        ...returning,
        status: OrderStatus.COMPLETED,
        completedAt: order.createdAt,
        refundResult: RefundResult.SUCCESS,
        refundAmount: order.depositAmount,
        refundedAt: order.createdAt,
      })
    }
    return response(
      config,
      config.url?.includes('/attempts?')
        ? page([delivery.latestAttempt])
        : config.url?.includes('?')
          ? page([returning])
          : config.url?.endsWith('/shipment-notice')
            ? delivery
            : returning,
    )
  }
  const adminRouter = createAppRouter(pinia, createMemoryHistory())
  await adminRouter.push('/admin/orders')
  wrapper = mount(RouterView, { attachTo: document.body, global: { plugins: [pinia, adminRouter] } })
  await flushPromises()
  await wrapper.get('.admin-order-row').trigger('click')
  await expect.poll(() => wrapper!.find('.admin-detail').exists()).toBe(true)
  await flushPromises()
  button('确认整单收齐').click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => button('已收齐，完成订单')).toBeDefined()
  button('已收齐，完成订单').click()
  await flushPromises()
  expect(writes).toEqual(['/api/admin/orders/101/return-completion'])
  expect(wrapper.text()).toContain('完成时间')
  expect(wrapper.text()).toContain('退款成功 · ¥100.00')
  expect(wrapper.find('.complete-return-button').exists()).toBe(false)
})

it('建单返回订单页时清除历史状态、逾期和分页条件，显示新订单', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url ?? '')
    return response(config, page([order]))
  }
  let model!: ReturnType<typeof useOrders>
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/orders')
  wrapper = mount(
    defineComponent({
      setup() {
        model = useOrders()
        return () => h('div')
      },
    }),
    { global: { plugins: [pinia, router] } },
  )
  await flushPromises()
  model.status.value = OrderStatus.COMPLETED
  model.overdueOnly.value = true
  model.orderPage.value = 3
  await router.push('/cart')
  await router.push({ path: '/orders', query: { created: order.id } })
  await flushPromises()
  expect(model.status.value).toBe('')
  expect(model.overdueOnly.value).toBe(false)
  expect(model.orderPage.value).toBe(1)
  expect(paths.at(-1)).toBe('/api/orders?page=1&pageSize=10')
  expect(model.orderList.value[0]?.id).toBe(order.id)
  expect(document.querySelector('.el-message')?.textContent).toContain('订单 101 已创建')
})
