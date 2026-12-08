import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { ElSelect } from 'element-plus'
import { createMemoryHistory, RouterView } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { ErrorCode, MailAttemptState, OrderStatus, SiteView } from '../domain/enums'
import {
  ActorKind,
  EntityType,
  OperationAction,
  OperationResult,
  OperationSource,
  type OperationLog,
} from '../domain/operations'
import { admin, customer, deferred, delivery, game, order, page, rejectResponse, response } from './fixtures'
import AdminCategoriesView from '../views/admin/AdminCategoriesView.vue'
import AdminCatalogView from '../views/admin/AdminCatalogView.vue'
import AdminOrdersView from '../views/admin/AdminOrdersView.vue'
import AdminStatisticsView from '../views/admin/AdminStatisticsView.vue'
import AdminLogsView from '../views/admin/AdminLogsView.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  setActivePinia(pinia)
  useSessionStore().currentUser = admin
})
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  disposePinia(pinia)
  http.defaults.adapter = original
  document.body.innerHTML = ''
})
function button(label: string) {
  const found = Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find(
    (item) => item.textContent?.trim() === label,
  )
  if (!found) throw new Error('未找到按钮：' + label)
  return found
}
async function render(
  component:
    | typeof AdminCategoriesView
    | typeof AdminCatalogView
    | typeof AdminOrdersView
    | typeof AdminStatisticsView
    | typeof AdminLogsView,
) {
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/admin/orders')
  wrapper = mount(component === AdminOrdersView ? RouterView : component, { attachTo: document.body, global: { plugins: [pinia, router] } })
  return flushPromises()
}

it('分类新增校验名称，编辑可停用，非空分类删除被拒绝时保留记录', async () => {
  const category = { id: '18', name: '冒险', enabled: true }
  const writes: [string, unknown][] = []
  http.defaults.adapter = async (config) => {
    if (config.method === 'delete') {
      writes.push([config.url!, undefined])
      return rejectResponse(config, 409, {
        code: ErrorCode.CATEGORY_NOT_EMPTY,
        message: '分类中仍有游戏，不能删除',
      })
    }
    if (config.method === 'post' || config.method === 'put') {
      const input = JSON.parse(config.data)
      writes.push([config.url!, input])
      Object.assign(category, input)
      return response(config, category)
    }
    return response(config, [category])
  }
  await render(AdminCategoriesView)
  button('新增分类').focus()
  button('新增分类').click()
  await flushPromises()
  expect(document.querySelector('[role="dialog"]')).toBeNull()
  expect(document.activeElement?.textContent).toBe('新增分类')
  button('保存分类').click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  button('取消').click()
  await flushPromises()
  expect(document.activeElement).toBe(button('新增分类'))
  button('编辑分类').click()
  await flushPromises()
  const checkbox = document.querySelector<HTMLInputElement>('.in-page-panel input[type="checkbox"]')!
  checkbox.click()
  button('保存分类').click()
  await flushPromises()
  expect(writes[0]).toEqual(['/api/admin/categories/18', { name: '冒险', enabled: false }])
  expect(wrapper!.text()).toContain('停用')
  button('删除').click()
  await flushPromises()
  expect(writes).toHaveLength(1)
  await expect.poll(() => button('删除分类')).toBeDefined()
  button('删除分类').click()
  await flushPromises()
  expect(wrapper!.text()).toContain('分类中仍有游戏，不能删除')
  expect(wrapper!.findAll('.el-table__body tbody tr')).toHaveLength(1)
})

