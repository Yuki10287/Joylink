<script setup lang="ts">
import InPagePanel from '../../components/InPagePanel.vue'
import { onMounted, reactive, ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElDescriptions,
  ElDescriptionsItem,
  ElForm,
  ElFormItem,
  ElInput,
  ElOption,
  ElPagination,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import 'element-plus/es/components/descriptions/style/css'
import 'element-plus/es/components/descriptions-item/style/css'
import { fetchOperationLogs } from '../../api/admin-operations'
import {
  type OperationLog,
  type OperationLogQuery,
  OperationResult,
  actorKindLabels,
  entityTypeLabels,
  operationActionLabels,
  operationResultLabels,
  operationSourceLabels,
} from '../../domain/operations'
import {
  emailStatusLabels,
  orderStatusLabels,
  paymentResultLabels,
  refundResultLabels,
} from '../../domain/enums'
import { useSessionScope } from '../../shared/sessionScope'
import { errorMessage } from '../../shared/errors'
import { isCancelled } from '../../api/http'
import { formatOrderDate as date, formatMoney } from '../../shared/format'

const panelTrigger = ref<HTMLElement | null>(null)
const items = ref<OperationLog[]>([]),
  page = ref(1),
  total = ref(0)
const busy = ref(false),
  error = ref(''),
  selected = ref<OperationLog | null>(null),
  detailOpen = ref(false)
const form = ref<FormInstance>()
const filters = reactive<OperationLogQuery>({ action: '', entityType: '', entityId: '', result: '' })
let appliedFilters: OperationLogQuery = {}
const rules: FormRules = {
  entityId: [{ pattern: /^[1-9][0-9]{0,18}$/, message: '对象编号须为正整数，最多 19 位', trigger: 'blur' }],
}
const scope = useSessionScope(() => {
  items.value = []
  total.value = 0
  selected.value = null
  detailOpen.value = false
  busy.value = false
  error.value = ''
})
async function load(targetPage = 1) {
  if (busy.value) return
  const request = scope.request()
  busy.value = true
  error.value = ''
  items.value = []
  total.value = 0
  try {
    const result = await fetchOperationLogs({ ...appliedFilters, page: targetPage }, request.signal)
    if (request.valid()) {
      items.value = result.list
      total.value = result.total
      page.value = result.page
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) busy.value = false
  }
}
async function search() {
  if (!(await form.value?.validate().catch(() => false))) return
  appliedFilters = { ...filters }
  await load(1)
}
function resetFilters() {
  Object.assign(filters, { action: '', entityType: '', entityId: '', result: '' })
  form.value?.clearValidate()
  appliedFilters = {}
  void load(1)
}
function showDetail(row: OperationLog) {
  panelTrigger.value = document.activeElement as HTMLElement | null
  selected.value = row
  detailOpen.value = true
}
const detailLabels: Record<string, string> = {
  name: '名称',
  enabled: '分类启用',
  published: '游戏上架',
  categoryId: '分类编号',
  dailyRent: '日租金',
  deposit: '押金',
  totalStock: '总库存',
  occupiedStock: '订单占用',
  from_status: '原订单状态',
  to_status: '新订单状态',
  reason: '原因',
  paymentAmount: '模拟支付金额',
  paymentResult: '支付结果',
  refundAmount: '模拟退款金额',
  refundResult: '退款结果',
  inventoryChanges: '库存占用变化',
  attempt_id: '邮件请求编号',
  failed_attempt_id: '原失败请求编号',
  started_at: '请求开始',
  ended_at: '请求结束',
  verification: '核实原请求',
  mail_state: '邮件状态',
  http_status: '邮件服务响应状态',
  errorCode: '错误码',
}
function detailValue(key: string, value: unknown): string {
  if (value === null) return '—'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (key === 'inventoryChanges' && Array.isArray(value))
    return value
      .map((item) => `游戏 ${item.gameId}：占用 ${item.delta > 0 ? '+' : ''}${item.delta}`)
      .join('；')
  if (typeof value === 'string') {
    if (['dailyRent', 'deposit', 'paymentAmount', 'refundAmount'].includes(key)) return formatMoney(value)
    if (['started_at', 'ended_at'].includes(key)) return date(value)
    const labelGroups: Record<string, Record<string, string>> = {
      from_status: orderStatusLabels,
      to_status: orderStatusLabels,
      mail_state: emailStatusLabels,
      paymentResult: paymentResultLabels,
      refundResult: refundResultLabels,
    }
    if (labelGroups[key]) return labelGroups[key][value] ?? value
    return value
  }
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}
onMounted(() => load())
</script>
<template>
  <section class="admin-panel admin-logs" :aria-busy="busy">
    <div v-show="!detailOpen">
      <div class="section-heading">
        <div>
          <h2>操作日志</h2>
        </div>
      </div>
      <p class="section-hint">按记录编号从新到旧排列 · 仅供查询</p>
      <ElForm
        ref="form"
        :model="filters"
        :rules="rules"
        label-position="top"
        :disabled="busy"
        class="admin-filters"
        @submit.prevent="search"
      >
        <ElFormItem label="操作"
          ><ElSelect v-model="filters.action" clearable :empty-values="[null, undefined]" aria-label="操作类型"
            ><ElOption label="业务操作（不含浏览）" value="" /><ElOption
              v-for="(label, value) in operationActionLabels"
              :key="value"
              :value="value"
              :label="label" /></ElSelect
        ></ElFormItem>
        <ElFormItem label="对象"
          ><ElSelect
            v-model="filters.entityType"
            clearable
            :empty-values="[null, undefined]"
            aria-label="对象类型"
            ><ElOption label="全部对象" value="" /><ElOption
              v-for="(label, value) in entityTypeLabels"
              :key="value"
              :value="value"
              :label="label" /></ElSelect
        ></ElFormItem>
        <ElFormItem label="对象编号" prop="entityId"
          ><ElInput
            v-model.trim="filters.entityId"
            placeholder="输入对象编号"
            inputmode="numeric"
            clearable
            class="entity-id-input"
        /></ElFormItem>
        <ElFormItem label="结果"
          ><ElSelect v-model="filters.result" clearable :empty-values="[null, undefined]" aria-label="操作结果"
            ><ElOption label="全部结果" value="" /><ElOption
              v-for="(label, value) in operationResultLabels"
              :key="value"
              :value="value"
              :label="label" /></ElSelect
        ></ElFormItem>
        <ElFormItem
          ><ElButton type="primary" native-type="submit" :loading="busy">查询日志</ElButton
          ><ElButton @click="resetFilters">重置</ElButton></ElFormItem
        >
      </ElForm>
      <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <ElTable :data="items" row-key="id" :empty-text="busy ? '正在读取日志…' : '没有符合条件的操作记录'">
        <ElTableColumn label="操作 / 编号" min-width="155"
          ><template #default="{ row }"
            >{{ operationActionLabels[row.action as keyof typeof operationActionLabels] }}
            <div class="table-meta">{{ row.id }}</div></template
          ></ElTableColumn
        >
        <ElTableColumn label="对象" min-width="150"
          ><template #default="{ row }"
            >{{ entityTypeLabels[row.entityType as keyof typeof entityTypeLabels] }} ·
            {{ row.entityId ?? '—' }}</template
          ></ElTableColumn
        >
        <ElTableColumn label="操作者" min-width="145"
          ><template #default="{ row }"
            >{{ actorKindLabels[row.actorKind as keyof typeof actorKindLabels]
            }}<template v-if="row.actorId"> · {{ row.actorId }}</template></template
          ></ElTableColumn
        >
        <ElTableColumn label="结果" width="95"
          ><template #default="{ row }"
            ><ElTag :type="row.result === OperationResult.SUCCESS ? 'success' : 'danger'">{{
              operationResultLabels[row.result as OperationResult]
            }}</ElTag></template
          ></ElTableColumn
        >
        <ElTableColumn label="发生时间" min-width="180"
          ><template #default="{ row }">{{ date(row.occurredAt) }}</template></ElTableColumn
        >
        <ElTableColumn label="详情" width="120" fixed="right"
          ><template #default="{ row }"
            ><ElButton text type="primary" @click="showDetail(row as OperationLog)">查看详情</ElButton></template
          ></ElTableColumn
        >
      </ElTable>
      <ElPagination
        :current-page="page"
        :page-size="10"
        :total="total"
        :disabled="busy"
        :pager-count="5"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>
    <InPagePanel :return-focus="panelTrigger" v-if="detailOpen" title="操作记录详情" back-label="返回操作记录" @back="detailOpen = false">
      <ElDescriptions v-if="selected" :column="1" border class="log-facts">
        <ElDescriptionsItem label="记录编号">{{ selected.id }}</ElDescriptionsItem>
        <ElDescriptionsItem label="操作">{{ operationActionLabels[selected.action] }}</ElDescriptionsItem>
        <ElDescriptionsItem label="对象"
          >{{ entityTypeLabels[selected.entityType] }} · {{ selected.entityId ?? '—' }}</ElDescriptionsItem
        >
        <ElDescriptionsItem label="操作者"
          >{{ actorKindLabels[selected.actorKind] }} · {{ selected.actorId ?? '—' }}</ElDescriptionsItem
        >
        <ElDescriptionsItem label="来源">{{ operationSourceLabels[selected.source] }}</ElDescriptionsItem>
        <ElDescriptionsItem label="结果">{{ operationResultLabels[selected.result] }}</ElDescriptionsItem>
        <ElDescriptionsItem label="发生时间">{{ date(selected.occurredAt) }}</ElDescriptionsItem>
        <ElDescriptionsItem label="记录时间">{{ date(selected.recordedAt) }}</ElDescriptionsItem>
        <ElDescriptionsItem
          v-for="(value, key) in selected.detail"
          :key="key"
          :label="detailLabels[key] ?? key"
          >{{ detailValue(key, value) }}</ElDescriptionsItem
        >
      </ElDescriptions>
    </InPagePanel>
  </section>
</template>
<style scoped>
.entity-id-input {
  width: 100%;
}
.admin-logs .admin-filters { display: grid; grid-template-columns: repeat(4, minmax(120px, 1fr)) auto; align-items: end; gap: 16px; }
.admin-logs .admin-filters :deep(.el-select) { width: 100%; }
.admin-logs .admin-filters :deep(.el-form-item__content) { gap: 8px; }
@media (max-width: 1200px) { .admin-logs .admin-filters { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 600px) {
  .admin-logs .admin-filters { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .admin-logs .admin-filters :deep(.el-form-item:last-child) { grid-column: 1 / -1; }
}
.log-facts :deep(.el-descriptions__content) {
  overflow-wrap: anywhere;
}
</style>
