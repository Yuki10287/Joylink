<script setup lang="ts">
import { ElDescriptions, ElDescriptionsItem, ElTable, ElTableColumn } from 'element-plus'
import 'element-plus/es/components/descriptions/style/css'
import 'element-plus/es/components/descriptions-item/style/css'
import type { Order } from '../domain/types'
import {
  cancelReasonLabels,
  paymentResultLabels,
  receiptSourceLabels,
  refundResultLabels,
} from '../domain/enums'
import {
  formatMoney as money,
  formatOrderDate as date,
  orderAddressLabel,
  rentalSubtotal,
} from '../shared/format'
defineProps<{ order: Order }>()
</script>
<template>
  <div class="order-details" aria-label="订单保存结果">
    <ElTable :data="order.items" row-key="gameId" aria-label="订单卡带明细">
      <ElTableColumn prop="gameName" label="卡带" min-width="160" />
      <ElTableColumn label="日租金" min-width="95"
        ><template #default="{ row }">{{ money(row.dailyRent) }}</template></ElTableColumn
      >
      <ElTableColumn label="租金" min-width="95"
        ><template #default="{ row }">{{
          money(rentalSubtotal(row.dailyRent, order.rentalDays))
        }}</template></ElTableColumn
      >
      <ElTableColumn label="押金" min-width="95"
        ><template #default="{ row }">{{ money(row.deposit) }}</template></ElTableColumn
      >
    </ElTable>
    <ElDescriptions :column="1" border class="order-facts">
      <ElDescriptionsItem label="收货地址">{{ orderAddressLabel(order) }}</ElDescriptionsItem>
      <ElDescriptionsItem label="费用快照"
        >租金 {{ money(order.rentAmount) }} + 押金 {{ money(order.depositAmount) }} = 总额
        {{ money(order.totalAmount) }}</ElDescriptionsItem
      >
      <ElDescriptionsItem label="创建时间">{{ date(order.createdAt) }}</ElDescriptionsItem>
      <ElDescriptionsItem label="支付截止">{{ date(order.paymentDueAt) }}</ElDescriptionsItem>
      <ElDescriptionsItem label="模拟支付"
        >{{ order.paymentResult ? paymentResultLabels[order.paymentResult] : '未支付'
        }}<template v-if="order.paidAt"> · {{ date(order.paidAt) }}</template></ElDescriptionsItem
      >
      <ElDescriptionsItem v-if="order.cancelledAt" label="取消时间"
        >{{ date(order.cancelledAt)
        }}<template v-if="order.cancelReason">
          · {{ cancelReasonLabels[order.cancelReason] }}</template
        ></ElDescriptionsItem
      >
      <ElDescriptionsItem v-if="order.shippingTracking" label="发货单号">{{
        order.shippingTracking
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.shippedAt" label="发货时间">{{
        date(order.shippedAt)
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.autoReceiveAt" label="自动收货期限">{{
        date(order.autoReceiveAt)
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.receivedAt" label="收货 / 起租"
        >{{ date(order.receivedAt)
        }}<template v-if="order.receiptSource">
          · {{ receiptSourceLabels[order.receiptSource] }}</template
        ></ElDescriptionsItem
      >
      <ElDescriptionsItem v-if="order.returnDueAt" label="归还截止">{{
        date(order.returnDueAt)
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.returnTracking" label="归还单号">{{
        order.returnTracking
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.returnSubmittedAt" label="提交归还">{{
        date(order.returnSubmittedAt)
      }}</ElDescriptionsItem>
      <ElDescriptionsItem v-if="order.completedAt" label="完成时间">{{
        date(order.completedAt)
      }}</ElDescriptionsItem>
      <ElDescriptionsItem label="模拟退款"
        ><template v-if="order.refundResult"
          >{{ refundResultLabels[order.refundResult] }} · {{ money(order.refundAmount) }} ·
          {{ date(order.refundedAt) }}</template
        ><template v-else>未产生退款</template></ElDescriptionsItem
      >
    </ElDescriptions>
  </div>
</template>
<style scoped>
.order-details {
  min-width: 0;
  margin-top: 16px;
}
.order-facts {
  margin-top: 16px;
}
.order-facts :deep(.el-descriptions__label) {
  width: 116px;
  white-space: nowrap;
}
.order-facts :deep(.el-descriptions__content) {
  overflow-wrap: anywhere;
}
</style>
