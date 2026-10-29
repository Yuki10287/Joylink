<script setup lang="ts">
import { computed } from 'vue'
import { ElButton } from 'element-plus'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import GameCover from './GameCover.vue'
import { useCartStore } from '../stores/cart'
import { useSessionStore } from '../stores/session'
import { SiteView, UserRole } from '../domain/enums'
import type { Game } from '../domain/types'
import { formatMoney, formatPlayers, formatLanguages } from '../shared/format'
defineProps<{ game: Game }>()
const cartStore = useCartStore(), session = useSessionStore()
const router = useRouter(), route = useRoute()
const { cartAction } = storeToRefs(cartStore)
const { isInCart, cartButtonLabel } = cartStore
const isAdmin = computed(() => session.currentUser?.role === UserRole.ADMIN)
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
      <article class="game-card">
        <RouterLink
          class="game-cover-button"
          :aria-label="`查看《${game.name}》详情`"
          :to="{ name: SiteView.GAME_DETAIL, params: { gameId: game.id } }"
        >
          <GameCover :src="game.coverUrl" :name="game.name" />
          <span class="stock-label" :class="{ 'stock-empty': game.availableStock <= 0 }">
            {{ game.availableStock > 0 ? `可租 ${game.availableStock} 张` : '暂无库存' }}
          </span>
        </RouterLink>
        <div class="game-content">
          <h3>
            <RouterLink class="game-title-button" :title="game.name" :to="{ name: SiteView.GAME_DETAIL, params: { gameId: game.id } }">{{ game.name }}</RouterLink>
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
</template>
