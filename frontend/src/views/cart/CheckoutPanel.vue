<script setup lang="ts">
import { ElAlert, ElButton, ElEmpty, ElOption, ElSelect, ElSkeleton } from 'element-plus'
import { computed, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from '../../stores/session'
import { useCartStore } from '../../stores/cart'
import { useAddresses } from '../account/useAddresses'
import { createOrder, fetchConfirmation, saveConfirmation } from '../../api/order'
import { isCancelled } from '../../api/http'
import { formatMoney } from '../../shared/format'
import { errorInfo, orderErrorMessage } from '../../shared/errors'
import { useSessionScope } from '../../shared/sessionScope'
import { ErrorCode, SiteView } from '../../domain/enums'
import type { CheckoutInput } from '../../domain/types'
const session = useSessionStore()
const { currentUser } = storeToRefs(session)
const cartStore = useCartStore()
const { cart, cartItems, cartItemCount, cartAction, cartLoading } = storeToRefs(cartStore)
const { addressList, addressLoading, addressError, selectedAddress, selectedAddressId, loadAddresses } =
  useAddresses()
const ordersError = ref(''),
  orderNotice = ref(''),
  orderAction = ref('')
const router = useRouter(),
  route = useRoute()
let confirmation: CheckoutInput | null = null
const scope = useSessionScope(() => {
  ordersError.value = ''
  orderNotice.value = ''
  orderAction.value = ''
  confirmation = null
})
const canCreateOrder = computed(() =>
  Boolean(
    currentUser.value &&
      cartItemCount.value > 0 &&
      cart.value?.rentalDays &&
      selectedAddress.value &&
      !orderAction.value &&
      !cartAction.value &&
      !cartLoading.value &&
      cartItems.value.every((item) => item.rentable && item.availableStock > 0),
  ),
)
async function recoverConfirmation() {
  const key = route.query.confirmation
  if (typeof key !== 'string' || orderAction.value) return
  const request = scope.request()
  orderAction.value = 'recover'
  try {
    const saved = await fetchConfirmation(key, request.signal)
    if (!request.valid()) return
    confirmation = { confirmationKey: saved.confirmationKey, content: saved.content }
    if (saved.orderId) {
      confirmation = null
      await router.replace({ name: SiteView.ORDERS, query: { created: saved.orderId } })
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) {
      if (errorInfo(cause).code === ErrorCode.RESOURCE_NOT_FOUND) {
        await router.replace({ query: { ...route.query, confirmation: undefined } })
      } else ordersError.value = orderErrorMessage(cause)
    }
  } finally {
    request.done()
    if (request.valid()) orderAction.value = ''
  }
}
watch(
  () => route.query.confirmation,
  () => {
    void recoverConfirmation()
  },
  { immediate: true },
)
async function createPendingOrder() {
  if (orderAction.value || cartAction.value || cartLoading.value) return
  ordersError.value = ''
  orderNotice.value = ''
  // 刷新或上次响应丢失后，先读取已保存结果，再决定是否创建订单。
  if (typeof route.query.confirmation === 'string') {
    await recoverConfirmation()
    if (ordersError.value || route.name !== SiteView.CART) return
  }
  if (!canCreateOrder.value || !cart.value?.rentalDays) {
    ordersError.value = '请选择有效租期、可租卡带和收货地址。'
    return
  }
  const content = {
    gameIds: cartItems.value.map((item) => item.id).sort(),
    rentalDays: cart.value.rentalDays,
    addressId: selectedAddressId.value,
  }
  if (
    !confirmation ||
    confirmation.content.rentalDays !== content.rentalDays ||
    confirmation.content.addressId !== content.addressId ||
    [...confirmation.content.gameIds].sort().join(',') !== content.gameIds.join(',')
  ) {
    confirmation = { confirmationKey: crypto.randomUUID(), content }
  }
  const input = confirmation
  const request = scope.request()
  orderAction.value = 'create'
  try {
    await router.replace({ query: { ...route.query, confirmation: input.confirmationKey } })
    const saved = await saveConfirmation(input, request.signal)
    if (!request.valid()) return
    const orderId = saved.orderId ?? (await createOrder(input, request.signal)).id
    if (!request.valid()) return
    await cartStore.loadCart({ silent: true })
    if (request.valid()) {
      confirmation = null
      await router.replace({ name: SiteView.ORDERS, query: { created: orderId } })
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) {
      ordersError.value = orderErrorMessage(cause)
      const code = errorInfo(cause).code
      if (code === ErrorCode.RESOURCE_NOT_FOUND) await loadAddresses({ silent: true })
      if (code === ErrorCode.GAME_NOT_RENTABLE || code === ErrorCode.INSUFFICIENT_STOCK)
        await cartStore.loadCart({ silent: true })
    }
  } finally {
    request.done()
    if (request.valid()) orderAction.value = ''
  }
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
      <ElSkeleton v-if="addressLoading" :rows="2" animated aria-label="正在读取收货地址" />
      <ElAlert v-else-if="addressError" :title="addressError" type="error" :closable="false" show-icon
        ><ElButton text @click="loadAddresses()">重新读取地址</ElButton></ElAlert
      >
      <div v-else-if="addressList.length" class="order-checkout-grid">
        <div class="order-checkout-main">
          <div class="order-address-select">
            <span id="checkout-address-label">收货地址</span>
            <ElSelect
              v-model="selectedAddressId"
              aria-labelledby="checkout-address-label"
              :disabled="Boolean(orderAction)"
              placeholder="请选择收货地址"
              filterable
            >
              <ElOption
                v-for="address in addressList"
                :key="address.id"
                :value="String(address.id)"
                :label="`${address.isDefault ? '默认 · ' : ''}${address.recipientName} · ${address.phone} · ${address.addressText}`"
              />
            </ElSelect>
            <a class="inline-link" href="#/account">管理收货地址 →</a>
          </div>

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
          <div>
            <span>租金</span><strong>{{ formatMoney(cart?.rentAmount) }}</strong>
          </div>
          <div>
            <span>押金</span><strong>{{ formatMoney(cart?.depositAmount) }}</strong>
          </div>
          <div class="order-total">
            <span>应付总额</span><strong>{{ formatMoney(cart?.totalAmount) }}</strong>
          </div>
          <ElButton
            class="primary-button order-submit"
            native-type="button"
            :disabled="!canCreateOrder"
            @click="createPendingOrder"
            type="primary"
          >
            {{
              orderAction === 'recover'
                ? '核对订单中…'
                : orderAction === 'create'
                  ? '创建中…'
                  : '创建待支付订单'
            }}
          </ElButton>
        </aside>
      </div>

      <ElEmpty v-else description="请先添加收货地址" :image-size="80"
        ><a class="inline-link" href="#/account">前往账户添加收货地址 →</a></ElEmpty
      >
    </template>

    <ElAlert v-if="ordersError" :title="ordersError" type="error" :closable="false" show-icon />
    <ElAlert v-if="orderNotice" :title="orderNotice" type="success" :closable="false" show-icon />
  </section>
</template>
