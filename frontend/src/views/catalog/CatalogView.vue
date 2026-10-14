<script setup lang="ts">
import { ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { useCatalog } from './useCatalog'
import { useCartStore } from '../../stores/cart'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages } from '../../shared/format'
const catalogBrowse = ref<HTMLElement | null>(null)
const { filters, items, total, page, loading, errorMessage, detailOpen, detailLoading, detailError, selectedGame, totalPages, hasActiveFilters, emptyTitle, emptyDescription, applyFilters, resetFilters, changePage, loadGames, openDetail, closeDetail } = useCatalog()
const cartStore = useCartStore()
const { cartNotice, cartError, cartAction } = storeToRefs(cartStore)
const { isInCart, cartButtonLabel } = cartStore
const router = useRouter()
async function addToCart(game: Game) {
 if (!await cartStore.addToCart(game)) { closeDetail(); await router.push({ name: SiteView.ACCOUNT }) }
}
</script>
<template>
    <section class="catalog-hero" aria-labelledby="page-title">
      <div class="hero-copy">
        <p class="eyebrow">LESS TO BUY. MORE TO PLAY.</p>
        <h1 id="page-title">下一段冒险，<br>不必买下。</h1>
        <p class="hero-description">想玩的卡带，租来试试。<br>在 JoyLink，让每一次好奇都有新的开始。</p>
        <a class="hero-cta" href="#catalog-browse" @click.prevent="catalogBrowse?.scrollIntoView({ behavior: 'smooth' })">发现想玩的游戏 <span aria-hidden="true">↗</span></a>
        <p class="hero-note">Switch 实体卡带 · 3 / 7 / 14 天灵活租期</p>
      </div>
      <div class="hero-art" aria-hidden="true">
        <span class="art-orbit"></span><span class="art-spark">✳</span>
        <div class="art-ticket"><span>NEW ADVENTURE</span><strong>随时，开玩。</strong><span>YOUR NEXT PLAY / JOYLINK</span></div>
        <svg class="console-art" viewBox="0 0 480 290" fill="none">
          <rect x="24" y="66" width="432" height="186" rx="45" fill="#242b30"/>
          <path d="M69 66H92V252H69C44 252 24 232 24 207V111C24 86 44 66 69 66Z" fill="#ef725d"/>
          <path d="M388 66H411C436 66 456 86 456 111V207C456 232 436 252 411 252H388V66Z" fill="#c3d3bb"/>
          <rect x="104" y="80" width="272" height="158" rx="9" fill="#ece9d9"/>
          <circle cx="282" cy="117" r="23" fill="#efba66"/>
          <path d="M104 211L171 128L258 226L322 164L376 221V238H104Z" fill="#8b9d86"/>
          <path d="M104 227L218 175L296 238H104Z" fill="#485f52"/>
          <circle cx="58" cy="117" r="16" fill="#343a3c"/><path d="M48 180H68M58 170V190" stroke="#343a3c" stroke-width="8" stroke-linecap="round"/>
          <circle cx="422" cy="197" r="16" fill="#343a3c"/><g fill="#343a3c"><circle cx="422" cy="110" r="6"/><circle cx="422" cy="140" r="6"/><circle cx="407" cy="125" r="6"/><circle cx="437" cy="125" r="6"/></g>
        </svg>
        <span class="art-caption">借一份快乐，开启新世界。</span>
      </div>
    </section>
    <div class="rental-steps" aria-label="租赁流程"><span><b>01</b> 挑选喜欢的卡带</span><span><b>02</b> 选择租期并下单</span><span><b>03</b> 确认收货，开始畅玩</span></div>

