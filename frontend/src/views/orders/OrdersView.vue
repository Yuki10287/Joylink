<script setup lang="ts">
import { ElAlert, ElButton, ElEmpty, ElPagination, ElPopconfirm, ElSkeleton, ElTag } from 'element-plus'
import { OrderStatus, UserRole } from '../../domain/enums'
import {
  formatMoney,
  formatOrderDate,
  orderStatusLabel,
  orderItemsLabel,
  orderAddressLabel,
} from '../../shared/format'
import { useOrders } from './useOrders'
const {
  currentUser,
  orderNotice,
  ordersError,
  ordersLoading,
  orderList,
  orderDetailLoading,
  orderDetails,
  receiptAction,
  receiptConfirmId,
  paymentAction,
  orderTotal,
  orderPage,
  loadOrders,
  toggleOrderDetails,
  receiveOrder,
  payPendingOrder,
} = useOrders()
</script>
<template>
  <ElAlert v-if="orderNotice" :title="orderNotice" type="success" :closable="false" show-icon />
  <ElAlert
    v-if="ordersError && orderList.length"
    :title="ordersError"
    type="error"
    :closable="false"
    show-icon
  />
  <section class="orders-panel" aria-labelledby="orders-title">
    <div class="section-heading orders-heading">
      <div>
        <p class="eyebrow">MY ORDERS</p>
        <h2 id="orders-title">租赁记录</h2>
      </div>
      <p class="section-hint">订单金额和地址均为下单时快照</p>
      <ElButton
        v-if="currentUser"
        class="secondary-button"
        native-type="button"
        :disabled="ordersLoading || Boolean(paymentAction) || receiptAction !== null"
        @click="loadOrders()"
        >刷新订单</ElButton
      >
    </div>

    <ElEmpty
      v-if="currentUser?.role !== UserRole.CUSTOMER"
      description="登录顾客账户后查看订单"
      :image-size="80"
    />
    <ElSkeleton v-else-if="ordersLoading" :rows="4" animated aria-label="正在读取订单" />
    <ElAlert
      v-else-if="ordersError && !orderList.length"
      :title="ordersError"
      type="error"
      :closable="false"
      show-icon
      ><ElButton text @click="loadOrders()">再试一次</ElButton></ElAlert
    >
    <div v-else-if="orderList.length" class="orders-list">
      <article v-for="order in orderList" :key="order.id" class="order-card">
        <div class="order-card-heading">
          <div>
            <strong>{{ `订单 #${order.id}` }}</strong>
            <span>{{ formatOrderDate(order.createdAt) }}</span>
          </div>
          <ElTag :type="order.status === OrderStatus.PENDING_PAYMENT ? 'warning' : 'info'" effect="plain">{{
            orderStatusLabel(order.status)
          }}</ElTag>
        </div>
        <div class="order-card-body">
          <p><span>租期</span>{{ order.rentalDays || '—' }} 天</p>
          <p>
            <span>应付</span><strong>{{ formatMoney(order.totalAmount) }}</strong>
          </p>
          <ElButton
            class="secondary-button"
            native-type="button"
            :disabled="orderDetailLoading !== null || receiptAction !== null || Boolean(paymentAction)"
            @click="toggleOrderDetails(order)"
          >
            {{
              orderDetailLoading === order.id ? '读取中…' : orderDetails[order.id] ? '收起详情' : '查看详情'
            }}
          </ElButton>
          <template v-if="orderDetails[order.id]">
            <p><span>条目</span>{{ orderItemsLabel(orderDetails[order.id]) }}</p>
            <p class="order-address-snapshot">
              <span>地址</span>{{ orderAddressLabel(orderDetails[order.id]) }}
            </p>
            <template v-if="orderDetails[order.id].shippingTracking">
              <p><span>物流单号</span>{{ orderDetails[order.id].shippingTracking }}</p>
              <p><span>发货时间</span>{{ formatOrderDate(orderDetails[order.id].shippedAt) }}</p>
            </template>
            <template v-if="orderDetails[order.id].receivedAt">
              <p><span>确认收货</span>{{ formatOrderDate(orderDetails[order.id].receivedAt) }}</p>
              <p><span>归还截止</span>{{ formatOrderDate(orderDetails[order.id].returnDueAt) }}</p>
            </template>
          </template>
        </div>
        <div v-if="order.status === OrderStatus.SHIPPED" class="order-card-actions">
          <ElPopconfirm
            :title="`确认已收到卡带？提交后开始计算 ${order.rentalDays} 天租期。`"
            confirm-button-text="已收到，开始租期"
            cancel-button-text="取消"
            :width="300"
            @confirm="receiveOrder(order)"
            @cancel="receiptConfirmId = null"
          >
            <template #reference
              ><ElButton
                type="primary"
                :disabled="receiptAction !== null || orderDetailLoading !== null || Boolean(paymentAction)"
                :loading="receiptAction === order.id"
                @click="receiptConfirmId = order.id"
                >确认收货</ElButton
              ></template
            >
          </ElPopconfirm>
        </div>
        <div v-if="order.status === OrderStatus.PENDING_PAYMENT" class="order-card-actions">
          <ElButton
            class="primary-button order-pay-button"
            native-type="button"
            :disabled="Boolean(paymentAction) || receiptAction !== null || orderDetailLoading !== null"
            @click="payPendingOrder(order)"
            type="primary"
          >
            {{ paymentAction === `pay:${order.id}` ? '支付中…' : '模拟支付' }}
          </ElButton>
          <span class="order-pay-hint">本地模拟，不产生真实扣款</span>
        </div>
      </article>
    </div>
    <ElEmpty v-else description="还没有订单，确认下单后会显示在这里。" :image-size="80" />
    <ElPagination
      v-if="currentUser && orderTotal > 0"
      :current-page="orderPage"
      :page-size="10"
      :total="orderTotal"
      :disabled="ordersLoading || Boolean(paymentAction) || receiptAction !== null"
      :pager-count="5"
      layout="total, prev, pager, next"
      @current-change="(page) => loadOrders({ page })"
    />
  </section>
</template>
