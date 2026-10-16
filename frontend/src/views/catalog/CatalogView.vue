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
  ElInputNumber,
  ElOption,
  ElPagination,
  ElSelect,
  ElSkeleton,
  ElTag,
} from 'element-plus'
import { computed, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { useCatalog } from './useCatalog'
import GameCover from '../../components/GameCover.vue'
import { useCartStore } from '../../stores/cart'
import { useSessionStore } from '../../stores/session'
import { SiteView, UserRole } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages } from '../../shared/format'
const catalogBrowse = ref<HTMLElement | null>(null)
const advancedFiltersOpen = ref(false)
function browseCatalog() {
  catalogBrowse.value?.focus({ preventScroll: true })
  catalogBrowse.value?.scrollIntoView({
    behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth',
  })
}
const {
  categories,
  categoriesLoading,
  categoriesError,
  loadCategories,
  filters,
  items,
  total,
  page,
  loading,
  errorMessage,
  detailOpen,
  detailLoading,
  detailError,
  selectedGame,
  hasActiveFilters,
  emptyTitle,
  emptyDescription,
  applyFilters,
  resetFilters,
  changePage,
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
async function addToCart(game: Game) {
  if (!(await cartStore.addToCart(game))) {
    closeDetail()
    await router.push({ name: SiteView.ACCOUNT })
  }
}
</script>
<template>
  <section class="catalog-hero" aria-labelledby="page-title">
    <div class="hero-copy">
      <h1 id="page-title">下一段冒险，<br />不必买下。</h1>
      <p class="hero-description">
        想玩的卡带，租来试试。<br />在 JoyLink，让每一次好奇都有新的开始。
      </p>
      <a class="hero-cta" href="#catalog-browse" @click.prevent="browseCatalog"
        >发现想玩的游戏
        <svg aria-hidden="true" viewBox="0 0 24 24">
          <path d="M5 12h14m-6-6 6 6-6 6" /></svg
      ></a>
      <p class="hero-note">Switch 实体卡带 · 3～30 天灵活租期</p>
    </div>
    <div class="hero-art" aria-hidden="true">
      <span class="art-caption">随时，开玩。</span>
      <svg class="console-art" viewBox="0 0 480 290" fill="none">
        <rect x="24" y="66" width="432" height="186" rx="45" fill="#242b30" />
        <path
          class="joycon-blue"
          d="M69 66H92V252H69C44 252 24 232 24 207V111C24 86 44 66 69 66Z"
        />
        <path
          class="joycon-red"
          d="M388 66H411C436 66 456 86 456 111V207C456 232 436 252 411 252H388V66Z"
        />
        <rect x="104" y="80" width="272" height="158" rx="9" fill="#e6f2f2" />
        <circle cx="282" cy="117" r="23" fill="#efba66" />
        <path d="M104 211L171 128L258 226L322 164L376 221V238H104Z" fill="#8b9d86" />
        <path d="M104 227L218 175L296 238H104Z" fill="#485f52" />
        <circle cx="58" cy="117" r="16" fill="#343a3c" />
        <path d="M48 180H68M58 170V190" stroke="#343a3c" stroke-width="8" stroke-linecap="round" />
        <circle cx="422" cy="197" r="16" fill="#343a3c" />
        <g fill="#343a3c">
          <circle cx="422" cy="110" r="6" />
          <circle cx="422" cy="140" r="6" />
          <circle cx="407" cy="125" r="6" />
          <circle cx="437" cy="125" r="6" />
        </g>
      </svg>
      <span class="art-note">借一份快乐，开启新世界。</span>
    </div>
  </section>
  <div class="rental-steps" aria-label="租赁流程">
    <span><b>01</b> 挑选喜欢的卡带</span><span><b>02</b> 选择租期并下单</span
    ><span><b>03</b> 确认收货，开始畅玩</span>
  </div>

  <ElAlert
    v-if="cartNotice || cartError"
    :title="cartError || cartNotice"
    :type="cartError ? 'error' : 'success'"
    :closable="false"
    show-icon
    ><a class="inline-link" href="#/cart">查看租赁车 →</a></ElAlert
  >
  <section
    id="catalog-browse"
    ref="catalogBrowse"
    tabindex="-1"
    class="filter-panel"
    aria-labelledby="filter-title"
  >
    <div class="section-heading">
      <div>
        <h2 id="filter-title">找到你的下一款游戏</h2>
      </div>
      <p class="section-hint">按喜好挑选，按自己的节奏玩。</p>
    </div>
    <ElForm class="filter-form" label-position="top" @submit.prevent="applyFilters">
      <ElFormItem class="search-field"
        ><ElInput
          v-model="filters.keyword"
          type="search"
          aria-label="关键词"
          placeholder="按游戏名称搜索"
          autocomplete="off"
          clearable
      /></ElFormItem>
      <ElFormItem class="category-field">
        <ElSelect
          v-model="filters.categoryId"
          aria-label="游戏分类"
          placeholder="全部分类"
          clearable
          filterable
          :loading="categoriesLoading"
        >
          <ElOption
            v-for="category in categories"
            :key="category.id"
            :label="category.name"
            :value="category.id"
          />
        </ElSelect>
      </ElFormItem>
      <ElButton
        class="filter-toggle"
        :aria-expanded="advancedFiltersOpen"
        aria-controls="catalog-advanced-filters"
        @click="advancedFiltersOpen = !advancedFiltersOpen"
      >
        <svg aria-hidden="true" viewBox="0 0 24 24">
          <path d="M4 7h9m4 0h3M4 17h3m4 0h9" />
          <circle cx="15" cy="7" r="2" />
          <circle cx="9" cy="17" r="2" />
        </svg>
        {{ advancedFiltersOpen ? '收起筛选' : '更多筛选' }}
      </ElButton>
      <div class="form-actions">
        <ElCheckbox v-model="filters.availableOnly">只看有库存</ElCheckbox>
        <ElButton type="primary" native-type="submit" :loading="loading">查询目录</ElButton
        ><ElButton text :disabled="loading" @click="resetFilters">重置</ElButton>
      </div>
      <div v-show="advancedFiltersOpen" id="catalog-advanced-filters" class="advanced-filters">
        <ElFormItem label="语言代码"
          ><ElInput v-model="filters.languageCode" placeholder="如 zh-CN" clearable
        /></ElFormItem>
        <ElFormItem label="支持人数"
          ><ElInputNumber
            :model-value="filters.players === '' ? undefined : filters.players"
            :min="1"
            :step="1"
            step-strictly
            placeholder="可选"
            @update:model-value="filters.players = $event ?? ''"
        /></ElFormItem>
      </div>
      <ElAlert v-if="categoriesError" :title="categoriesError" type="error" :closable="false">
        <ElButton text @click="loadCategories">重新读取分类</ElButton>
      </ElAlert>
    </ElForm>
  </section>
  <section class="results-section" aria-live="polite" aria-labelledby="results-title">
    <div class="results-heading">
      <h2 id="results-title">
        {{ hasActiveFilters ? '筛选结果' : '在架卡带' }}
      </h2>
      <p v-if="!loading && !errorMessage" class="result-count">共 {{ total }} 条</p>
    </div>
    <div
      v-if="loading"
      class="game-grid catalog-loading"
      aria-label="正在读取目录"
      aria-busy="true"
    >
      <div v-for="placeholder in 3" :key="placeholder" class="game-loading-card">
        <div class="cover-loading"></div>
        <ElSkeleton :rows="3" animated />
      </div>
    </div>
    <ElAlert v-else-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon
      ><ElButton text @click="loadGames()">再试一次</ElButton></ElAlert
    >
    <div v-else-if="items.length" class="game-grid">
      <article v-for="game in items" :key="game.id" class="game-card">
        <GameCover :src="game.coverUrl" :name="game.name" />
        <div class="game-content">
          <div class="game-title-row">
            <div>
              <p class="category-label">{{ game.categoryName || '未分类' }}</p>
              <h3>{{ game.name }}</h3>
            </div>
            <ElTag :type="game.availableStock > 0 ? 'success' : 'info'" effect="light">{{
              game.availableStock > 0 ? '可租' : '无库存'
            }}</ElTag>
          </div>
          <p class="game-description">{{ game.description || '暂无简介' }}</p>
          <dl class="game-meta">
            <div>
              <dt>人数</dt>
              <dd>{{ formatPlayers(game) }}</dd>
            </div>
            <div>
              <dt>日租</dt>
              <dd>{{ formatMoney(game.dailyRent) }}</dd>
            </div>
            <div>
              <dt>库存</dt>
              <dd>{{ game.availableStock }}</dd>
            </div>
          </dl>
          <p class="language-line">语言：{{ formatLanguages(game.languages, 3) }}</p>
          <p class="deposit-line">押金 {{ formatMoney(game.deposit) }}</p>
          <div class="card-actions">
            <ElButton @click="openDetail(game)">查看详情</ElButton
            ><ElButton
              type="primary"
              :loading="cartAction === `add:${game.id}`"
              :disabled="
                isAdmin || isInCart(game) || Boolean(cartAction) || game.availableStock <= 0
              "
              @click="addToCart(game)"
              >{{ game.availableStock <= 0 ? '暂无库存' : cartButtonLabel(game) }}</ElButton
            >
          </div>
        </div>
      </article>
    </div>
    <ElEmpty v-else :description="emptyTitle" :image-size="90"
      ><p>{{ emptyDescription }}</p>
      <ElButton v-if="hasActiveFilters" @click="resetFilters">清除筛选</ElButton></ElEmpty
    >
    <ElPagination
      v-if="!loading && !errorMessage && total > 0"
      aria-label="目录分页"
      :current-page="page"
      :page-size="12"
      :total="total"
      :pager-count="5"
      layout="total, prev, pager, next"
      @current-change="changePage"
    />
  </section>
  <ElDialog
    v-model="detailOpen"
    title="卡带详情"
    width="900px"
    align-center
    append-to-body
    destroy-on-close
    @close="closeDetail"
  >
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
          <div>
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
