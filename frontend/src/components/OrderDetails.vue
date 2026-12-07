<script setup lang="ts">
import type { Order } from '../domain/types'
import { OrderStatus, cancelReasonLabels, paymentResultLabels, receiptSourceLabels, refundResultLabels } from '../domain/enums'
import { formatMoney as money, formatOrderDate as date } from '../shared/format'
withDefaults(defineProps<{ order: Order; recordsExpanded?: boolean }>(), { recordsExpanded: false })
</script>

<template>
  <div class="order-details" aria-label="订单保存结果">
    <div class="order-information">
      <section class="order-delivery" aria-label="收货与物流">
        <h3>收货与物流</h3>
        <div class="order-recipient"><strong>{{ order.recipientName }}</strong><span>{{ order.phone }}</span></div>
        <p class="order-address">{{ order.addressText }}</p>
        <dl class="order-delivery-facts">
          <div><dt>租赁天数</dt><dd>{{ order.rentalDays }} 天</dd></div>
          <div v-if="order.receivedAt"><dt>收货 / 起租</dt><dd>{{ date(order.receivedAt) }}</dd></div>
          <div v-if="order.returnDueAt"><dt>归还截止</dt><dd>{{ date(order.returnDueAt) }}</dd></div>
          <div><dt>发货单号</dt><dd>{{ order.shippingTracking || '暂无发货单号' }}</dd></div>
          <div v-if="order.returnTracking"><dt>归还单号</dt><dd>{{ order.returnTracking }}</dd></div>
        </dl>
      </section>
      <section class="order-fees" aria-label="费用明细">
        <h3>费用明细</h3>
        <dl class="order-fee-lines">
          <div><dt>租金合计</dt><dd>{{ money(order.rentAmount) }}</dd></div>
          <div><dt>押金合计</dt><dd>{{ money(order.depositAmount) }}</dd></div>
          <div class="order-fee-total"><dt>订单总额</dt><dd>{{ money(order.totalAmount) }}</dd></div>
        </dl>
        <p class="order-payment-result">模拟支付：{{ order.paymentResult ? paymentResultLabels[order.paymentResult] : '未支付' }}</p>
        <p v-if="order.refundResult" class="order-refund-result">模拟退款：{{ refundResultLabels[order.refundResult] }} · {{ money(order.refundAmount) }}</p>
        <p v-else-if="order.status !== OrderStatus.CANCELLED && order.status !== OrderStatus.COMPLETED" class="order-fee-note">整单归还验收后，模拟退还原押金。</p>
        <p v-else class="order-fee-note">未产生退款</p>
      </section>
    </div>
    <details class="order-records" :open="recordsExpanded">
      <summary>更多订单信息<span>订单编号、关键时间与处理记录</span></summary>
      <dl class="order-record-facts">
        <div><dt>订单编号</dt><dd>{{ order.id }}</dd></div>
        <div><dt>创建时间</dt><dd>{{ date(order.createdAt) }}</dd></div>
        <div><dt>支付截止</dt><dd>{{ date(order.paymentDueAt) }}</dd></div>
        <div v-if="order.paidAt"><dt>支付时间</dt><dd>{{ date(order.paidAt) }}</dd></div>
        <div v-if="order.cancelledAt"><dt>取消时间</dt><dd>{{ date(order.cancelledAt) }}<template v-if="order.cancelReason"> · {{ cancelReasonLabels[order.cancelReason] }}</template></dd></div>
        <div v-if="order.shippedAt"><dt>发货时间</dt><dd>{{ date(order.shippedAt) }}</dd></div>
        <div v-if="order.autoReceiveAt"><dt>自动收货期限</dt><dd>{{ date(order.autoReceiveAt) }}</dd></div>
        <div v-if="order.receiptSource"><dt>收货确认方式</dt><dd>{{ receiptSourceLabels[order.receiptSource] }}</dd></div>
        <div v-if="order.returnSubmittedAt"><dt>提交归还</dt><dd>{{ date(order.returnSubmittedAt) }}</dd></div>
        <div v-if="order.completedAt"><dt>完成时间</dt><dd>{{ date(order.completedAt) }}</dd></div>
        <div><dt>模拟退款</dt><dd><template v-if="order.refundResult">{{ refundResultLabels[order.refundResult] }} · {{ money(order.refundAmount) }} · {{ date(order.refundedAt) }}</template><template v-else>未产生退款</template></dd></div>
      </dl>
    </details>
  </div>
</template>

<style scoped>
.order-details { min-width: 0; margin-top: 24px; }
.order-information { display: grid; grid-template-columns: minmax(0, 1fr) minmax(240px, .7fr); gap: 28px; }
.order-details h3 { font-size: 16px; margin: 0 0 18px; font-weight: 600; }
.order-delivery { min-width: 0; }
.order-recipient { display: flex; align-items: baseline; flex-wrap: wrap; gap: 8px 14px; font-size: 15px; }
.order-recipient strong { font-weight: 600; }
.order-recipient span, .order-address { color: var(--jl-muted); font-size: 14px; }
.order-address { margin: 8px 0 20px; line-height: 1.8; overflow-wrap: anywhere; }
.order-delivery-facts, .order-fee-lines, .order-record-facts { margin: 0; font-size: 14px; }
.order-delivery-facts > div { display: grid; grid-template-columns: 90px minmax(0, 1fr); gap: 12px; margin-top: 10px; }
.order-details dt { color: var(--jl-muted); }
.order-details dd { margin: 0; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.order-fees { min-width: 0; border-left: 1px solid var(--jl-border); padding-left: 28px; }
.order-fee-lines > div { display: flex; justify-content: space-between; align-items: baseline; gap: 16px; margin-top: 12px; }
.order-fee-lines .order-fee-total { margin-top: 20px; padding-top: 16px; border-top: 1px solid var(--jl-border); }
.order-fee-total dd { font-size: 26px; font-weight: 600; line-height: 1.4; }
.order-fee-note, .order-payment-result, .order-refund-result { margin: 12px 0 0; font-size: 13px; color: var(--jl-muted); line-height: 1.8; }
.order-refund-result { color: var(--jl-primary-strong); }
.order-records { margin-top: 24px; border-top: 1px solid var(--jl-border); }
.order-records summary { cursor: pointer; padding: 18px 0; font-size: 14px; }
.order-records summary span { color: var(--jl-muted); font-size: 12px; margin-left: 14px; }
.order-record-facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px 28px; padding: 4px 0 8px; }
.order-record-facts dt { font-size: 12px; margin-bottom: 5px; }
@media (max-width: 640px) {
  .order-information { grid-template-columns: minmax(0, 1fr); gap: 24px; }
  .order-fees { order: -1; padding: 0 0 24px; border-left: 0; border-bottom: 1px solid var(--jl-border); }
  .order-record-facts { grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .order-records summary span { display: none; }
}
</style>
