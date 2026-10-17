<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElDialog,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElOption,
  ElPopover,
  ElSelect,
  ElSkeleton,
} from 'element-plus'
import { computed, onActivated, onDeactivated, onUnmounted, ref, watch, watchEffect } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { useCatalog } from './useCatalog'
import GameCover from '../../components/GameCover.vue'
import { useCartStore } from '../../stores/cart'
import { useSessionStore } from '../../stores/session'
import { CatalogPlayerRange, SiteView, UserRole, catalogPlayerRangeLabels, catalogSortLabels } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages, languageNames } from '../../shared/format'
import './catalog.css'
const {
  categories,
  categoriesLoading,
  categoriesError,
  loadCategories,
  filters,
  sort,
  items,
  total,
  loading,
  loadingMore,
  loadMoreError,
  hasMore,
  hasLoaded,
  errorMessage,
  detailOpen,
  detailLoading,
  detailError,
  selectedGame,
  hasActiveFilters,
  emptyTitle,
  emptyDescription,
  applyFilters,
  queueFilters,
  resetFilters,
  loadMore,
  loadGames,
  openDetail,
  closeDetail,
} = useCatalog()
const cartStore = useCartStore()
const session = useSessionStore()
const isAdmin = computed(() => session.currentUser?.role === UserRole.ADMIN)
const { cartNotice, cartError, cartAction } = storeToRefs(cartStore)
const { isInCart, cartButtonLabel } = cartStore
const router = useRouter()
const route = useRoute()
const filtersOpen = ref(false)
const loadMoreSentinel = ref<HTMLElement>()
const searchInput = ref<InstanceType<typeof ElInput>>()
const active = ref(false)
const showBackTop = ref(false)
watch([() => route.query.game, active], ([gameId, isActive]) => {
  if (isActive && typeof gameId === 'string' && gameId) void openDetail(gameId)
})
function closeLinkedDetail() {
  closeDetail()
  if (active.value && route.query.game) {
    const { game: _game, ...query } = route.query
    void router.replace({ query })
  }
}

