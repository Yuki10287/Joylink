<script setup lang="ts">
import { computed, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { useSessionStore } from '../../stores/session'
import { useCartStore } from '../../stores/cart'
import { useAddresses } from '../account/useAddresses'
import { createOrder } from '../../api/order'
import { isCancelled } from '../../api/http'
import { formatMoney } from '../../shared/format'
import { errorInfo, orderErrorMessage } from '../../shared/errors'
import { useSessionScope } from '../../shared/sessionScope'
import { ErrorCode, SiteView } from '../../domain/enums'
const session = useSessionStore()
const { currentUser } = storeToRefs(session)
const cartStore = useCartStore()
const { cart, cartItems, cartItemCount } = storeToRefs(cartStore)
const { addressList, selectedAddress, selectedAddressId, loadAddresses } = useAddresses()
const ordersError = ref(''), orderNotice = ref(''), orderAction = ref('')
const router = useRouter()
const scope = useSessionScope(() => { ordersError.value = ''; orderNotice.value = ''; orderAction.value = '' })
const canCreateOrder = computed(() => Boolean(currentUser.value && cartItemCount.value > 0 && selectedAddress.value && !orderAction.value))
async function createPendingOrder() {
 ordersError.value = ''; orderNotice.value = ''
 if (!currentUser.value) { orderNotice.value = '请先登录后创建订单。'; return }
 if (!cartItemCount.value) { ordersError.value = '租赁车为空，请先加入想租的卡带。'; return }
 if (!selectedAddress.value) { ordersError.value = '请选择一个收货地址。'; return }
 const request = scope.request(); orderAction.value = 'create'
 try {
  const result = await createOrder(Number(selectedAddressId.value), request.signal)
  if (!request.valid()) return
  await cartStore.loadCart({ silent: true })
  if (request.valid()) await router.push({ name: SiteView.ORDERS, query: { created: result.orderNo } })
 } catch (cause) {
  if (request.valid() && !isCancelled(cause)) {
   ordersError.value = orderErrorMessage(cause)
   const code = errorInfo(cause).code
   if (code === ErrorCode.ADDRESS_NOT_FOUND) await loadAddresses({ silent: true })
   if (code === ErrorCode.EMPTY_CART || code === ErrorCode.GAME_NOT_RENTABLE) await cartStore.loadCart({ silent: true })
  }
 } finally { request.done(); if (request.valid()) orderAction.value = '' }
}
</script>
<template>
    <section class="order-panel" aria-labelledby="order-create-title">
      <div class="section-heading order-heading">
        <div>
          <p class="eyebrow">CHECKOUT</p>
          <h2 id="order-create-title">确认下单</h2>
        </div>
        <p class="section-hint">只创建待支付订单，不处理支付</p>
      </div>

      <div v-if="!currentUser" class="order-guest">
        <p class="state-title">登录后确认订单</p>
        <p>登录后选择收货地址，并提交当前租赁车中的卡带。</p>
      </div>

      <template v-else>
        <div v-if="addressList.length" class="order-checkout-grid">
          <div class="order-checkout-main">
            <label class="order-address-select">
              <span>收货地址</span>
              <select v-model="selectedAddressId" :disabled="Boolean(orderAction)">
                <option value="" disabled>请选择收货地址</option>
                <option v-for="address in addressList" :key="address.id" :value="String(address.id)">
                  {{ address.receiverName }} · {{ address.phone }} · {{ address.detail }}
                  {{ address.isDefault ? '（默认）' : '' }}
                </option>
              </select>
              <a class="inline-link" href="#/account">管理收货地址 →</a>
            </label>

            <div class="order-cart-preview">
              <div class="order-preview-heading">
                <span>当前租赁车</span>
                <strong>{{ cartItemCount }} 款 · {{ cart?.rentalDays || '—' }} 天</strong>
              </div>
              <p v-if="cartItems.length" class="order-preview-items">
                {{ cartItems.map((item) => item.name).join('、') }}
              </p>
              <p v-else class="order-preview-empty">租赁车为空，请先从目录加入卡带。</p>
            </div>
          </div>

          <aside class="order-summary" aria-label="订单金额预览">
            <div><span>租金</span><strong>{{ formatMoney(cart?.rentAmount) }}</strong></div>
            <div><span>押金</span><strong>{{ formatMoney(cart?.depositAmount) }}</strong></div>
            <div class="order-total"><span>应付总额</span><strong>{{ formatMoney(cart?.payableAmount) }}</strong></div>
            <button
              class="primary-button order-submit"
              type="button"
              :disabled="!canCreateOrder"
              @click="createPendingOrder"
            >
              {{ orderAction === 'create' ? '创建中…' : '创建待支付订单' }}
            </button>
          </aside>
        </div>

        <div v-else class="order-empty-address">
          <p class="state-title">请先添加收货地址</p>
          <p>订单会保存下单时的地址快照。<a href="#/account">前往账户添加收货地址 →</a></p>
        </div>
      </template>

      <p v-if="ordersError" class="order-message order-error" role="alert">{{ ordersError }}</p>
      <p v-if="orderNotice" class="order-message order-success" role="status">{{ orderNotice }}</p>
    </section>


</template>
