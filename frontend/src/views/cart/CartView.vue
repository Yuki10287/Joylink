<script setup lang="ts">
import GameCover from '../../components/GameCover.vue'
import { useRouter } from 'vue-router'
import {
  ElAlert,
  ElButton,
  ElEmpty,
  ElInputNumber,
  ElRadioButton,
  ElRadioGroup,
  ElSkeleton,
} from 'element-plus'
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../../stores/session'
import { useCartStore } from '../../stores/cart'
import { SiteView, UserRole } from '../../domain/enums'
import { formatMoney } from '../../shared/format'
import CheckoutPanel from './CheckoutPanel.vue'
defineProps<{ drawer?: boolean }>()
const router = useRouter()
const { currentUser } = storeToRefs(useSessionStore())
const cartStore = useCartStore()
const { cart, cartItemCount, cartItems, cartAction, cartError, cartLoading } =
  storeToRefs(cartStore)
const { loadCart, setRentalDays, removeFromCart } = cartStore
function checkout() {
  cartStore.drawerOpen = false
  void router.push({ name: SiteView.CART })
}
</script>
<template>
  <header v-if="!drawer" class="checkout-heading"><h1>确认订单</h1><RouterLink :to="{ name: SiteView.CATALOG }">继续挑选卡带</RouterLink></header>
  <div class="cart-workspace" :class="{ 'cart-workspace-drawer': drawer }">
    <section v-if="currentUser?.role === UserRole.CUSTOMER" class="cart-panel" aria-label="待租卡带">
      <div v-if="!drawer" class="section-heading cart-heading">
        <div>
          <h2>待租卡带</h2>
        </div>
        <p class="section-hint">
          {{ cartItemCount }} 款卡带
        </p>
      </div>

      <ElSkeleton v-if="cartLoading" :rows="3" animated aria-label="正在读取租赁车" />

      <ElAlert v-else-if="cartError && !cart" :title="cartError" type="error" :closable="false" show-icon
        ><ElButton text @click="loadCart()">再试一次</ElButton></ElAlert
      >

      <template v-else-if="cart">
        <div v-if="cartItems.length" class="cart-toolbar">
          <div class="cart-rental-heading"><span class="cart-label">统一租期</span><span>收货后起租 · 3～30 天</span></div>
          <div class="rental-days">
            <ElRadioGroup
              :model-value="cart.rentalDays ?? undefined"
              :disabled="Boolean(cartAction)"
              aria-label="选择租期"
              @change="setRentalDays(Number($event))"
            >
              <ElRadioButton v-for="days in [3, 7, 14]" :key="days" :value="days">{{ days }} 天</ElRadioButton>
            </ElRadioGroup>
            <div class="cart-custom-days"><span>自选</span><ElInputNumber
              :model-value="cart.rentalDays ?? undefined"
              :min="3"
              :max="30"
              :step="1"
              step-strictly
              controls-position="right"
              :disabled="Boolean(cartAction)"
              aria-label="自选租期（3～30 天）"
              placeholder="天数"
              @change="(days) => days !== undefined && setRentalDays(days)"
            /><span>天</span></div>
          </div>
        </div>

        <div v-if="cartItems.length" class="cart-layout">
          <ul class="cart-items">
            <li v-for="item in cartItems" :key="item.id" class="cart-item">
              <GameCover class="cart-item-cover" :src="item.coverUrl" :name="item.name" />
              <div class="cart-item-info">
                <h3>{{ item.name }}</h3>
                <p class="cart-item-price"><strong>{{ formatMoney(item.dailyRent) }}</strong><span>/ 天</span><span class="cart-item-deposit">押金 {{ formatMoney(item.deposit) }}</span></p>
                <p v-if="!item.rentable || item.availableStock <= 0" class="cart-item-unavailable">暂不可租，请移除后结算</p>
              </div>
              <ElButton
                class="cart-remove"
                text
                native-type="button"
                :aria-label="`移除${item.name}`"
                :disabled="Boolean(cartAction)"
                @click="removeFromCart(item)"
              >
                {{ cartAction === `remove:${item.id}` ? '移除中…' : '移除' }}
              </ElButton>
            </li>
          </ul>

        </div>

        <ElEmpty v-else description="租赁车还是空的，从目录中选择想玩的卡带吧。" :image-size="80">
          <a class="hero-cta" href="#/catalog">去挑选卡带</a>
        </ElEmpty>
      </template>

    </section>

    <section v-if="drawer && cartItems.length" class="drawer-summary" aria-label="租赁车金额">
      <div class="drawer-breakdown"><span>租金{{ cart?.rentalDays ? `（${cart.rentalDays} 天）` : '（未选租期）' }} <strong>{{ formatMoney(cart?.rentAmount) }}</strong></span><span>押金 <strong>{{ formatMoney(cart?.depositAmount) }}</strong></span></div>
      <div class="drawer-checkout-row">
        <div class="drawer-total"><span>合计</span><strong>{{ formatMoney(cart?.totalAmount) }}</strong></div>
        <ElButton class="cart-checkout-button" type="primary" :disabled="cartLoading || Boolean(cartAction) || !cart?.rentalDays || cartItems.some(item => !item.rentable || item.availableStock <= 0)" @click="checkout">去结算</ElButton>
      </div>
      <div class="drawer-footer-note"><p>整单归还收齐后退还押金</p><ElButton text @click="cartStore.drawerOpen = false">继续逛逛</ElButton></div>
    </section>
    <CheckoutPanel v-if="!drawer && currentUser?.role === UserRole.CUSTOMER && (cartItems.length || $route.query.confirmation)" :key="currentUser.id" />
  </div>
