<script setup lang="ts">
import { computed, nextTick, onActivated, onDeactivated, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElForm, ElFormItem, ElInput, ElPagination, ElSelect, ElOption, ElTag, type FormInstance, type FormRules } from 'element-plus'
import { fetchCustomer, fetchCustomerVisits, updateCustomer, type GameVisit } from '../../api/admin-customers'
import { fetchAdminOrders } from '../../api/admin-orders'
import { ApiError, isCancelled } from '../../api/http'
import { OrderStatus, SiteView, orderStatusLabels } from '../../domain/enums'
import type { Id, OrderListItem, User } from '../../domain/types'
import GameCover from '../../components/GameCover.vue'
import { errorMessage } from '../../shared/errors'
import { formatOrderDate as date, formatMoney } from '../../shared/format'
import { showMessage } from '../../shared/message'
import './admin-customers.css'

const route = useRoute(), router = useRouter()
// 每个客户实例由路由 key 隔离，离开后保留页签、筛选和列表以便返回。
const customerId = String(route.params.customerId)
const active = ref(false), reload = ref(0)
const customer = ref<User | null>(null), profileError = ref(''), profileBusy = ref(false)
const orders = ref<OrderListItem[]>([]), visits = ref<GameVisit[]>([]), total = ref(0), busy = ref(false), error = ref('')
const editing = ref(false), saving = ref(false), saveError = ref('')
const form = reactive({ nickname: '', email: '' }), fieldErrors = reactive({ nickname: '', email: '' })
const profileForm = ref<FormInstance>(), editButton = ref<InstanceType<typeof ElButton>>()
const startDate = ref(''), endDate = ref(''), dateError = ref('')
const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
const tab = computed(() => route.query.tab === 'visits' ? 'visits' : 'orders')
const page = computed(() => Math.max(1, Number(route.query[tab.value === 'visits' ? 'visitsPage' : 'ordersPage']) || 1))
const status = computed(() => Object.values(OrderStatus).find(value => value === route.query.status) ?? '')
const textQuery = (name: string) => typeof route.query[name] === 'string' ? route.query[name] as string : ''
const rules: FormRules = {
  nickname: [{ required: true, whitespace: true, min: 1, max: 30, message: '昵称须为 1～30 个字符。', trigger: 'blur' }],
  email: [{ required: true, message: '请填写邮箱。', trigger: 'blur' }, { type: 'email', message: '请填写有效的邮箱。', trigger: 'blur' }],
}
let saveController: AbortController | undefined
onActivated(() => { active.value = true; reload.value++ })
onDeactivated(() => { active.value = false; saveController?.abort() })
watch([active, reload], async ([isActive], _, onCleanup) => {
  if (!isActive) return
  const request = new AbortController()
  onCleanup(() => request.abort())
  profileBusy.value = true; profileError.value = ''
  try {
    const result = await fetchCustomer(customerId, request.signal)
    if (!request.signal.aborted) customer.value = result
  } catch (cause) {
    if (!request.signal.aborted && !isCancelled(cause)) { customer.value = null; profileError.value = errorMessage(cause) }
  } finally { if (!request.signal.aborted) profileBusy.value = false }
})
watch([active, () => route.fullPath, reload, () => customer.value?.id], async ([isActive], _, onCleanup) => {
  if (!isActive || route.name !== SiteView.ADMIN_CUSTOMER || String(route.params.customerId) !== customerId || !customer.value) return
  const request = new AbortController()
  onCleanup(() => request.abort())
  busy.value = true; error.value = ''
  dateError.value = ''
  startDate.value = textQuery('startDate'); endDate.value = textQuery('endDate')
  const currentTab = tab.value
  try {
    if (currentTab === 'orders') {
      const result = await fetchAdminOrders({ customerId, status: status.value, page: page.value }, request.signal)
      if (!request.signal.aborted) { orders.value = result.list; total.value = result.total }
    } else {
      const result = await fetchCustomerVisits(customerId, { page: page.value, startDate: startDate.value, endDate: endDate.value }, request.signal)
      if (!request.signal.aborted) { visits.value = result.list; total.value = result.total }
    }
  } catch (cause) {
    if (!request.signal.aborted && !isCancelled(cause)) { orders.value = []; visits.value = []; total.value = 0; error.value = errorMessage(cause) }
  } finally { if (!request.signal.aborted) busy.value = false }
})
function setQuery(values: Record<string, string | undefined>) {
  void router.replace({ query: { ...route.query, ...values } })
}
function selectTab(value: 'orders' | 'visits') { if (value !== tab.value) { total.value = 0; setQuery({ tab: value }) } }
function changePage(value: number) { setQuery({ [tab.value === 'visits' ? 'visitsPage' : 'ordersPage']: String(value) }) }
function filterDates(clear = false) {
  if (clear) { startDate.value = ''; endDate.value = '' }
  dateError.value = startDate.value && endDate.value && startDate.value > endDate.value ? '结束日期不能早于开始日期。' : ''
  if (!dateError.value) setQuery({ startDate: startDate.value || undefined, endDate: endDate.value || undefined, visitsPage: undefined })
}
function back() {
  if (router.options.history.state.back) router.back()
  else void router.replace({ name: SiteView.ADMIN_CUSTOMERS })
}
function openOrder(id: Id) {
  void router.push({ name: SiteView.ADMIN, query: { orderId: id, customer: customerId, status: status.value || 'all', page: String(page.value) } })
}
async function editProfile() {
  if (!customer.value) return
  Object.assign(form, { nickname: customer.value.nickname, email: customer.value.email })
  fieldErrors.nickname = ''; fieldErrors.email = ''; saveError.value = ''; editing.value = true
  await nextTick()
  document.getElementById('customer-nickname')?.focus()
}
async function cancelEdit() {
  editing.value = false
  await nextTick()
  editButton.value?.$el.focus()
}
async function saveProfile() {
  if (saving.value) return
  form.nickname = form.nickname.trim(); form.email = form.email.trim()
  fieldErrors.nickname = ''; fieldErrors.email = ''; saveError.value = ''
  if (!await profileForm.value?.validate().catch(() => false)) return
  saving.value = true; saveController = new AbortController()
  try {
    const result = await updateCustomer(customerId, form, saveController.signal)
    if (!saveController.signal.aborted) { customer.value = result; await cancelEdit(); showMessage('客户资料已更新。') }
  } catch (cause) {
    if (!saveController.signal.aborted && !isCancelled(cause)) {
      saveError.value = errorMessage(cause)
      if (cause instanceof ApiError) for (const item of cause.errors) {
        if (item.field === 'nickname' || item.field === 'email') fieldErrors[item.field] = item.message
      }
    }
  } finally { saving.value = false }
}
</script>