it('库存只提交新总量；并发占用导致拒绝时显示原因并保留旧库存，成功后刷新', async () => {
  let current = { ...game, totalStock: 5, occupiedStock: 3, availableStock: 2 }
  let reject = true
  const writes: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.url === '/api/admin/categories')
      return response(config, [{ id: game.categoryId, name: '冒险', enabled: true }])
    if (config.method === 'put') {
      writes.push([config.url, JSON.parse(config.data)])
      if (reject)
        return rejectResponse(config, 409, {
          code: ErrorCode.STOCK_BELOW_OCCUPIED,
          message: '新总库存低于当前占用量',
        })
      current = { ...current, totalStock: 6, availableStock: 3 }
      return response(config, current)
    }
    return response(config, page([current]))
  }
  await render(AdminCatalogView)
  button('调整库存').click()
  await flushPromises()
  const input = document.querySelector<HTMLInputElement>('.in-page-panel input[role="spinbutton"]')!
  input.value = '6'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  input.dispatchEvent(new Event('change', { bubbles: true }))
  button('保存库存').click()
  await flushPromises()
  expect(document.body.textContent).toContain('新总库存低于当前占用量')
  expect(wrapper!.text()).toContain('可租 2 张')
  expect(wrapper!.text()).toContain('占用 3 / 总量 5')
  reject = false
  button('保存库存').click()
  await flushPromises()
  expect(writes).toEqual([
    ['/api/admin/games/1/stock', { totalStock: 6 }],
    ['/api/admin/games/1/stock', { totalStock: 6 }],
  ])
  expect(wrapper!.text()).toContain('可租 3 张')
  expect(wrapper!.text()).toContain('占用 3 / 总量 6')
})

it('逾期筛选请求后端全部阶段的逾期订单，并显示逾期天数', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url!)
    return response(config, page([{ ...order, status: OrderStatus.RENTING, overdueDays: 2 }]))
  }
  await render(AdminOrdersView)
  await wrapper!.get('input[type="checkbox"]').setValue(true)
  await flushPromises()
  expect(paths.at(-1)).toBe('/api/admin/orders?page=1&pageSize=10&overdue=true')
  expect(wrapper!.text()).toContain('逾期 2 天')
})

it('邮件历史按页读取，旧失败记录不允许绕过最新请求的重试限制', async () => {
  const paths: string[] = []
  const shipped = {
    ...order,
    status: OrderStatus.SHIPPED,
    shippedAt: order.createdAt,
    shippingTracking: 'SHIP-101',
  }
  const latest = { ...delivery.latestAttempt, state: MailAttemptState.UNKNOWN }
  http.defaults.adapter = async (config) => {
    paths.push(config.url!)
    if (config.url?.includes('/attempts?'))
      return response(config, {
        ...page([{ ...latest, id: '199', state: MailAttemptState.FAILED, failureReason: '邮件服务拒绝' }]),
        total: 6,
        page: config.url.includes('page=2') ? 2 : 1,
        pageSize: 5,
      })
    if (config.url?.endsWith('/shipment-notice'))
      return response(config, { ...delivery, latestAttempt: latest })
    return response(config, config.url?.includes('?') ? page([shipped]) : shipped)
  }
  await render(AdminOrdersView)
  await wrapper!.get('.admin-order-row').trigger('click')
  await expect.poll(() => wrapper!.find('.admin-detail').exists()).toBe(true)
  await flushPromises()
  expect(wrapper!.text()).toContain(delivery.recipientEmail)
  expect(wrapper!.text()).toContain('邮件服务拒绝')
  expect(wrapper!.text()).not.toContain('重试发货邮件')
  await wrapper!.get('.admin-shipment-result .btn-next').trigger('click')
  await flushPromises()
  expect(paths.at(-1)).toBe('/api/admin/orders/101/shipment-notice/attempts?page=2&pageSize=5')
})

it('管理订单独立详情返回后保留筛选并重新读取最新列表', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url!)
    return response(config, config.url?.includes('?') ? page([order]) : order)
  }
  await render(AdminOrdersView)
  await wrapper!.get('input[type="checkbox"]').setValue(true)
  await flushPromises()
  const entry = wrapper!.get('.admin-order-row').element as HTMLButtonElement
  entry.focus()
  entry.click()
  await expect.poll(() => wrapper!.find('.admin-detail').exists()).toBe(true)
  await flushPromises()
  expect(wrapper!.find('.admin-list-pane').exists()).toBe(false)
  expect(wrapper!.get('.admin-detail').isVisible()).toBe(true)
  const reads = paths.length
  button('返回订单列表').click()
  await expect.poll(() => wrapper!.find('.admin-list-pane').exists()).toBe(true)
  await flushPromises()
  expect(wrapper!.get('.admin-list-pane').isVisible()).toBe(true)
  expect((wrapper!.get('input[type="checkbox"]').element as HTMLInputElement).checked).toBe(true)
  expect(paths.length).toBeGreaterThan(reads)
  expect(paths.at(-1)).toContain('overdue=true')
})

