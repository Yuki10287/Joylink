import { computed, onActivated, onDeactivated, onUnmounted, reactive, ref } from 'vue'
import { fetchGames, fetchGameById } from '../../api/catalog'
import { errorInfo } from '../../shared/errors'
import type { Game } from '../../domain/types'
export function useCatalog() {
 const filters = reactive({ keyword: '', categoryId: '' as string | number, languageCode: '', players: '' as string | number, availableOnly: false })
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
    size: pageSize.value,
    keyword: filters.keyword.trim(),
    categoryId: filters.categoryId,
    languageCode: filters.languageCode.trim(),
    players: filters.players,
    availableOnly: filters.availableOnly ? true : undefined,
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

    items.value = Array.isArray(result.items) ? result.items : []
    total.value = Number.isFinite(Number(result.total)) ? Number(result.total) : 0
    page.value = Number(result.page) || page.value
    pageSize.value = Number(result.size) || pageSize.value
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
 onActivated(() => { void loadGames() })
 onDeactivated(closeDetail)
 onUnmounted(() => { latestListRequest++; listController?.abort(); closeDetail() })
 return { filters, items, total, page, loading, errorMessage, detailOpen, detailLoading, detailError, selectedGame, totalPages, hasActiveFilters, emptyTitle, emptyDescription, applyFilters, resetFilters, changePage, loadGames, openDetail, closeDetail }
}
