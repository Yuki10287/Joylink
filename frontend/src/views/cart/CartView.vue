<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../../stores/session'
import { useCartStore } from '../../stores/cart'
import { UserRole } from '../../domain/enums'
import { formatMoney } from '../../shared/format'
import CheckoutPanel from './CheckoutPanel.vue'
const { currentUser } = storeToRefs(useSessionStore())
const cartStore = useCartStore()
const { cart, cartItemCount, cartItems, cartAction, cartError, cartNotice, cartLoading } = storeToRefs(cartStore)
const { loadCart, setRentalDays, removeFromCart } = cartStore
</script>
<template>
    <section class="cart-panel" aria-labelledby="cart-title">
      <div class="section-heading cart-heading">
        <div>
          <p class="eyebrow">RENTAL CART</p>
          <h2 id="cart-title">我的租赁车</h2>
        </div>
        <p class="section-hint">
          {{ currentUser ? `${cartItemCount} 款卡带` : '登录后管理待租卡带' }}
        </p>
      </div>

      <div v-if="currentUser?.role !== UserRole.CUSTOMER" class="cart-guest">
        <p class="state-title">登录后加入租赁车</p>
        <p>先浏览目录，登录后即可保存卡带和租期。</p>
      </div>

      <div v-else-if="cartLoading" class="cart-state" role="status">正在读取租赁车…</div>

      <div v-else-if="cartError && !cart" class="cart-state cart-error" role="alert">
        <p>{{ cartError }}</p>
        <button class="secondary-button" type="button" @click="loadCart()">再试一次</button>
      </div>

      <template v-else-if="cart">
        <div class="cart-toolbar">
          <span class="cart-label">统一租期</span>
          <div class="rental-days" role="group" aria-label="选择租期">
            <button
              v-for="days in [3, 7, 14]"
              :key="days"
              type="button"
              :class="['rental-day', { active: cart.rentalDays === days }]"
              :disabled="Boolean(cartAction)"
              @click="setRentalDays(days)"
            >
              {{ days }} 天
            </button>
            <input class="rental-day" type="number" min="3" max="30" step="1" aria-label="自选租期（3～30 天）" :value="cart.rentalDays" :disabled="Boolean(cartAction)" placeholder="自选天数" @change="setRentalDays(Number(($event.target as HTMLInputElement).value))" />
          </div>
        </div>

        <div v-if="cartItems.length" class="cart-layout">
          <ul class="cart-items">
            <li v-for="item in cartItems" :key="item.id" class="cart-item">
              <div class="cart-item-cover cover-frame">
                <span class="cover-placeholder">无封面</span>
              </div>
              <div class="cart-item-info">
                <h3>{{ item.name }}</h3>
                <p>{{ formatMoney(item.dailyRent) }} / 天 · 押金 {{ formatMoney(item.deposit) }}</p>
                <p class="cart-stock">{{ item.rentable ? `可租库存 ${item.availableStock}` : '当前不可租' }}</p>
              </div>
              <button
                class="cart-remove"
                type="button"
                :disabled="Boolean(cartAction)"
                @click="removeFromCart(item)"
              >
                {{ cartAction === `remove:${item.id}` ? '移除中…' : '移除' }}
              </button>
            </li>
          </ul>

          <aside class="cart-summary" aria-label="租赁车金额汇总">
            <div><span>租金</span><strong>{{ formatMoney(cart.rentAmount) }}</strong></div>
            <div><span>押金</span><strong>{{ formatMoney(cart.depositAmount) }}</strong></div>
            <div class="cart-total"><span>应付总额</span><strong>{{ formatMoney(cart.totalAmount) }}</strong></div>
          </aside>
        </div>

        <div v-else class="cart-empty">
          <p class="state-title">租赁车还是空的</p>
          <p>从目录中选择想玩的卡带，加入后会在这里统一计算。</p>
        </div>
      </template>

      <p v-if="cartError && cart" class="cart-message cart-error" role="alert">{{ cartError }}</p>
      <p v-if="cartNotice" class="cart-message cart-success" role="status">{{ cartNotice }}</p>
    </section>


<CheckoutPanel v-if="currentUser?.role === UserRole.CUSTOMER" :key="currentUser.id" />
</template>
