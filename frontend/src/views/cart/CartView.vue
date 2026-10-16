<script setup lang="ts">
import GameCover from '../../components/GameCover.vue'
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
import { UserRole } from '../../domain/enums'
import { formatMoney } from '../../shared/format'
import CheckoutPanel from './CheckoutPanel.vue'
const { currentUser } = storeToRefs(useSessionStore())
const cartStore = useCartStore()
const { cart, cartItemCount, cartItems, cartAction, cartError, cartNotice, cartLoading } =
  storeToRefs(cartStore)
const { loadCart, setRentalDays, removeFromCart } = cartStore
</script>
<template>
  <section class="cart-panel" aria-labelledby="cart-title">
    <div class="section-heading cart-heading">
      <div>
        <h2 id="cart-title">待租卡带</h2>
      </div>
      <p class="section-hint">
        {{ currentUser ? `${cartItemCount} 款卡带` : '登录后管理待租卡带' }}
      </p>
    </div>

    <ElEmpty
      v-if="currentUser?.role !== UserRole.CUSTOMER"
      description="登录顾客账户后管理租赁车"
      :image-size="80"
    />

    <ElSkeleton v-else-if="cartLoading" :rows="3" animated aria-label="正在读取租赁车" />

    <ElAlert v-else-if="cartError && !cart" :title="cartError" type="error" :closable="false" show-icon
      ><ElButton text @click="loadCart()">再试一次</ElButton></ElAlert
    >

    <template v-else-if="cart">
      <div class="cart-toolbar">
        <span class="cart-label">统一租期</span>
        <div class="rental-days">
          <ElRadioGroup
            :model-value="cart.rentalDays ?? undefined"
            :disabled="Boolean(cartAction)"
            aria-label="选择租期"
            @change="setRentalDays(Number($event))"
          >
            <ElRadioButton v-for="days in [3, 7, 14]" :key="days" :value="days">{{ days }} 天</ElRadioButton>
          </ElRadioGroup>
          <ElInputNumber
            :model-value="cart.rentalDays ?? undefined"
            :min="3"
            :max="30"
            :step="1"
            step-strictly
            controls-position="right"
            :disabled="Boolean(cartAction)"
            aria-label="自选租期（3～30 天）"
            placeholder="自选天数"
            @change="(days) => days !== undefined && setRentalDays(days)"
          />
        </div>
      </div>

      <div v-if="cartItems.length" class="cart-layout">
        <ul class="cart-items">
          <li v-for="item in cartItems" :key="item.id" class="cart-item">
            <GameCover class="cart-item-cover" :src="item.coverUrl" :name="item.name" />
            <div class="cart-item-info">
              <h3>{{ item.name }}</h3>
              <p>{{ formatMoney(item.dailyRent) }} / 天 · 押金 {{ formatMoney(item.deposit) }}</p>
              <p class="cart-stock">{{ item.rentable ? `可租库存 ${item.availableStock}` : '当前不可租' }}</p>
            </div>
            <ElButton
              class="cart-remove"
              native-type="button"
              :disabled="Boolean(cartAction)"
              @click="removeFromCart(item)"
            >
              {{ cartAction === `remove:${item.id}` ? '移除中…' : '移除' }}
            </ElButton>
          </li>
        </ul>

        <aside class="cart-summary" aria-label="租赁车金额汇总">
          <div>
            <span>租金</span><strong>{{ formatMoney(cart.rentAmount) }}</strong>
          </div>
          <div>
            <span>押金</span><strong>{{ formatMoney(cart.depositAmount) }}</strong>
          </div>
          <div class="cart-total">
            <span>应付总额</span><strong>{{ formatMoney(cart.totalAmount) }}</strong>
          </div>
        </aside>
      </div>

      <ElEmpty v-else description="租赁车还是空的，从目录中选择想玩的卡带吧。" :image-size="80">
        <a class="hero-cta" href="#/catalog">去挑选卡带</a>
      </ElEmpty>
    </template>

    <ElAlert v-if="cartError && cart" :title="cartError" type="error" :closable="false" show-icon />
    <ElAlert v-if="cartNotice" :title="cartNotice" type="success" :closable="false" show-icon />
  </section>

  <CheckoutPanel v-if="currentUser?.role === UserRole.CUSTOMER" :key="currentUser.id" />
</template>