<template>
  <section class="customer-workspace customer-detail" aria-labelledby="customer-title">
    <ElButton class="customer-back" text :disabled="saving" @click="back">← 返回</ElButton>
    <ElAlert v-if="profileError" :title="profileError" type="error" :closable="false" show-icon />
    <div v-if="!customer" class="customer-empty">
      <h1 id="customer-title">{{ profileBusy ? '正在读取客户资料…' : '暂时无法查看这位客户' }}</h1>
      <ElButton v-if="!profileBusy" @click="reload++">重新读取</ElButton>
    </div>
    <template v-else>
      <header class="customer-profile">
        <span class="customer-avatar customer-avatar-large" aria-hidden="true">{{ customer.nickname.slice(0, 1) }}</span>
        <div class="customer-profile-identity"><h1 id="customer-title">{{ customer.nickname }}</h1><p>@{{ customer.username }}<span>注册于 {{ date(customer.createdAt) }}</span></p><p class="customer-profile-email">{{ customer.email }}</p></div>
        <ElButton v-if="!editing" ref="editButton" @click="editProfile">编辑资料</ElButton>
      </header>
      <ElForm v-if="editing" ref="profileForm" class="customer-edit" :model="form" :rules="rules" :disabled="saving" label-position="top" novalidate @submit.prevent="saveProfile">
        <h2>编辑客户资料</h2>
        <div class="customer-edit-fields">
          <ElFormItem label="昵称" prop="nickname" :error="fieldErrors.nickname"><ElInput id="customer-nickname" v-model="form.nickname" maxlength="30" /></ElFormItem>
          <ElFormItem label="邮箱" prop="email" :error="fieldErrors.email"><ElInput v-model="form.email" type="email" /></ElFormItem>
        </div>
        <p class="customer-note">新邮箱用于之后生成的发货通知，已生成的通知保持原收件地址。</p>
        <ElAlert v-if="saveError" :title="saveError" type="error" :closable="false" show-icon />
        <div class="customer-form-actions"><ElButton type="primary" native-type="submit" :loading="saving">保存资料</ElButton><ElButton :disabled="saving" @click="cancelEdit">取消</ElButton></div>
      </ElForm>
      <div class="customer-record-tabs" role="group" aria-label="客户记录">
        <button type="button" :aria-pressed="tab === 'orders'" @click="selectTab('orders')">租赁记录</button>
        <button type="button" :aria-pressed="tab === 'visits'" @click="selectTab('visits')">浏览记录</button>
      </div>
      <div v-if="tab === 'orders'" class="customer-record-tools">
        <div><label for="customer-order-status">订单状态</label><ElSelect id="customer-order-status" :model-value="status" @update:model-value="setQuery({ status: $event || undefined, ordersPage: undefined })"><ElOption label="全部状态" value="" /><ElOption v-for="value in Object.values(OrderStatus)" :key="value" :label="orderStatusLabels[value]" :value="value" /></ElSelect></div>
        <p class="customer-note">包含待支付和已取消订单，金额为租金与押金合计。</p>
      </div>
      <form v-else class="customer-date-filter" @submit.prevent="filterDates()">
        <div><label for="visit-start">开始日期</label><input id="visit-start" v-model="startDate" type="date" :max="endDate || today" /></div>
        <div><label for="visit-end">结束日期</label><input id="visit-end" v-model="endDate" type="date" :min="startDate" :max="today" /></div>
        <ElButton native-type="submit" :disabled="busy">筛选日期</ElButton><ElButton v-if="textQuery('startDate') || textQuery('endDate')" :disabled="busy" @click="filterDates(true)">清除日期</ElButton>
        <p v-if="dateError" class="customer-date-error" role="alert">{{ dateError }}</p>
      </form>
      <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <div class="customer-record-heading"><p aria-live="polite">{{ busy ? '正在读取记录…' : '共 ' + total + ' 条记录' }}</p><ElButton text :loading="busy" @click="reload++">刷新记录</ElButton></div>
      <ul v-if="tab === 'orders'" class="customer-records" aria-label="租赁记录">
        <li v-for="order in orders" :key="order.id">
          <button class="customer-order-row" type="button" :aria-label="'查看订单 ' + order.id" @click="openOrder(order.id)">
            <GameCover :src="order.games[0]?.coverUrl ?? ''" :name="order.games[0]?.gameName ?? '卡带'" />
            <span class="customer-order-games"><strong>{{ order.games.map(game => game.gameName).join(' / ') }}</strong><small>订单 #{{ order.id }} · {{ order.rentalDays }} 天 · {{ date(order.createdAt) }}</small></span>
            <ElTag effect="plain">{{ orderStatusLabels[order.status] }}</ElTag><strong class="customer-order-amount">{{ formatMoney(order.totalAmount) }}</strong><span class="customer-row-action">查看 →</span>
          </button>
        </li>
      </ul>
      <ul v-else class="customer-records" aria-label="浏览记录">
        <li v-for="visit in visits" :key="visit.id" class="customer-visit-row"><GameCover :src="visit.coverUrl" :name="visit.gameName" /><strong>{{ visit.gameName }}</strong><time>{{ date(visit.occurredAt) }}</time></li>
      </ul>
      <div v-if="!busy && !error && (tab === 'orders' ? !orders.length : !visits.length)" class="customer-empty">
        <h2>{{ tab === 'orders' ? '暂无符合条件的租赁记录' : '暂无符合条件的浏览记录' }}</h2>
        <p>{{ tab === 'orders' ? '客户下单后，可在这里查看和处理订单。' : '浏览记录从功能上线后开始积累，仅记录登录后打开游戏详情的访问。' }}</p>
      </div>
      <ElPagination v-if="total" class="admin-pagination" :current-page="page" :total="total" :page-size="10" :pager-count="5" :disabled="busy" layout="total, prev, pager, next" @current-change="changePage" />
    </template>
  </section>
</template>