function updateBackTop() { showBackTop.value = window.scrollY > 480 }
function backToTop() {
  searchInput.value?.input?.focus({ preventScroll: true })
  window.scrollTo({ top: 0, behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' })
}
function stopScrollListener() { window.removeEventListener('scroll', updateBackTop) }
onActivated(() => {
  active.value = true
  updateBackTop()
  window.addEventListener('scroll', updateBackTop, { passive: true })
})
onDeactivated(() => {
  active.value = false
  filtersOpen.value = false
  stopScrollListener()
})
onUnmounted(stopScrollListener)
watchEffect(onCleanup => {
  if (!active.value || loading.value || loadingMore.value || loadMoreError.value || !hasMore.value || !loadMoreSentinel.value) return
  const observer = new IntersectionObserver(entries => {
    if (entries.some(entry => entry.isIntersecting)) void loadMore()
  }, { rootMargin: '240px 0px' })
  observer.observe(loadMoreSentinel.value)
  onCleanup(() => observer.disconnect())
})
type ActiveFilter =
  | { key: 'categoryIds' | 'languages'; value: string; label: string }
  | { key: 'playerRanges'; value: CatalogPlayerRange; label: string }
const activeFilters = computed(() => {
  const selected: ActiveFilter[] = []
  filters.categoryIds.forEach(value => selected.push({
    key: 'categoryIds', value, label: categories.value.find(category => category.id === value)?.name ?? value,
  }))
  filters.languages.forEach(value => selected.push({ key: 'languages', value, label: languageNames[value] ?? value }))
  filters.playerRanges.forEach(value => selected.push({ key: 'playerRanges', value, label: catalogPlayerRangeLabels[value] }))
  return selected
})
function removeFilter(filter: ActiveFilter) {
  if (filter.key === 'playerRanges') filters.playerRanges = filters.playerRanges.filter(value => value !== filter.value)
  else filters[filter.key] = filters[filter.key].filter(value => value !== filter.value)
  applyFilters()
}
function clearGroup(key: 'categoryIds' | 'languages' | 'playerRanges') {
  filters[key] = []
  applyFilters()
}
function toggleSelection<T>(values: T[], value: T) {
  const index = values.indexOf(value)
  if (index === -1) values.push(value)
  else values.splice(index, 1)
  applyFilters()
}
function clearRefinements() {
  Object.assign(filters, { categoryIds: [], languages: [], playerRanges: [] })
  applyFilters()
}
function submitFilterInput(event: Event | KeyboardEvent) {
  if (event instanceof KeyboardEvent && event.isComposing) return
  event.preventDefault()
  applyFilters()
}
function cardLanguage(languages: string[]) {
  const chinese = ['zh-CN', 'zh-TW'].find(code => languages.includes(code))
  return chinese ? formatLanguages([chinese]) : formatLanguages(languages, 1)
}

async function addToCart(game: Game) {
  await session.ensureLoaded()
  if (!session.currentUser) {
    await router.push({ name: SiteView.LOGIN, query: { redirect: route.fullPath } })
    return
  }
  await cartStore.addToCart(game)
}
</script>
<template>
  <h1 class="catalog-title">卡带库</h1>

  <ElAlert
    v-if="cartNotice || cartError"
    :title="cartError || cartNotice"
    :type="cartError ? 'error' : 'success'"
    :closable="false"
    show-icon
    ><a class="inline-link" href="#/cart">查看租赁车</a></ElAlert
  >
  <section
    id="catalog-browse"
    class="filter-panel"
    aria-label="筛选卡带"
  >
    <ElForm class="filter-form" role="search" aria-label="搜索和筛选卡带" label-position="top" @submit.prevent="applyFilters">
      <div class="catalog-toolbar">
        <ElFormItem class="search-field" label="搜索游戏"
          ><ElInput
            ref="searchInput"
            v-model="filters.keyword"
            type="search"
            name="game-name"
            aria-label="搜索游戏"
            placeholder="搜索游戏名称…"
            autocomplete="off"
            enterkeyhint="search"
            clearable
            @input="queueFilters"
            @clear="applyFilters"
            @keydown.enter="submitFilterInput"
          >
            <template #prefix>
              <svg class="search-icon" aria-hidden="true" viewBox="0 0 24 24">
                <circle cx="10.5" cy="10.5" r="6.5" />
                <path d="m16 16 4 4" />
              </svg>
            </template>
          </ElInput>
        </ElFormItem>
        <div class="catalog-filter-controls">
        <ElCheckbox v-model="filters.availableOnly" class="stock-filter" name="available-only" @change="applyFilters">只看有库存</ElCheckbox>
        <ElPopover
          id="catalog-filter-options"
          v-model:visible="filtersOpen"
          trigger="click"
          transition="el-zoom-in-top"
          placement="bottom-end"
          width="min(820px, calc(100vw - 32px))"
          :show-arrow="false"
          :teleported="false"
          :hide-after="0"
          :persistent="false"
          focus-on-show
          role="dialog"
          aria-label="筛选卡带"
          popper-class="catalog-filter-popover"
        >
          <template #reference>
            <ElButton class="filter-toggle" :class="{ 'is-active': filtersOpen || activeFilters.length > 0 }">
              <svg class="filter-icon" aria-hidden="true" viewBox="0 0 24 24">
                <path d="M4 7h6m4 0h6M4 17h10m4 0h2" />
                <circle cx="12" cy="7" r="2" /><circle cx="16" cy="17" r="2" />
              </svg>
              <span>筛选<span v-if="activeFilters.length"> · {{ activeFilters.length }}</span></span>
              <svg class="filter-chevron" :class="{ 'is-open': filtersOpen }" aria-hidden="true" viewBox="0 0 24 24"><path d="m7 10 5 5 5-5" /></svg>
            </ElButton>
          </template>
          <div class="filter-options">
            <div class="filter-group">
              <span class="filter-group-label">游戏分类</span>
              <div class="filter-group-options">
                <button class="filter-any" type="button" :aria-pressed="!filters.categoryIds.length" aria-label="分类不限" @click="clearGroup('categoryIds')">不限</button>
                <div class="filter-choices" role="group" aria-label="游戏分类">
                  <button v-for="category in categories" :key="category.id" type="button" class="filter-choice" :aria-pressed="filters.categoryIds.includes(category.id)" @click="toggleSelection(filters.categoryIds, category.id)">{{ category.name }}</button>
                </div>
                <span v-if="categoriesLoading" class="filter-group-status" role="status">正在读取分类…</span>
                <ElAlert v-else-if="categoriesError" :title="categoriesError" type="error" :closable="false">
                  <ElButton text @click="loadCategories">重新读取分类</ElButton>
                </ElAlert>
                <span v-else-if="!categories.length" class="filter-group-status">暂无分类</span>
              </div>
            </div>
            <div class="filter-group">
              <span class="filter-group-label">游戏语言</span>
              <div class="filter-group-options">
                <button class="filter-any" type="button" :aria-pressed="!filters.languages.length" aria-label="语言不限" @click="clearGroup('languages')">不限</button>
                <div class="filter-choices" role="group" aria-label="游戏语言">
                  <button v-for="(name, code) in languageNames" :key="code" type="button" class="filter-choice" :aria-pressed="filters.languages.includes(code)" @click="toggleSelection(filters.languages, code)">{{ name }}</button>
                </div>
              </div>
            </div>
            <div class="filter-group">
              <span class="filter-group-label">支持人数</span>
              <div class="filter-group-options">
                <button class="filter-any" type="button" :aria-pressed="!filters.playerRanges.length" aria-label="人数不限" @click="clearGroup('playerRanges')">不限</button>
                <div class="filter-choices" role="group" aria-label="支持人数">
                  <button v-for="(label, value) in catalogPlayerRangeLabels" :key="value" type="button" class="filter-choice" :aria-pressed="filters.playerRanges.includes(value)" @click="toggleSelection(filters.playerRanges, value)">{{ label }}</button>
                </div>
              </div>
            </div>
          </div>
          <div class="filter-panel-footer">
            <div class="filter-panel-actions">
              <ElButton text :disabled="!activeFilters.length" @click="clearRefinements">清除筛选</ElButton>
              <ElButton text type="primary" @click="filtersOpen = false">收起筛选</ElButton>
            </div>
          </div>
        </ElPopover>
        </div>
        <ElFormItem class="sort-field" label="排序">
          <ElSelect v-model="sort" name="catalog-sort" aria-label="排序" @change="applyFilters">
            <ElOption v-for="(label, value) in catalogSortLabels" :key="value" :label="label" :value="value" />
          </ElSelect>
        </ElFormItem>
      </div>
      <div v-if="activeFilters.length" class="active-filters" aria-label="已选筛选条件">
        <button
          v-for="filter in activeFilters" :key="`${filter.key}:${filter.value}`" type="button" class="filter-chip"
          :aria-label="`移除筛选：${filter.label}`" @click="removeFilter(filter)"
        >
          <span>{{ filter.label }}</span>
          <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 7 10 10M7 17 17 7" /></svg>
        </button>
        <ElButton class="clear-filters" type="primary" text @click="clearRefinements">清除筛选</ElButton>
      </div>
    </ElForm>
  </section>
  <section class="results-section" :aria-busy="loading || loadingMore" aria-labelledby="results-title">
    <div class="results-heading">
      <h2 id="results-title">在架卡带</h2>
      <div class="results-meta">
        <p class="catalog-rental-note">租期 3～30 天</p>
        <p v-if="!errorMessage" class="result-count" role="status" aria-atomic="true">{{ loading ? '正在更新…' : `共 ${total} 条` }}</p>
      </div>
    </div>
    <div
      v-if="loading && !hasLoaded"
      class="game-grid catalog-loading"
      aria-label="正在读取目录"
      aria-busy="true"
    >
      <div v-for="placeholder in 12" :key="placeholder" class="game-loading-card">
        <div class="cover-loading"></div>
        <ElSkeleton :rows="2" animated />
      </div>
    </div>
    <ElAlert v-else-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon
      ><ElButton text @click="loadGames()">再试一次</ElButton></ElAlert
    >
    <div v-else-if="items.length" class="game-grid">
      <article v-for="game in items" :key="game.id" class="game-card">
        <button
          class="game-cover-button"
          :aria-label="`查看《${game.name}》详情`"
          @click="openDetail(game)"
        >
          <GameCover :src="game.coverUrl" :name="game.name" />
          <span class="stock-label" :class="{ 'stock-empty': game.availableStock <= 0 }">
            {{ game.availableStock > 0 ? `可租 ${game.availableStock} 张` : '暂无库存' }}
          </span>
        </button>
        <div class="game-content">
          <h3>
            <button class="game-title-button" :title="game.name" @click="openDetail(game)">{{ game.name }}</button>
          </h3>
          <p class="game-facts">
            <span :title="formatLanguages(game.languages)">{{ cardLanguage(game.languages) }}</span>
            <span>{{ formatPlayers(game) }}</span>
          </p>
          <div class="card-actions">
            <div class="card-pricing">
              <p class="daily-rent">
                <strong>{{ formatMoney(game.dailyRent) }}</strong><span>/ 天</span>
              </p>
              <p class="card-deposit">押金 {{ formatMoney(game.deposit) }}</p>
            </div>
            <ElButton
              class="cart-icon-button"
              type="primary"
              plain
              :title="game.availableStock <= 0 ? '暂无库存' : cartButtonLabel(game)"
              :aria-label="game.availableStock <= 0 ? '暂无库存' : cartButtonLabel(game)"
              :loading="cartAction === `add:${game.id}`"
              :disabled="
                isAdmin || isInCart(game) || Boolean(cartAction) || game.availableStock <= 0
              "
              @click="addToCart(game)"
            >
              <!-- Phosphor Icons，MIT 许可见 public/licenses/phosphor-icons.txt。 -->
              <svg
                v-if="cartAction !== `add:${game.id}`"
                class="cart-glyph"
                aria-hidden="true"
                viewBox="0 0 256 256"
              >
                <path
                  v-if="isInCart(game)"
                  d="M229.66,77.66l-128,128a8,8,0,0,1-11.32,0l-56-56a8,8,0,0,1,11.32-11.32L96,188.69,218.34,66.34a8,8,0,0,1,11.32,11.32Z"
                />
                <path
                  v-else
                  d="M104,216a16,16,0,1,1-16-16A16,16,0,0,1,104,216Zm88-16a16,16,0,1,0,16,16A16,16,0,0,0,192,200ZM239.71,74.14l-25.64,92.28A24.06,24.06,0,0,1,191,184H92.16A24.06,24.06,0,0,1,69,166.42L33.92,40H16a8,8,0,0,1,0-16H40a8,8,0,0,1,7.71,5.86L57.19,64H232a8,8,0,0,1,7.71,10.14ZM221.47,80H61.64l22.81,82.14A8,8,0,0,0,92.16,168H191a8,8,0,0,0,7.71-5.86Z"
                />
              </svg>
            </ElButton>
          </div>
        </div>
      </article>
    </div>
    <ElEmpty v-else :description="emptyTitle" :image-size="90"
      ><p>{{ emptyDescription }}</p>
      <ElButton v-if="hasActiveFilters" @click="resetFilters">清除所有条件</ElButton></ElEmpty
    >
    <div v-if="!errorMessage && items.length" ref="loadMoreSentinel" class="catalog-load-more">
      <template v-if="loadMoreError">
        <p role="alert">{{ loadMoreError }}</p>
        <ElButton class="catalog-load-button" @click="loadMore">重新加载</ElButton>
      </template>
      <template v-else>
        <p role="status">{{ loadingMore ? '正在加载更多卡带…' : hasMore ? `已显示 ${items.length} 款` : `已显示全部 ${items.length} 款卡带` }}</p>
        <ElButton v-if="hasMore" class="catalog-load-button" :disabled="loading || loadingMore" :loading="loadingMore" @click="loadMore">
          加载更多
          <svg v-if="!loadingMore" aria-hidden="true" viewBox="0 0 24 24"><path d="m6 9 6 6 6-6" /></svg>
        </ElButton>
      </template>
    </div>
  </section>
  <button v-if="active && showBackTop" type="button" class="catalog-back-top" aria-label="回到顶部" title="回到顶部" @click="backToTop">
    <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M5 5h14M6 14l6-6 6 6M12 8v12" /></svg>
  </button>
  <ElDialog
    v-model="detailOpen"
    title="卡带详情"
    class="game-detail-dialog"
    width="900px"
    align-center
    append-to-body
    destroy-on-close
    @close="closeLinkedDetail"
  >
    <ElSkeleton v-if="!selectedGame && detailLoading" :rows="4" animated aria-label="正在读取卡带详情" />
    <ElAlert v-if="!selectedGame && detailError" :title="detailError" type="error" :closable="false" show-icon />
    <div v-if="selectedGame" class="detail-body">
      <GameCover class="detail-cover" :src="selectedGame.coverUrl" :name="selectedGame.name" />
      <div>
        <p class="category-label">
          {{ selectedGame.categoryName || '未分类' }}
        </p>
        <h2>{{ selectedGame.name }}</h2>
        <p class="detail-description">
          {{ selectedGame.description || '暂无简介' }}
        </p>
        <ElSkeleton v-if="detailLoading" :rows="2" animated aria-label="正在读取最新详情" />
        <ElAlert v-if="detailError" :title="detailError" type="error" :closable="false" show-icon />
        <dl class="detail-list">
          <div>
            <dt>支持人数</dt>
            <dd>{{ formatPlayers(selectedGame) }}</dd>
          </div>
          <div>
            <dt>可租库存</dt>
            <dd>{{ selectedGame.availableStock }}</dd>
          </div>
          <div class="detail-rent">
            <dt>日租金</dt>
            <dd>{{ formatMoney(selectedGame.dailyRent) }}</dd>
          </div>
          <div>
            <dt>押金</dt>
            <dd>{{ formatMoney(selectedGame.deposit) }}</dd>
          </div>
          <div class="detail-languages">
            <dt>语言</dt>
            <dd>{{ formatLanguages(selectedGame.languages) }}</dd>
          </div>
        </dl>
        <ElButton
          type="primary"
          class="detail-cart-button"
          :loading="cartAction === `add:${selectedGame.id}`"
          :disabled="
            isAdmin ||
            isInCart(selectedGame) ||
            Boolean(cartAction) ||
            selectedGame.availableStock <= 0
          "
          @click="addToCart(selectedGame)"
          >{{
            selectedGame.availableStock <= 0 ? '暂无库存' : cartButtonLabel(selectedGame)
          }}</ElButton
        >
        <ElAlert
          v-if="cartError || cartNotice"
          :title="cartError || cartNotice"
          :type="cartError ? 'error' : 'success'"
          :closable="false"
          show-icon
        />
        <a v-if="isInCart(selectedGame)" class="inline-link" href="#/cart">前往租赁车 →</a>
      </div>
    </div>
  </ElDialog>
</template>
