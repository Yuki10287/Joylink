import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { defineComponent, h, KeepAlive, nextTick, ref } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { fetchGames, fetchCategories } from '../api/catalog'
import type { Game, Page } from '../domain/types'
import { useCatalog } from '../views/catalog/useCatalog'
import { CatalogPlayerRange, CatalogSort } from '../domain/enums'
import { deferred, game, page } from './fixtures'

vi.mock('../api/catalog', () => ({
  fetchGames: vi.fn(),
  fetchCategories: vi.fn(),
  fetchGameById: vi.fn(),
}))

const gamesRequest = vi.mocked(fetchGames)
let catalog: ReturnType<typeof useCatalog>
let wrapper: VueWrapper
let visible = ref(true)

beforeEach(async () => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  vi.mocked(fetchCategories).mockResolvedValue([])
  gamesRequest.mockImplementation(async params => ({
    ...page([game]), total: 36, page: params?.page ?? 1, pageSize: 12,
  }))
  visible = ref(true)
  const Catalog = defineComponent({
    setup() { catalog = useCatalog(); return () => h('div') },
  })
  wrapper = mount(defineComponent({
    setup: () => () => h(KeepAlive, null, { default: () => visible.value ? h(Catalog) : h('div') }),
  }))
  await flushPromises()
  gamesRequest.mockClear()
})

afterEach(() => {
  wrapper.unmount()
  vi.resetAllMocks()
  vi.useRealTimers()
})

it('名称连续输入合并为一次查询，并保留人数复选和回到第一页', async () => {
  catalog.changePage(2)
  await flushPromises()
  expect(catalog.page.value).toBe(2)
  gamesRequest.mockClear()
  catalog.filters.keyword = '马'
  catalog.queueFilters()
  await vi.advanceTimersByTimeAsync(200)
  catalog.filters.keyword = '马力欧'
  catalog.filters.playerRanges = [CatalogPlayerRange.SINGLE, CatalogPlayerRange.ONE_TO_TWO]
  catalog.queueFilters()
  expect(catalog.page.value).toBe(1)
  expect(catalog.items.value).toEqual([game])
  expect(catalog.loading.value).toBe(true)
  await vi.advanceTimersByTimeAsync(299)
  expect(gamesRequest).not.toHaveBeenCalled()
  await vi.advanceTimersByTimeAsync(1)
  expect(gamesRequest).toHaveBeenCalledTimes(1)
  expect(gamesRequest.mock.calls[0]?.[0]).toMatchObject({ page: 1, name: '马力欧', playerRanges: [CatalogPlayerRange.SINGLE, CatalogPlayerRange.ONE_TO_TWO] })
  expect(catalog.loading.value).toBe(false)
})

it('立即筛选会取消待执行的输入查询，不重复发请求', async () => {
  catalog.filters.keyword = '塞尔达'
  catalog.queueFilters()
  catalog.filters.categoryIds = ['42', '43']
  catalog.applyFilters()
  await flushPromises()
  expect(gamesRequest).toHaveBeenCalledTimes(1)
  expect(gamesRequest.mock.calls[0]?.[0]).toMatchObject({ name: '塞尔达', categoryIds: ['42', '43'], page: 1 })
  await vi.advanceTimersByTimeAsync(300)
  expect(gamesRequest).toHaveBeenCalledTimes(1)
})

it('重置立即清除全部筛选并取消待执行查询', async () => {
  Object.assign(catalog.filters, { keyword: '马力欧', categoryIds: ['42', '43'], languages: ['zh-CN', 'en-US'], playerRanges: [CatalogPlayerRange.SINGLE, CatalogPlayerRange.ONE_TO_TWO], availableOnly: true })
  catalog.queueFilters()
  catalog.resetFilters()
  await flushPromises()
  expect(gamesRequest).toHaveBeenCalledTimes(1)
  expect(gamesRequest.mock.calls[0]?.[0]).toEqual({
    page: 1, pageSize: 12, name: '', categoryIds: [], languages: [], playerRanges: [], available: undefined, sort: CatalogSort.DEFAULT,
  })
  expect(catalog.hasActiveFilters.value).toBe(false)
  await vi.advanceTimersByTimeAsync(300)
  expect(gamesRequest).toHaveBeenCalledTimes(1)
})

it.each([CatalogSort.DEPOSIT_ASC, CatalogSort.DEPOSIT_DESC])('切换 %s 回到第一页并保留搜索筛选，翻页和清除条件保留排序方式', async sort => {
  catalog.changePage(2)
  await flushPromises()
  Object.assign(catalog.filters, { keyword: '马力欧', categoryIds: ['42', '43'], availableOnly: true })
  catalog.sort.value = sort
  catalog.applyFilters()
  await flushPromises()
  expect(gamesRequest.mock.calls.at(-1)?.[0]).toMatchObject({
    page: 1, name: '马力欧', categoryIds: ['42', '43'], available: true, sort,
  })
  catalog.changePage(2)
  await flushPromises()
  expect(gamesRequest.mock.calls.at(-1)?.[0]).toMatchObject({ page: 2, sort })
  catalog.resetFilters()
  await flushPromises()
  expect(gamesRequest.mock.calls.at(-1)?.[0]).toMatchObject({ page: 1, name: '', sort })
  expect(catalog.hasActiveFilters.value).toBe(false)
})

it.each([false, true])('过期响应不会覆盖列表，响应在最新结果之后返回=%s', async late => {
  const oldResponse = deferred<Page<Game>>()
  gamesRequest.mockReturnValueOnce(oldResponse.promise)
  catalog.filters.keyword = '旧条件'
  catalog.applyFilters()
  const oldSignal = gamesRequest.mock.calls[0]?.[1]
  catalog.filters.keyword = '新条件'
  catalog.queueFilters()
  expect(oldSignal?.aborted).toBe(true)
  const newestGame = { ...game, name: '最新匹配卡带' }
  gamesRequest.mockResolvedValueOnce(page([newestGame]))
  if (late) await vi.advanceTimersByTimeAsync(300)
  oldResponse.resolve(page([{ ...game, name: '过期结果' }]))
  await flushPromises()
  expect(catalog.items.value).toEqual([late ? newestGame : game])
  expect(catalog.loading.value).toBe(!late)
  if (!late) await vi.advanceTimersByTimeAsync(300)
  expect(catalog.items.value).toEqual([newestGame])
  expect(catalog.hasActiveFilters.value).toBe(true)
})

it('离开缓存目录页会取消待执行筛选，返回后按保留条件读取', async () => {
  catalog.filters.keyword = '马力欧'
  catalog.queueFilters()
  visible.value = false
  await nextTick()
  await vi.advanceTimersByTimeAsync(300)
  expect(gamesRequest).not.toHaveBeenCalled()
  visible.value = true
  await nextTick()
  await flushPromises()
  expect(gamesRequest).toHaveBeenCalledTimes(1)
  expect(gamesRequest.mock.calls[0]?.[0]).toMatchObject({ name: '马力欧', page: 1 })
})

it('离开目录页时取消在途查询，后到响应不修改缓存列表', async () => {
  const oldResponse = deferred<Page<Game>>()
  gamesRequest.mockReturnValueOnce(oldResponse.promise)
  catalog.filters.availableOnly = true
  catalog.applyFilters()
  const signal = gamesRequest.mock.calls[0]?.[1]
  visible.value = false
  await nextTick()
  expect(signal?.aborted).toBe(true)
  oldResponse.resolve(page([]))
  await flushPromises()
  expect(catalog.items.value).toEqual([game])
  expect(catalog.loading.value).toBe(false)
})
