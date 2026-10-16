import { computed, onActivated, onDeactivated, onUnmounted, reactive, ref } from 'vue'
import { fetchGames, fetchGameById, fetchCategories } from '../../api/catalog'
import { errorInfo } from '../../shared/errors'
import type { Category, Game } from '../../domain/types'
export function useCatalog() {
 const filters = reactive({ keyword: '', categoryId: '', languageCode: '', players: '' as number | '', availableOnly: false })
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
 const detailOpen = ref(false), detailLoading = ref(false), detailError = ref('')
 const selectedGame = ref<Game | null>(null)
 let listController: AbortController | undefined
 let detailController: AbortController | undefined
 let latestListRequest = 0
 const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
 const hasActiveFilters = computed(() => Boolean(filters.keyword.trim() || filters.categoryId || filters.languageCode.trim() || filters.players || filters.availableOnly))
 const emptyTitle = computed(() => hasActiveFilters.value ? '没有匹配的卡带' : '目录暂时为空')
 const emptyDescription = computed(() => hasActiveFilters.value ? '可以调整筛选条件后重新查询。' : '接口当前返回空列表，页面不会自行填入演示数据。')
function currentParams() {
  return {
    page: page.value,
    pageSize: pageSize.value,
    name: filters.keyword.trim(),
    categoryId: filters.categoryId,
    language: filters.languageCode.trim(),
    playerCount: filters.players,
    available: filters.availableOnly ? true : undefined,
  }
}

async function loadGames({ resetPage = false } = {}) {
  if (resetPage) {
    page.value = 1
  }

  listController?.abort()
  listController = new AbortController()
  const requestId = ++latestListRequest
  loading.value = true
  errorMessage.value = ''

  try {
    const result = await fetchGames(currentParams(), listController.signal)
    if (requestId !== latestListRequest) {
      return
    }

    items.value = result.list
    total.value = result.total
    page.value = result.page
    pageSize.value = result.pageSize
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
  loadGames({ resetPage: true })
}

function resetFilters() {
  Object.assign(filters, {
    keyword: '',
    categoryId: '',
    languageCode: '',
    players: '',
    availableOnly: false,
  })
  loadGames({ resetPage: true })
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
 onDeactivated(closeDetail)
 onUnmounted(() => { latestListRequest++; listController?.abort(); categoriesController?.abort(); closeDetail() })
 return { categories, categoriesLoading, categoriesError, loadCategories, filters, items, total, page, loading, errorMessage, detailOpen, detailLoading, detailError, selectedGame, totalPages, hasActiveFilters, emptyTitle, emptyDescription, applyFilters, resetFilters, changePage, loadGames, openDetail, closeDetail }
}