<div v-if="cartNotice || cartError" class="site-notice" role="status"><span>{{ cartError || cartNotice }}</span><a href="#/cart">查看租赁车 →</a></div>
    <section id="catalog-browse" ref="catalogBrowse" class="filter-panel" aria-labelledby="filter-title">
      <div class="section-heading">
        <div>
          <p class="eyebrow">CATALOG</p>
          <h2 id="filter-title">找到你的下一款游戏</h2>
        </div>
        <p class="section-hint">按喜好挑选，按自己的节奏玩。</p>
      </div>

      <form class="filter-form" @submit.prevent="applyFilters">
        <label class="search-field">
          <span>关键词</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="按游戏名称搜索"
            autocomplete="off"
          />
        </label>

        <details class="advanced-filters"><summary>更多筛选</summary><div class="advanced-fields"><label>
          <span>分类 ID</span>
          <input v-model="filters.categoryId" type="number" min="1" inputmode="numeric" placeholder="可选" />
        </label>

        <label>
          <span>语言代码</span>
          <input v-model="filters.languageCode" type="text" placeholder="如 zh-CN" />
        </label>

        <label>
          <span>支持人数</span>
          <input v-model="filters.players" type="number" min="1" inputmode="numeric" placeholder="可选" />
        </label>
        </div></details>

        <label class="checkbox-field">
          <input v-model="filters.availableOnly" type="checkbox" />
          <span>只看有库存</span>
        </label>

        <div class="form-actions">
          <button class="primary-button" type="submit" :disabled="loading">
            {{ loading ? '查询中…' : '查询目录' }}
          </button>
          <button class="text-button" type="button" :disabled="loading" @click="resetFilters">
            重置
          </button>
        </div>
      </form>
    </section>

    <section class="results-section" aria-live="polite" aria-labelledby="results-title">
      <div class="results-heading">
        <div>
          <h2 id="results-title">{{ hasActiveFilters ? '筛选结果' : '在架卡带' }}</h2>
        </div>
        <p v-if="!loading && !errorMessage" class="result-count">共 {{ total }} 条</p>
      </div>

      <div v-if="loading" class="state-card" role="status">
        <span class="loading-dot" aria-hidden="true"></span>
        <p>正在读取目录…</p>
      </div>

      <div v-else-if="errorMessage" class="state-card error-state" role="alert">
        <p class="state-title">目录暂时不可用</p>
        <p>{{ errorMessage }}</p>
        <button class="secondary-button" type="button" @click="loadGames()">再试一次</button>
      </div>

      <div v-else-if="items.length" class="game-grid">
        <article v-for="game in items" :key="game.id" class="game-card">
          <div class="cover-frame">
            <img v-if="game.coverUrl" :src="game.coverUrl" :alt="`${game.name} 封面`" />
            <span v-else class="cover-placeholder">暂未上传封面</span>
          </div>
          <div class="game-content">
            <div class="game-title-row">
              <div>
                <p class="category-label">{{ game.categoryName || '未分类' }}</p>
                <h3>{{ game.name }}</h3>
              </div>
              <span :class="['stock-badge', { available: game.availableQuantity > 0 }]">
                {{ game.availableQuantity > 0 ? '可租' : '无库存' }}
              </span>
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
                <dd>{{ game.availableQuantity ?? 0 }} / {{ game.totalQuantity ?? 0 }}</dd>
              </div>
            </dl>
            <p class="language-line">语言：{{ formatLanguages(game.languages) }}</p>
            <div class="card-actions">
              <button class="detail-button" type="button" @click="openDetail(game)">查看详情</button>
              <button
                class="cart-add-button"
                type="button"
                :disabled="isInCart(game) || Boolean(cartAction)"
                @click="addToCart(game)"
              >
                {{ cartButtonLabel(game) }}
              </button>
            </div>
          </div>
        </article>
      </div>

      <div v-else class="state-card empty-state">
        <div class="empty-mark" aria-hidden="true">◌</div>
        <p class="state-title">{{ emptyTitle }}</p>
        <p>{{ emptyDescription }}</p>
      </div>

      <nav v-if="!loading && !errorMessage && total > 0" class="pagination" aria-label="目录分页">
        <button type="button" :disabled="page <= 1" @click="changePage(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button type="button" :disabled="page >= totalPages" @click="changePage(page + 1)">下一页</button>
      </nav>
    </section>

    <div v-if="detailOpen" class="dialog-backdrop" @click.self="closeDetail">
      <section class="detail-dialog" role="dialog" aria-modal="true" aria-labelledby="detail-title">
        <button class="dialog-close" type="button" aria-label="关闭详情" @click="closeDetail">×</button>
        <div v-if="selectedGame" class="detail-body">
          <div class="detail-cover cover-frame">
            <img v-if="selectedGame.coverUrl" :src="selectedGame.coverUrl" :alt="`${selectedGame.name} 封面`" />
            <span v-else class="cover-placeholder">暂未上传封面</span>
          </div>
          <div>
            <p class="category-label">{{ selectedGame.categoryName || '未分类' }}</p>
            <h2 id="detail-title">{{ selectedGame.name }}</h2>
            <p class="detail-description">{{ selectedGame.description || '暂无简介' }}</p>
            <p v-if="detailLoading" class="detail-status">正在读取最新详情…</p>
            <p v-if="detailError" class="detail-status detail-error">{{ detailError }}</p>
            <dl class="detail-list">
              <div><dt>支持人数</dt><dd>{{ formatPlayers(selectedGame) }}</dd></div>
              <div><dt>语言</dt><dd>{{ formatLanguages(selectedGame.languages) }}</dd></div>
              <div><dt>日租金</dt><dd>{{ formatMoney(selectedGame.dailyRent) }}</dd></div>
              <div><dt>押金</dt><dd>{{ formatMoney(selectedGame.deposit) }}</dd></div>
              <div><dt>可租库存</dt><dd>{{ selectedGame.availableQuantity ?? 0 }}</dd></div>
            </dl>
            <button
              class="detail-cart-button"
              type="button"
              :disabled="isInCart(selectedGame) || Boolean(cartAction)"
              @click="addToCart(selectedGame)"
            >
              {{ cartButtonLabel(selectedGame) }}
            </button>
            <p v-if="cartError || cartNotice" class="auth-message" role="status">{{ cartError || cartNotice }}</p>
            <a v-if="isInCart(selectedGame)" class="inline-link" href="#/cart">前往租赁车 →</a>
          </div>
        </div>
      </section>
    </div>

</template>
