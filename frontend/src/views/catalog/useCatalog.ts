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
 const hasLoaded = ref(false)
 const detailOpen = ref(false), detailLoading = ref(false), detailError = ref('')
 const selectedGame = ref<Game | null>(null)
 let listController: AbortController | undefined
 let detailController: AbortController | undefined
 let latestListRequest = 0
 let filterTimer: ReturnType<typeof setTimeout> | undefined
 const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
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

async function loadGames({ resetPage = false } = {}) {
  if (resetPage) {
    page.value = 1
  }

  cancelListRequest()
  listController = new AbortController()
  const requestId = latestListRequest
  loading.value = true
  errorMessage.value = ''
  const params = currentParams()

  try {
    const result = await fetchGames(params, listController.signal)
    if (requestId !== latestListRequest) {
      return
    }

    items.value = result.list
    total.value = result.total
    page.value = result.page
    pageSize.value = result.pageSize
    hasActiveFilters.value = Boolean(params.name || params.categoryIds.length || params.languages.length || params.playerRanges.length || params.available)
    hasLoaded.value = true
  } catch (cause) {
    const error = errorInfo(cause)
    if (error.name !== 'AbortError' && requestId === latestListRequest) {
      items.value = []
      total.value = 0
      errorMessage.value = error.message || '暂时无法读取目录，请稍后重试。'
    }
  } finally {
    if (requestId === latestListRequest) {
      loading.value = false
    }
  }
}

function applyFilters() {
  void loadGames({ resetPage: true })
}

function queueFilters() {
  cancelListRequest()
  page.value = 1
  loading.value = true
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

function changePage(nextPage: number) {
  const safePage = Math.min(Math.max(1, nextPage), totalPages.value)
  if (safePage !== page.value) {
    page.value = safePage
    loadGames()
  }
}

async function openDetail(game: Game) {
  detailController?.abort()
  const request = new AbortController()
  detailController = request
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  selectedGame.value = game

  try {
    const result = await fetchGameById(game.id, request.signal)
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
 onActivated(() => { void loadGames(); void loadCategories() })
 onDeactivated(() => { cancelListRequest(); loading.value = false; closeDetail() })
 onUnmounted(() => { cancelListRequest(); categoriesController?.abort(); closeDetail() })
 return { categories, categoriesLoading, categoriesError, loadCategories, filters, sort, items, total, page, loading, hasLoaded, errorMessage, detailOpen, detailLoading, detailError, selectedGame, totalPages, hasActiveFilters, emptyTitle, emptyDescription, applyFilters, queueFilters, resetFilters, changePage, loadGames, openDetail, closeDetail }
}
