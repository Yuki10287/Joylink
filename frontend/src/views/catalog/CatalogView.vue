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
} from 'element-plus'
import { computed } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { useCatalog } from './useCatalog'
import GameCover from '../../components/GameCover.vue'
import { useCartStore } from '../../stores/cart'
import { useSessionStore } from '../../stores/session'
import { SiteView, UserRole } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages, languageNames } from '../../shared/format'
import './catalog.css'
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
const route = useRoute()
function cardLanguage(languages: string[]) {
  const chinese = ['zh-CN', 'zh-TW'].find(code => languages.includes(code))
  return chinese ? formatLanguages([chinese]) : formatLanguages(languages, 1)
}
function cardPlayers(game: Game) {
  const counts = [...game.playerCounts].sort((a, b) => a - b)
  if (!counts.length) return '人数待补充'
  const consecutive = counts.length > 1 && counts.every(
    (count, index) => index === 0 || count === counts[index - 1]! + 1,
  )
  return `${consecutive ? `${counts[0]}–${counts.at(-1)}` : counts.join('、')} 人`
}
async function addToCart(game: Game) {
  await session.ensureLoaded()
  if (!session.currentUser) {
    closeDetail()
    await router.push({ name: SiteView.LOGIN, query: { redirect: route.fullPath } })
    return
  }
  await cartStore.addToCart(game)
}
</script>
<template>
  <section class="catalog-heading" aria-labelledby="page-title">
    <h1 id="page-title">卡带库</h1>
    <p>租期 3～30 天</p>
  </section>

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
    <ElForm class="filter-form" label-position="top" @submit.prevent="applyFilters">
      <ElFormItem class="search-field" label="搜索游戏"
        ><ElInput
          v-model="filters.keyword"
          type="search"
          aria-label="关键词"
          placeholder="按游戏名称搜索"
          autocomplete="off"
          clearable
        >
          <template #prefix>
            <svg class="search-icon" aria-hidden="true" viewBox="0 0 24 24">
              <circle cx="10.5" cy="10.5" r="6.5" />
              <path d="m16 16 4 4" />
            </svg>
          </template>
        </ElInput>
      </ElFormItem>
      <ElFormItem class="category-field" label="游戏分类">
        <ElSelect
          v-model="filters.categoryId"
          aria-label="游戏分类"
          placeholder="全部"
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
      <ElFormItem class="language-field" label="游戏语言">
        <ElSelect
          v-model="filters.languageCode"
          aria-label="游戏语言"
          placeholder="全部"
          filterable
          clearable
          allow-create
          default-first-option
        >
          <ElOption
            v-for="(name, code) in languageNames"
            :key="code"
            :label="name"
            :value="code"
          />
        </ElSelect>
      </ElFormItem>
      <ElFormItem class="players-field" label="支持人数"
        ><ElInputNumber
          :model-value="filters.players === '' ? undefined : filters.players"
          aria-label="支持人数"
          :min="1"
          :step="1"
          step-strictly
          :controls="false"
          placeholder="不限"
          @update:model-value="filters.players = $event ?? ''"
      /></ElFormItem>
      <div class="form-actions">
        <ElCheckbox v-model="filters.availableOnly">只看有库存</ElCheckbox>
        <ElButton type="primary" native-type="submit" :loading="loading">查询目录</ElButton
        ><ElButton text :disabled="loading" @click="resetFilters">重置</ElButton>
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
            <span :title="formatPlayers(game)">{{ cardPlayers(game) }}</span>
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
    class="game-detail-dialog"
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
