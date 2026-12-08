<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElCheckbox, ElPagination, ElTable, ElTableColumn, ElTag } from 'element-plus'
import { fetchAdminOrders } from '../../api/admin-orders'
import GameCover from '../../components/GameCover.vue'
import { useSessionStore } from '../../stores/session'
import { errorInfo, errorMessage } from '../../shared/errors'
import { ErrorCode, OrderStatus, SiteView, UserRole, orderStatusLabels } from '../../domain/enums'
import type { Id, OrderListItem, OrderGamePreview } from '../../domain/types'
import { formatMoney as money, formatOrderDate as date } from '../../shared/format'

const route = useRoute(), router = useRouter(), session = useSessionStore()
const status = computed(() => route.query.status === 'all' ? '' : Object.values(OrderStatus).find(value => value === route.query.status) ?? OrderStatus.PENDING_SHIPMENT)
const overdueOnly = computed(() => route.query.overdue === '1')
const page = computed(() => Math.max(1, Number(route.query.page) || 1))
const orders = ref<OrderListItem[]>([]), total = ref(0), busy = ref(false), error = ref(''), forbidden = ref(false), reload = ref(0)
const statuses = orderStatusLabels
const statusFilters = [
  { value: '', label: '全部订单' },
  ...Object.values(OrderStatus).map(value => ({ value, label: value === OrderStatus.RETURNING ? '待验收' : statuses[value] })),
] as const
function statusTone(value: OrderStatus) {
  if (value === OrderStatus.PENDING_SHIPMENT || value === OrderStatus.RETURNING) return 'warning'
  if (value === OrderStatus.COMPLETED) return 'success'
  if (value === OrderStatus.CANCELLED || value === OrderStatus.PENDING_PAYMENT) return 'info'
  return 'primary'
}
function orderAction(value: OrderStatus) {
  return value === OrderStatus.PENDING_SHIPMENT ? '去发货' : value === OrderStatus.RETURNING ? '核对归还' : '查看详情'
}
watch([() => route.fullPath, () => session.revision, reload], async (_, __, onCleanup) => {
  if (route.name !== SiteView.ADMIN) return
  if (session.currentUser?.role !== UserRole.ADMIN) { orders.value = []; total.value = 0; return }
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  busy.value = true; error.value = ''
  try {
    const result = await fetchAdminOrders({ status: status.value, overdue: overdueOnly.value || undefined, page: page.value,
      customerId: typeof route.query.customer === 'string' ? route.query.customer : undefined }, controller.signal)
    if (controller.signal.aborted) return
    const lastPage = Math.max(1, Math.ceil(result.total / 10))
    if (page.value > lastPage) { await load(lastPage); return }
    orders.value = result.list; total.value = result.total
  } catch (rawCause) {
    if (controller.signal.aborted) return
    const cause = errorInfo(rawCause)
    if (cause.status === 401 || cause.code === ErrorCode.ACCESS_DENIED) {
      orders.value = []; total.value = 0; forbidden.value = true
      if (cause.status === 401) session.clear(true)
      else void session.refresh()
    }
    error.value = errorMessage(cause)
  } finally { if (!controller.signal.aborted) busy.value = false }
}, { immediate: true })
function load(targetPage: number) {
  return router.replace({ query: { ...route.query, page: targetPage > 1 ? String(targetPage) : undefined } })
}
function filterOverdue(value: boolean | string | number) {
  void router.replace({ query: { ...route.query, status: value ? 'all' : route.query.status, overdue: value ? '1' : undefined, page: undefined } })
}
function selectStatus(value: OrderStatus | '') {
  void router.replace({ query: { ...route.query, status: value === OrderStatus.PENDING_SHIPMENT ? undefined : value || 'all', overdue: undefined, page: undefined } })
}
function openOrder(id: Id) {
  if (!busy.value) void router.push({ name: SiteView.ADMIN_ORDER, params: { orderId: id }, query: { returnTo: route.fullPath } })
}
</script>
<template>
  <section class="orders-panel admin-orders" aria-labelledby="admin-orders-title" :aria-busy="busy">
    <div class="section-heading">
      <div><h2 id="admin-orders-title">订单与发货</h2><p class="section-hint">从待发货到归还验收，在这里处理每一单。</p></div>
      <ElButton v-if="!forbidden" :loading="busy" @click="reload++">刷新订单</ElButton>
    </div>
    <div v-if="!forbidden" class="order-filters">
      <div class="status-filters" role="group" aria-label="订单状态">
        <button v-for="filter in statusFilters" :key="filter.value" type="button"
          :aria-pressed="!overdueOnly && status === filter.value" :disabled="busy"
          @click="selectStatus(filter.value)">{{ filter.label }}</button>
      </div>
      <div class="filter-summary">
        <span>当前筛选共 <strong>{{ total }}</strong> 笔订单</span>
        <ElCheckbox :model-value="overdueOnly" :disabled="busy" @change="filterOverdue">只看逾期订单</ElCheckbox>
      </div>
    </div>
    <ElAlert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-if="!forbidden" class="admin-workspace">
      <div class="admin-list-pane">
        <ElTable :data="orders" row-key="id" highlight-current-row
          :empty-text="busy ? '正在读取订单…' : '当前筛选条件下没有订单。'" @row-click="(row) => openOrder(row.id)">
          <ElTableColumn label="订单与卡带" min-width="310">
            <template #default="{ row }">
              <div class="order-identity">
                <div class="order-cover-pair" aria-hidden="true">
                  <GameCover v-for="game in row.games.slice(0, 2)" :key="game.gameId" :src="game.coverUrl" :name="game.gameName" />
                </div>
                <div class="order-game-names">
                  <strong :title="row.games.map((game: OrderGamePreview) => game.gameName).join('、')">
                    {{ row.games.slice(0, 2).map((game: OrderGamePreview) => game.gameName).join(' / ') }}
                    <template v-if="row.games.length > 2"> 等 {{ row.games.length }} 款</template>
                  </strong>
                  <div class="table-meta">订单 #{{ row.id }} <span>· {{ row.games.length }} 张卡带</span></div>
                </div>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" min-width="105">
            <template #default="{ row }">
              <ElTag :type="statusTone(row.status)" effect="light">{{ statuses[row.status as OrderStatus] }}</ElTag>
              <div v-if="row.overdueDays > 0" class="overdue-label">逾期 {{ row.overdueDays }} 天</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="订单金额 / 租期" min-width="130">
            <template #default="{ row }"><strong class="order-amount">{{ money(row.totalAmount) }}</strong><div class="table-meta">租期 {{ row.rentalDays }} 天</div></template>
          </ElTableColumn>
          <ElTableColumn label="下单时间" min-width="155">
            <template #default="{ row }"><span class="order-created">{{ date(row.createdAt) }}</span></template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="126" fixed="right">
            <template #default="{ row }">
              <ElButton text type="primary" class="admin-order-row" :disabled="busy"
                :aria-label="'查看订单 ' + row.id" @click.stop="openOrder(row.id)">{{ orderAction(row.status) }} →</ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
        <ElPagination class="admin-pagination" :current-page="page" :page-size="10" :total="total"
          :disabled="busy" :pager-count="5" layout="total, prev, pager, next" @current-change="load" />
      </div>
    </div>
  </section>
</template>
<style scoped src="./admin-orders.css"></style>
