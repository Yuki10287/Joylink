<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElAlert, ElButton, ElEmpty, ElSkeleton, ElTable, ElTableColumn } from 'element-plus'
import { fetchStatistics } from '../../api/admin-operations'
import type { OrderStatistics } from '../../domain/operations'
import { useSessionScope } from '../../shared/sessionScope'
import { errorMessage } from '../../shared/errors'
import { isCancelled } from '../../api/http'
import { formatMoney } from '../../shared/format'

const data = ref<OrderStatistics | null>(null),
  busy = ref(false),
  error = ref('')
const scope = useSessionScope(() => {
  data.value = null
  busy.value = false
  error.value = ''
})
async function load() {
  if (busy.value) return
  const request = scope.request()
  busy.value = true
  error.value = ''
  data.value = null
  try {
    const result = await fetchStatistics(request.signal)
    if (request.valid()) data.value = result
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) busy.value = false
  }
}
onMounted(load)
</script>
<template>
  <section class="admin-panel admin-statistics" :aria-busy="busy">
    <div class="section-heading">
      <div>
        <h2>运营统计</h2>
      </div>
      <ElButton :loading="busy" @click="load">刷新统计</ElButton>
    </div>
    <p class="section-hint">全部历史订单 · 按当前订单状态统计</p>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <ElSkeleton v-if="busy" :rows="5" animated />
    <template v-else-if="data">
      <div class="stat-grid">
        <article class="stat-card">
          <h3>订单总数</h3>
          <strong>{{ data.orderCount }}</strong>
          <p>包含待支付、已取消、履约中和已完成订单。</p>
        </article>
        <article class="stat-card">
          <h3>模拟租金收入</h3>
          <strong>{{ formatMoney(data.simulatedRentIncome) }}</strong>
          <p>已支付且未取消订单的原租金之和，不含押金。</p>
        </article>
      </div>
      <h3>各游戏租赁次数</h3>
      <p class="section-hint">
        已支付且未取消的订单，每单每款计 1 次；完成归还后仍保留。未列出的游戏为 0 次。
      </p>
      <ElTable :data="data.games" row-key="gameId" empty-text="尚无计入统计的游戏租赁记录">
        <ElTableColumn prop="gameName" label="游戏" min-width="220" />
        <ElTableColumn prop="rentalCount" label="租赁次数" width="160" sortable />
      </ElTable>
    </template>
    <ElEmpty v-else-if="!error" description="暂无统计数据" />
  </section>
</template>
<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0;
  margin: 28px 0 40px;
  border-top: 1px solid var(--jl-border);
  border-bottom: 1px solid var(--jl-border);
}
.stat-card {
  padding: 28px 32px 28px 0;
}
.stat-card + .stat-card { padding-left: 32px; border-left: 1px solid var(--jl-border); }
.stat-card h3 {
  font-size: 14px;
  margin: 0 0 18px;
}
.stat-card strong {
  font-size: 32px;
  color: var(--jl-ink);
  font-variant-numeric: tabular-nums;
}
.stat-card p {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.7;
  margin-bottom: 0;
}
@media (max-width: 600px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
  .stat-card + .stat-card { border-left: 0; border-top: 1px solid var(--jl-border); padding: 24px 0; }
}
</style>