it('统计展示服务端全历史结果，刷新失败不伪造零收入', async () => {
  let fails = false
  http.defaults.adapter = async (config) =>
    fails
      ? rejectResponse(config, 503, { code: ErrorCode.SERVICE_UNAVAILABLE, message: '统计暂不可用' })
      : response(config, {
          orderCount: 3,
          simulatedRentIncome: '28.80',
          games: [{ gameId: game.id, gameName: game.name, rentalCount: 2 }],
        })
  await render(AdminStatisticsView)
  expect(wrapper!.text()).toContain('¥28.80')
  expect(wrapper!.text()).toContain('订单总数3')
  expect(wrapper!.text()).toContain(game.name)
  fails = true
  button('刷新统计').click()
  await flushPromises()
  expect(wrapper!.text()).toContain('统计暂不可用')
  expect(wrapper!.text()).not.toContain('¥0.00')
  expect(wrapper!.find('.stat-grid').exists()).toBe(false)
})

const log: OperationLog = {
  id: '900',
  actorKind: ActorKind.ADMIN,
  actorId: admin.id,
  source: OperationSource.REQUEST,
  action: OperationAction.GAME_STOCK_CHANGED,
  entityType: EntityType.GAME,
  entityId: '9007199254740993',
  result: OperationResult.SUCCESS,
  detail: { totalStock: 6, occupiedStock: 3 },
  occurredAt: order.createdAt,
  recordedAt: order.createdAt,
}
it('日志按操作、对象、编号和结果查询，分页保留已提交条件，详情展示库存记录', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url!)
    return response(config, { ...page([log]), total: 11, page: config.url?.includes('page=2') ? 2 : 1 })
  }
  await render(AdminLogsView)
  const selects = wrapper!.findAllComponents(ElSelect)
  selects[0]!.vm.$emit('update:modelValue', OperationAction.GAME_STOCK_CHANGED)
  selects[1]!.vm.$emit('update:modelValue', EntityType.GAME)
  selects[2]!.vm.$emit('update:modelValue', OperationResult.SUCCESS)
  await wrapper!.get('input[placeholder="输入对象编号"]').setValue(log.entityId)
  await wrapper!.get('form').trigger('submit')
  await flushPromises()
  expect(paths.at(-1)).toContain('entityId=9007199254740993')
  expect(paths.at(-1)).toContain('action=GAME_STOCK_CHANGED&entityType=GAME')
  expect(paths.at(-1)).toContain('result=SUCCESS')
  await wrapper!.get('input[placeholder="输入对象编号"]').setValue('123')
  await wrapper!.get('.btn-next').trigger('click')
  await flushPromises()
  expect(paths.at(-1)).toContain('page=2')
  expect(paths.at(-1)).toContain('entityId=9007199254740993')
  button('查看详情').click()
  await flushPromises()
  expect(document.body.textContent).toContain('总库存')
  expect(document.body.textContent).toContain('订单占用')
})

it('会话失效时清空日志，并忽略尚未返回的旧请求', async () => {
  const pending = deferred<ReturnType<typeof response>>()
  http.defaults.adapter = () => pending.promise
  await render(AdminLogsView)
  useSessionStore().clear(true)
  pending.resolve(response({} as never, page([log])))
  await flushPromises()
  expect(wrapper!.text()).not.toContain(log.entityId)
  expect(wrapper!.find('.log-facts').exists()).toBe(false)
})

it.each(['/admin/categories', '/admin/statistics', '/admin/logs'])(
  '顾客不可访问新增管理页面 %s',
  async (path) => {
    useSessionStore().currentUser = customer
    http.defaults.adapter = async (config) => response(config, customer)
    const router = createAppRouter(pinia, createMemoryHistory())
    await router.push(path)
    expect(router.currentRoute.value.name).toBe(SiteView.CATALOG)
  },
)