</template>
<style scoped>
.cart-workspace .cart-rental-heading { display: flex; align-items: baseline; justify-content: space-between; flex-wrap: wrap; gap: 6px 14px; width: 100%; }
.cart-rental-heading > span:last-child { color: var(--jl-muted); font-size: 12px; }
.cart-custom-days { display: inline-flex; align-items: center; gap: 8px; color: var(--jl-muted); font-size: 13px; }
.cart-custom-days :deep(.el-input-number) { width: 104px; }
.cart-workspace .cart-item { position: relative; grid-template-columns: 132px minmax(0, 1fr); gap: 22px; padding: 24px 0; }
.cart-workspace .cart-item-cover { width: 132px; height: 83px; aspect-ratio: auto; min-height: 0; border-radius: 8px; }
.cart-workspace .cart-item-info h3 { margin: 0 50px 12px 0; font-size: 17px; line-height: 1.5; overflow-wrap: anywhere; }
.cart-workspace .cart-item-price { display: flex; align-items: baseline; flex-wrap: wrap; gap: 7px; margin: 0; color: var(--jl-muted); }
.cart-item-price strong { color: var(--jl-primary-strong); font-size: 28px; font-weight: 700; line-height: 1.2; font-variant-numeric: tabular-nums; }
.cart-item-price > span { font-size: 12px; }
.cart-item-deposit { margin-left: auto; font-size: 12px; white-space: nowrap; }
.cart-workspace .cart-item-unavailable { margin-top: 8px; font-size: 12px; color: var(--el-color-danger); }
.cart-workspace .cart-remove { position: absolute; top: 13px; right: -8px; padding: 8px; min-width: 44px; min-height: 44px; font-size: 12px; color: var(--jl-muted); }
@media (max-width: 560px) {
  .cart-workspace .cart-item { grid-template-columns: 88px minmax(0, 1fr); gap: 16px; padding: 22px 0; }
  .cart-workspace .cart-item-cover { width: 88px; height: 55px; }
  .cart-workspace .cart-item-info h3 { margin-right: 42px; font-size: 15px; }
  .cart-item-price strong { font-size: 25px; }
}
</style>
