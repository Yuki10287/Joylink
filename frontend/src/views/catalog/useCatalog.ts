import { computed, onActivated, onDeactivated, onUnmounted, reactive, ref } from 'vue'
import { fetchGames, fetchGameById, fetchCategories } from '../../api/catalog'
import { errorInfo } from '../../shared/errors'
import type { Category, Game } from '../../domain/types'
import { CatalogPlayerRange, CatalogSort } from '../../domain/enums'
export function useCatalog() {
 const filters = reactive({ keyword: '', categoryIds: [] as string[], languages: [] as string[], playerRanges: [] as CatalogPlayerRange[], availableOnly: false })
 const sort = ref(CatalogSort.DEFAULT)
 const categories = ref<Category[]>([])
 const categoriesLoading = ref(false), categoriesError = ref('')
 let categoriesController: AbortController | undefined
 async function loadCategories() {
  categoriesController?.abort()
  const request = new AbortController(); categoriesController = request
  categoriesLoading.value = true; categoriesError.value = ''
  try {
   const result = await fetchCategories(request.signal)
   if (!request.signal.aborted) categories.value = result
  } catch (cause) {
   if (!request.signal.aborted) categoriesError.value = errorInfo(cause).message
  } finally { if (!request.signal.aborted) categoriesLoading.value = false }
 }
 const items = ref<Game[]>([])
 const total = ref(0), page = ref(1), pageSize = ref(12)
 const loading = ref(false), errorMessage = ref('')
 const loadingMore = ref(false), loadMoreError = ref(''), hasMore = ref(false)
 const hasLoaded = ref(false)
 let needsReload = true
 const detailOpen = ref(false), detailLoading = ref(false), detailError = ref('')
 const selectedGame = ref<Game | null>(null)
 let listController: AbortController | undefined
 let detailController: AbortController | undefined
 let latestListRequest = 0
 let filterTimer: ReturnType<typeof setTimeout> | undefined
 const hasActiveFilters = ref(false)
 const emptyTitle = computed(() => hasActiveFilters.value ? '没有匹配的卡带' : '目录暂时为空')
 const emptyDescription = computed(() => hasActiveFilters.value ? '可以调整筛选条件，或清除筛选查看全部卡带。' : '暂时没有上架的卡带，请稍后再来看看。')
function currentParams() {
  return {
    page: page.value,
    pageSize: pageSize.value,
    name: filters.keyword.trim(),
    categoryIds: [...filters.categoryIds],
    languages: [...filters.languages],
    playerRanges: [...filters.playerRanges],
    available: filters.availableOnly ? true : undefined,
    sort: sort.value,
  }
}

function cancelListRequest() {
  clearTimeout(filterTimer)
  filterTimer = undefined
  latestListRequest++
  listController?.abort()
}

async function loadGames() {
  cancelListRequest()
  page.value = 1
  loadingMore.value = false
  loadMoreError.value = ''
  needsReload = true
  await loadPage(false)
}

async function loadPage(append: boolean) {
  listController = new AbortController()
  const requestId = latestListRequest
  if (append) {
    loadingMore.value = true
    loadMoreError.value = ''
  } else {
    loading.value = true
    errorMessage.value = ''
  }
  const params = { ...currentParams(), page: append ? page.value + 1 : 1 }

  try {
    const result = await fetchGames(params, listController.signal)
    if (requestId !== latestListRequest) {
      return
    }

    const existingIds = new Set(items.value.map(game => game.id))
    items.value = append ? [...items.value, ...result.list.filter(game => !existingIds.has(game.id))] : result.list
    total.value = result.total
    page.value = result.page
    pageSize.value = result.pageSize
    hasActiveFilters.value = Boolean(params.name || params.categoryIds.length || params.languages.length || params.playerRanges.length || params.available)
    hasLoaded.value = true
    hasMore.value = result.list.length > 0 && result.page * result.pageSize < result.total
    needsReload = false
  } catch (cause) {
    const error = errorInfo(cause)
    if (error.name !== 'AbortError' && requestId === latestListRequest) {
      if (append) {
        loadMoreError.value = error.message || '后续卡带暂时无法读取，请重试。'
      } else {
        items.value = []
        total.value = 0
        hasMore.value = false
        errorMessage.value = error.message || '暂时无法读取目录，请稍后重试。'
      }
    }
  } finally {
    if (requestId === latestListRequest) {
      loading.value = false
      loadingMore.value = false
    }
  }
}

function applyFilters() {
  void loadGames()
}

function queueFilters() {
  cancelListRequest()
  page.value = 1
  needsReload = true
  loading.value = true
  loadingMore.value = false
  loadMoreError.value = ''
  errorMessage.value = ''
  filterTimer = setTimeout(applyFilters, 300)
}

function resetFilters() {
  Object.assign(filters, {
    keyword: '',
    categoryIds: [],
    languages: [],
    playerRanges: [],
    availableOnly: false,
  })
  applyFilters()
}

function loadMore() {
  if (!hasMore.value || loading.value || loadingMore.value || errorMessage.value) return
  return loadPage(true)
}

async function openDetail(game: Game | string) {
  detailController?.abort()
  const request = new AbortController()
  detailController = request
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  selectedGame.value = typeof game === 'string' ? null : game

  try {
    const result = await fetchGameById(typeof game === 'string' ? game : game.id, request.signal)
    if (!request.signal.aborted && detailController === request) selectedGame.value = result
  } catch (cause) {
    const error = errorInfo(cause)
    if (error.name !== 'AbortError' && detailController === request) {
      detailError.value = error.message || '暂时无法读取卡带详情。'
    }
  } finally {
    if (detailOpen.value && detailController === request) {
      detailLoading.value = false
    }
  }
}

function closeDetail() {
  detailOpen.value = false
  detailController?.abort()
  detailController = undefined
}
 onActivated(() => { if (needsReload) void loadGames(); void loadCategories() })
 onDeactivated(() => { cancelListRequest(); loading.value = false; loadingMore.value = false; closeDetail() })
 onUnmounted(() => { cancelListRequest(); categoriesController?.abort(); closeDetail() })
 return { categories, categoriesLoading, categoriesError, loadCategories, filters, sort, items, total, page, loading, loadingMore, loadMoreError, hasMore, hasLoaded, errorMessage, detailOpen, detailLoading, detailError, selectedGame, hasActiveFilters, emptyTitle, emptyDescription, applyFilters, queueFilters, resetFilters, loadMore, loadGames, openDetail, closeDetail }
}
