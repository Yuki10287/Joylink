<script setup lang="ts">
import { OrderStatus } from '../../domain/enums'
import { formatMoney, formatOrderDate, orderStatusLabel, orderItemsLabel, orderAddressLabel } from '../../shared/format'
import { useOrders } from './useOrders'
const { currentUser, orderNotice, ordersError, ordersLoading, orderList, orderDetailLoading, orderDetails, receiptAction, receiptConfirmId, paymentAction, orderTotal, orderPage, loadOrders, toggleOrderDetails, receiveOrder, payPendingOrder } = useOrders()
</script>
<template>
<div v-if="orderNotice" class="site-notice" role="status">{{ orderNotice }}</div>
<p v-if="ordersError && orderList.length" class="auth-message auth-error" role="alert">{{ ordersError }}</p>
    <section class="orders-panel" aria-labelledby="orders-title">
      <div class="section-heading orders-heading">
        <div>
          <p class="eyebrow">MY ORDERS</p>
          <h2 id="orders-title">租赁记录</h2>
        </div>
        <p class="section-hint">订单金额和地址均为下单时快照</p>
        <button v-if="currentUser" class="secondary-button" type="button" :disabled="ordersLoading || Boolean(paymentAction) || receiptAction !== null" @click="loadOrders()">刷新订单</button>
      </div>

      <div v-if="!currentUser" class="orders-guest">
        <p class="state-title">登录后查看订单</p>
        <p>创建待支付订单后，订单会保存在这里。</p>
      </div>
      <div v-else-if="ordersLoading" class="orders-state" role="status">正在读取订单…</div>
      <div v-else-if="ordersError && !orderList.length" class="orders-state order-error" role="alert">
        <p>{{ ordersError }}</p>
        <button class="secondary-button" type="button" @click="loadOrders()">再试一次</button>
      </div>
      <div v-else-if="orderList.length" class="orders-list">
        <article v-for="order in orderList" :key="order.id" class="order-card">
          <div class="order-card-heading">
            <div>
              <strong>{{ order.orderNo || `订单 #${order.id}` }}</strong>
              <span>{{ formatOrderDate(order.createdAt) }}</span>
            </div>
            <span :class="['order-status-badge', { pending: order.status === OrderStatus.PENDING_PAYMENT }]">
              {{ orderStatusLabel(order.status) }}
            </span>
          </div>
          <div class="order-card-body">
            <p><span>租期</span>{{ order.rentalDays || '—' }} 天</p>
            <p><span>应付</span><strong>{{ formatMoney(order.payableAmount) }}</strong></p>
            <button class="secondary-button" type="button" :disabled="orderDetailLoading !== null || receiptAction !== null || Boolean(paymentAction)" @click="toggleOrderDetails(order)">
              {{ orderDetailLoading === order.id ? '读取中…' : orderDetails[order.id] ? '收起详情' : '查看详情' }}
            </button>
            <template v-if="orderDetails[order.id]">
              <p><span>条目</span>{{ orderItemsLabel(orderDetails[order.id]) }}</p>
              <p class="order-address-snapshot"><span>地址</span>{{ orderAddressLabel(orderDetails[order.id].shippingAddress) }}</p>
              <template v-if="orderDetails[order.id].shipment">
                <p><span>物流公司</span>{{ orderDetails[order.id].shipment?.carrier }}</p>
                <p><span>物流单号</span>{{ orderDetails[order.id].shipment?.trackingNo }}</p>
                <p><span>发货时间</span>{{ formatOrderDate(orderDetails[order.id].shipment?.shippedAt) }}</p>
              </template>
              <template v-if="orderDetails[order.id].receivedAt">
                <p><span>确认收货</span>{{ formatOrderDate(orderDetails[order.id].receivedAt) }}</p>
                <p><span>归还截止</span>{{ formatOrderDate(orderDetails[order.id].returnDueAt) }}</p>
              </template>
            </template>
          </div>
          <div v-if="order.status === OrderStatus.SHIPPED" class="order-card-actions">
            <template v-if="receiptConfirmId === order.id">
              <span>请确认已收到卡带。提交后开始计算 {{ order.rentalDays }} 天租期。</span>
              <button class="primary-button" type="button" :disabled="receiptAction !== null || orderDetailLoading !== null || Boolean(paymentAction)" @click="receiveOrder(order)">{{ receiptAction === order.id ? '确认中…' : '已收到，开始租期' }}</button>
              <button class="secondary-button" type="button" :disabled="receiptAction !== null" @click="receiptConfirmId = null">取消</button>
            </template>
            <button v-else class="primary-button" type="button" :disabled="receiptAction !== null || orderDetailLoading !== null || Boolean(paymentAction)" @click="receiptConfirmId = order.id">确认收货</button>
          </div>
          <div v-if="order.status === OrderStatus.PENDING_PAYMENT" class="order-card-actions">
            <button
              class="primary-button order-pay-button"
              type="button"
              :disabled="Boolean(paymentAction) || receiptAction !== null || orderDetailLoading !== null"
              @click="payPendingOrder(order)"
            >
              {{ paymentAction === `pay:${order.id}` ? '支付中…' : '模拟支付' }}
            </button>
            <span class="order-pay-hint">本地模拟，不产生真实扣款</span>
          </div>
        </article>
      </div>
      <div v-else class="orders-empty">
        <p class="state-title">还没有订单</p>
        <p>确认下单后，待支付订单会显示在这里。</p>
      </div>
      <div v-if="currentUser && orderTotal > 0" class="order-card-actions">
        <button class="secondary-button" type="button" :disabled="ordersLoading || Boolean(paymentAction) || receiptAction !== null || orderPage <= 1" @click="loadOrders({ page: orderPage - 1 })">上一页</button>
        <span>第 {{ orderPage }} / {{ Math.ceil(orderTotal / 10) }} 页，共 {{ orderTotal }} 笔</span>
        <button class="secondary-button" type="button" :disabled="ordersLoading || Boolean(paymentAction) || receiptAction !== null || orderPage * 10 >= orderTotal" @click="loadOrders({ page: orderPage + 1 })">下一页</button>
      </div>
    </section>


</template>
