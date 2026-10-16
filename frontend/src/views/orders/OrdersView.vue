<script setup lang="ts">
import { ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElDialog,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElOption,
  ElPagination,
  ElPopconfirm,
  ElSelect,
  ElSkeleton,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { OrderStatus, UserRole, orderStatusLabels } from '../../domain/enums'
import {
  formatMoney,
  formatOrderDate,
  orderStatusLabel,
  formatCountdown,
  paymentSecondsLeft,
  orderOverdueDays,
} from '../../shared/format'
import OrderDetails from '../../components/OrderDetails.vue'
import { useOrders } from './useOrders'
const {
  currentUser,
  orderNotice,
  ordersError,
  ordersLoading,
  orderList,
  orderDetailLoading,
  orderDetails,
  receiptConfirmId,
  action,
  actionBusy,
  orderTotal,
  orderPage,
  status,
  overdueOnly,
  now,
  returnOrder,
  returnTracking,
  loadOrders,
  toggleOrderDetails,
  receiveOrder,
  payPendingOrder,
  cancelCustomerOrder,
  openReturn,
  returnCustomerOrder,
} = useOrders()
const returnForm = ref<FormInstance>()
const returnRules: FormRules = {
  tracking: [
    {
      required: true,
      min: 1,
      max: 255,
      whitespace: true,
      message: '请填写 1～255 个字符的归还单号。',
      trigger: 'blur',
    },
  ],
}
async function submitReturn() {
  if (await returnForm.value?.validate().catch(() => false)) await returnCustomerOrder()
}
</script>
<template>
  <ElAlert v-if="orderNotice" :title="orderNotice" type="info" :closable="false" show-icon />
  <ElAlert v-if="ordersError" :title="ordersError" type="error" :closable="false" show-icon />
  <section class="orders-panel" aria-labelledby="orders-title">
    <div class="section-heading orders-heading">
      <div>
        <p class="eyebrow">MY ORDERS</p>
        <h2 id="orders-title">租赁记录</h2>
      </div>
      <p class="section-hint">订单金额和地址均为下单时快照 · 时间为北京时间</p>
    </div>
    <ElForm
      v-if="currentUser?.role === UserRole.CUSTOMER"
      inline
      class="orders-toolbar"
      :disabled="ordersLoading || actionBusy || orderDetailLoading !== null"
      @submit.prevent="loadOrders({ page: 1 })"
    >
      <ElFormItem label="订单状态"
        ><ElSelect
          v-model="status"
          aria-label="订单状态"
          :empty-values="[null, undefined]"
          @change="loadOrders({ page: 1 })"
        >
          <ElOption label="全部状态" value="" /><ElOption
            v-for="(label, value) in orderStatusLabels"
            :key="value"
            :label="label"
            :value="value"
          /> </ElSelect
      ></ElFormItem>
      <ElFormItem
        ><ElCheckbox v-model="overdueOnly" @change="loadOrders({ page: 1 })">只看逾期</ElCheckbox></ElFormItem
      >
      <ElFormItem><ElButton native-type="submit" :loading="ordersLoading">刷新订单</ElButton></ElFormItem>
    </ElForm>
    <ElEmpty
      v-if="currentUser?.role !== UserRole.CUSTOMER"
      description="登录顾客账户后查看订单"
      :image-size="80"
    />
    <ElSkeleton v-else-if="ordersLoading" :rows="4" animated aria-label="正在读取订单" />
    <div v-else-if="orderList.length" class="orders-list">
      <article v-for="order in orderList" :key="order.id" class="order-card" :data-order-id="order.id">
        <div class="order-card-heading">
          <div>
            <strong>订单 #{{ order.id }}</strong
            ><span>{{ formatOrderDate(order.createdAt) }}</span>
          </div>
          <div class="order-tags">
            <ElTag :type="order.status === OrderStatus.PENDING_PAYMENT ? 'warning' : 'info'" effect="plain">{{
              orderStatusLabel(order.status)
            }}</ElTag>
            <ElTag v-if="orderOverdueDays(order, now) > 0" type="danger" effect="plain"
              >逾期 {{ orderOverdueDays(order, now) }} 天</ElTag
            >
          </div>
        </div>
        <div class="order-card-body">
          <p><span>租期</span>{{ order.rentalDays }} 天</p>
          <p>
            <span>应付</span><strong>{{ formatMoney(order.totalAmount) }}</strong>
          </p>
          <ElButton
            class="order-detail-toggle"
            :disabled="orderDetailLoading !== null || actionBusy"
            @click="toggleOrderDetails(order)"
            >{{
              orderDetailLoading === order.id ? '读取中…' : orderDetails[order.id] ? '收起详情' : '查看详情'
            }}</ElButton
          >
          <p v-if="order.paidAt"><span>模拟支付成功</span>{{ formatOrderDate(order.paidAt) }}</p>
          <p v-if="order.refundResult">
            <span>模拟退款成功</span>{{ formatMoney(order.refundAmount) }} ·
            {{ formatOrderDate(order.refundedAt) }}
          </p>
          <p v-if="order.returnDueAt"><span>归还截止</span>{{ formatOrderDate(order.returnDueAt) }}</p>
          <p v-if="order.returnTracking"><span>归还单号</span>{{ order.returnTracking }}</p>
        </div>
        <OrderDetails v-if="orderDetails[order.id]" :order="orderDetails[order.id]!" />
        <div v-if="order.status === OrderStatus.PENDING_PAYMENT" class="payment-deadline">
          <strong>剩余支付时间 {{ formatCountdown(paymentSecondsLeft(order, now)) }}</strong>
          <span v-if="paymentSecondsLeft(order, now) === 0">支付期限已到，请刷新核对订单状态。</span>
          <span v-else>截止 {{ formatOrderDate(order.paymentDueAt) }}，刷新不会延长支付期限。</span>
        </div>
        <div
          class="order-card-actions"
          v-if="
            [
              OrderStatus.PENDING_PAYMENT,
              OrderStatus.PENDING_SHIPMENT,
              OrderStatus.SHIPPED,
              OrderStatus.RENTING,
            ].includes(order.status)
          "
        >
          <ElButton
            v-if="order.status === OrderStatus.PENDING_PAYMENT"
            type="primary"
            class="order-pay-button"
            :disabled="actionBusy || orderDetailLoading !== null || paymentSecondsLeft(order, now) === 0"
            :loading="action?.id === order.id && action.kind === 'payment'"
            @click="payPendingOrder(order)"
            >模拟支付</ElButton
          >
          <ElPopconfirm
            v-if="[OrderStatus.PENDING_PAYMENT, OrderStatus.PENDING_SHIPMENT].includes(order.status)"
            title="确认取消整笔订单？已支付且未发货时，将模拟退还原租金和押金。"
            confirm-button-text="确认取消订单"
            cancel-button-text="保留订单"
            :width="300"
            @confirm="cancelCustomerOrder(order)"
          >
            <template #reference
              ><ElButton
                class="order-cancel-button"
                :disabled="actionBusy || orderDetailLoading !== null"
                :loading="action?.id === order.id && action.kind === 'cancellation'"
                >取消订单</ElButton
              ></template
            >
          </ElPopconfirm>
          <ElPopconfirm
            v-if="order.status === OrderStatus.SHIPPED"
            :title="'确认已收到卡带？提交后开始计算 ' + order.rentalDays + ' 天租期。'"
            confirm-button-text="已收到，开始租期"
            cancel-button-text="取消"
            :width="300"
            @confirm="receiveOrder(order)"
            @cancel="receiptConfirmId = null"
          >
            <template #reference
              ><ElButton
                type="primary"
                :disabled="actionBusy || orderDetailLoading !== null"
                :loading="action?.id === order.id && action.kind === 'receipt'"
                @click="receiptConfirmId = order.id"
                >确认收货</ElButton
              ></template
            >
          </ElPopconfirm>
          <ElButton
            v-if="order.status === OrderStatus.RENTING"
            type="primary"
            :disabled="actionBusy || orderDetailLoading !== null"
            @click="openReturn(order)"
            >提交整单归还</ElButton
          >
          <span v-if="order.status === OrderStatus.PENDING_PAYMENT" class="order-pay-hint"
            >本地模拟，不产生真实扣款</span
          >
        </div>
        <p v-if="order.status === OrderStatus.RETURNING" class="order-stage-hint">
          已提交整单归还，等待管理员确认全部卡带收齐后退还押金。
        </p>
        <p v-if="orderOverdueDays(order, now) > 0" class="order-stage-hint">
          逾期仅作记录，不增加费用；整单收齐后仍退还原押金。
        </p>
      </article>
    </div>
    <ElEmpty
      v-else-if="!ordersError"
      :description="
        status || overdueOnly ? '当前筛选条件下没有订单。' : '还没有订单，确认下单后会显示在这里。'
      "
      :image-size="80"
    />
    <ElPagination
      v-if="currentUser && orderTotal > 0"
      :current-page="orderPage"
      :page-size="10"
      :total="orderTotal"
      :disabled="ordersLoading || actionBusy || orderDetailLoading !== null"
      :pager-count="5"
      layout="total, prev, pager, next"
      @current-change="(page) => loadOrders({ page })"
    />
  </section>
  <ElDialog
    :model-value="Boolean(returnOrder)"
    title="提交整单归还"
    width="min(520px, 92vw)"
    destroy-on-close
    :close-on-click-modal="!actionBusy"
    :close-on-press-escape="!actionBusy"
    :show-close="!actionBusy"
    @update:model-value="
      (value) => {
        if (!value && !actionBusy) returnOrder = null
      }
    "
  >
    <p>请寄出本订单的全部卡带后填写归还单号。提交后等待管理员收齐确认；归还单号提交成功后不能修改。</p>
    <ElAlert v-if="ordersError" :title="ordersError" type="error" :closable="false" show-icon />
    <ElForm
      ref="returnForm"
      class="return-form"
      :model="{ tracking: returnTracking }"
      :rules="returnRules"
      :disabled="actionBusy"
      label-position="top"
      @submit.prevent="submitReturn"
    >
      <ElFormItem label="归还单号" prop="tracking"
        ><ElInput
          v-model.trim="returnTracking"
          name="returnTracking"
          maxlength="255"
          placeholder="填写归还物流单号"
      /></ElFormItem>
      <ElButton type="primary" native-type="submit" :loading="actionBusy">确认提交归还</ElButton>
    </ElForm>
  </ElDialog>
</template>
<style scoped>
.orders-toolbar .el-select {
  width: 160px;
}
.order-card {
  min-width: 0;
}
.order-tags {
  justify-items: end;
}
.order-card-actions {
  flex-wrap: wrap;
}
.payment-deadline {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 20px;
  margin-top: 16px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.payment-deadline strong {
  color: var(--el-color-primary);
  font-variant-numeric: tabular-nums;
}
.order-stage-hint {
  margin: 16px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
@media (max-width: 760px) {
  .order-detail-toggle {
    grid-column: 1 / -1;
    order: 1;
  }
}
</style>
