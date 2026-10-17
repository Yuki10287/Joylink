<script setup lang="ts">
import { computed, nextTick, onActivated, onDeactivated, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElSkeleton } from 'element-plus'
import GameCover from '../../components/GameCover.vue'
import { fetchGameById } from '../../api/catalog'
import { isCancelled } from '../../api/http'
import { SiteView, UserRole } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { errorMessage } from '../../shared/errors'
import { formatLanguages, formatMoney, formatPlayers } from '../../shared/format'
import { useCartStore } from '../../stores/cart'
import { useSessionStore } from '../../stores/session'
import './game-detail.css'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const cart = useCartStore()
const { cartAction, cartError, cartNotice } = storeToRefs(cart)
const game = ref<Game | null>(null)
const loading = ref(false)
const error = ref('')
const active = ref(false)
const reload = ref(0)
const heading = ref<HTMLElement>()
const isAdmin = computed(() => session.currentUser?.role === UserRole.ADMIN)
const primaryLanguages = computed(() => {
  const languages = game.value?.languages ?? []
  const chinese = languages.filter(language => language === 'zh-CN' || language === 'zh-TW')
  return chinese.length ? chinese : languages.slice(0, 2)
})
const languagesExpanded = ref(false)

watch([() => route.params.gameId, active, reload], async ([id, isActive], _, onCleanup) => {
  if (!isActive || typeof id !== 'string') return
  const request = new AbortController()
  onCleanup(() => request.abort())
  game.value = null
  languagesExpanded.value = false
  error.value = ''
  loading.value = true
  cart.clearCartMessages()
  try {
    const result = await fetchGameById(id, request.signal)
    if (!request.signal.aborted) game.value = result
  } catch (cause) {
    if (!request.signal.aborted && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    if (!request.signal.aborted) {
      loading.value = false
      await nextTick()
      heading.value?.focus({ preventScroll: true })
    }
  }
})
onActivated(() => { active.value = true })
onDeactivated(() => { active.value = false })

function goBack() {
  if (router.options.history.state.back) router.back()
  else void router.replace({ name: SiteView.CATALOG })
}

async function addToCart() {
  if (!game.value) return
  await session.ensureLoaded()
  if (!session.currentUser) {
    await router.push({ name: SiteView.LOGIN, query: { redirect: route.fullPath } })
    return
  }
  await cart.addToCart(game.value)
}
</script>

<template>
  <article class="game-detail-page" :aria-busy="loading">
    <nav class="game-detail-nav" aria-label="卡带详情导航">
      <button class="detail-back" type="button" @click="goBack">
        <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m14 6-6 6 6 6M8 12h12" /></svg>
        返回
      </button>
    </nav>
    <div v-if="loading" class="game-detail-loading" aria-label="正在读取卡带详情">
      <div class="detail-cover-placeholder"></div>
      <ElSkeleton :rows="7" animated />
    </div>
    <section v-else-if="error" class="game-detail-error">
      <h1 ref="heading" tabindex="-1">暂时无法查看这款卡带</h1>
      <ElAlert :title="error" type="error" :closable="false" show-icon />
      <ElButton @click="reload++">重新读取</ElButton>
    </section>
    <div v-else-if="game" class="game-detail-layout">
        <header class="game-detail-heading">
          <h1 ref="heading" tabindex="-1">{{ game.name }}</h1>
          <p class="game-detail-edition"><span>Switch 实体卡带</span><span v-if="game.categoryName">{{ game.categoryName }}</span></p>
        </header>
        <GameCover class="game-detail-cover" :src="game.coverUrl" :name="game.name" />
        <div class="game-detail-rental">
        <dl class="game-detail-specs">
          <div><dt>同机游玩</dt><dd>{{ formatPlayers(game) }}</dd></div>
          <div><dt>游戏语言</dt><dd>
            {{ formatLanguages(primaryLanguages) }}
            <details v-if="game.languages.length > primaryLanguages.length" class="detail-languages" :open="languagesExpanded" @toggle="languagesExpanded = ($event.target as HTMLDetailsElement).open">
              <summary>{{ languagesExpanded ? '收起语言' : `全部 ${game.languages.length} 种语言` }}<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 10 5 5 5-5" /></svg></summary>
              <p>{{ formatLanguages(game.languages) }}</p>
            </details>
          </dd></div>
        </dl>
        <div class="game-detail-purchase">
          <dl class="game-detail-pricing">
            <div><dt>日租金</dt><dd class="detail-rental-price"><strong>{{ formatMoney(game.dailyRent) }}</strong><span>/ 天</span></dd></div>
            <div><dt>押金</dt><dd class="detail-deposit">{{ formatMoney(game.deposit) }}</dd></div>
          </dl>
          <p class="detail-rental-length">可租 3～30 天<span>租期在租赁车中选择</span></p>
          <p class="detail-availability" :class="{ 'is-unavailable': game.availableStock <= 0 }">
            <span aria-hidden="true"></span>{{ game.availableStock > 0 ? `可租 ${game.availableStock} 张` : '暂无库存' }}
          </p>
          <div class="game-detail-actions">
            <ElButton type="primary" class="detail-cart-button"
              :loading="cartAction === `add:${game.id}`"
              :disabled="isAdmin || cart.isInCart(game) || Boolean(cartAction) || game.availableStock <= 0"
              @click="addToCart"
            >{{ game.availableStock <= 0 ? '暂无库存' : cart.cartButtonLabel(game) }}</ElButton>
            <RouterLink v-if="cart.isInCart(game)" class="inline-link" :to="{ name: SiteView.CART }">前往租赁车</RouterLink>
          </div>
          <ElAlert v-if="cartError || cartNotice" :title="cartError || cartNotice"
            :type="cartError ? 'error' : 'success'" :closable="false" show-icon />
        </div>
        <ul class="game-rental-terms">
          <li>
            <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M8 3v4m8-4v4M4 10h16M6 5h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z" /><path d="m9 15 2 2 4-4" /></svg>
            <div><strong>收货后起租</strong><p>确认收货后开始计算租期</p></div>
          </li>
          <li>
            <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M4 10a8 8 0 1 1 1 7M4 4v6h6m0 3h5m-3-4v8" /></svg>
            <div><strong>归还后退押金</strong><p>整单卡带寄回，店家确认收齐后退还</p></div>
          </li>
        </ul>
        </div>
        <section class="game-detail-description" aria-labelledby="game-description-title">
          <h2 id="game-description-title">游戏简介</h2>
          <p>{{ game.description || '暂无简介' }}</p>
        </section>
    </div>
  </article>
</template>
