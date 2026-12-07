<script setup lang="ts">
import { computed, onActivated, onDeactivated, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElInput, ElPagination } from 'element-plus'
import { fetchCustomers } from '../../api/admin-customers'
import { isCancelled } from '../../api/http'
import type { User } from '../../domain/types'
import { SiteView } from '../../domain/enums'
import { errorMessage } from '../../shared/errors'
import { formatOrderDate } from '../../shared/format'
import './admin-customers.css'

const route = useRoute(), router = useRouter()
const active = ref(false), reload = ref(0), busy = ref(false), error = ref('')
const customers = ref<User[]>([]), total = ref(0), search = ref('')
const keyword = computed(() => typeof route.query.q === 'string' ? route.query.q : '')
const page = computed(() => Math.max(1, Number(route.query.page) || 1))
onActivated(() => { active.value = true; reload.value++ })
onDeactivated(() => { active.value = false })
watch([active, keyword, page, reload], async ([isActive], _, onCleanup) => {
  if (!isActive || route.name !== SiteView.ADMIN_CUSTOMERS) return
  const request = new AbortController()
  onCleanup(() => request.abort())
  search.value = keyword.value
  busy.value = true; error.value = ''
  try {
    const result = await fetchCustomers(keyword.value, page.value, request.signal)
    if (request.signal.aborted) return
    customers.value = result.list; total.value = result.total
  } catch (cause) {
    if (!request.signal.aborted && !isCancelled(cause)) { customers.value = []; total.value = 0; error.value = errorMessage(cause) }
  } finally { if (!request.signal.aborted) busy.value = false }
})
function findCustomers(targetPage = 1, reset = false) {
  const q = reset ? '' : search.value.trim()
  if (q === keyword.value && targetPage === page.value) { reload.value++; return }
  void router.replace({ query: { ...(q ? { q } : {}), ...(targetPage > 1 ? { page: String(targetPage) } : {}) } })
}
</script>

<template>
  <section class="customer-workspace" :aria-busy="busy" aria-labelledby="customers-title">
    <header class="customer-heading">
      <div><h1 id="customers-title">客户管理</h1><p>查找客户，查看租赁与浏览记录。</p></div>
      <ElButton :loading="busy" @click="reload++">刷新客户</ElButton>
    </header>
    <form class="customer-search" @submit.prevent="findCustomers()">
      <div><label for="customer-search">搜索客户</label><ElInput id="customer-search" v-model="search" type="search" maxlength="100" clearable placeholder="昵称、用户名或邮箱" /></div>
      <ElButton type="primary" native-type="submit" :disabled="busy">搜索</ElButton>
      <ElButton v-if="keyword" :disabled="busy" @click="findCustomers(1, true)">清除筛选</ElButton>
    </form>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <p class="customer-list-summary" aria-live="polite">{{ keyword ? '搜索结果' : '全部客户' }} · {{ total }} 位<span>按注册时间倒序</span></p>
    <div class="customer-columns" aria-hidden="true"><span>客户</span><span>邮箱</span><span>注册时间</span><span></span></div>
    <ul class="customer-list" aria-label="客户列表">
      <li v-for="customer in customers" :key="customer.id">
        <RouterLink class="customer-row" :to="{ name: SiteView.ADMIN_CUSTOMER, params: { customerId: customer.id } }">
          <span class="customer-identity"><span class="customer-avatar" aria-hidden="true">{{ customer.nickname.slice(0, 1) }}</span><span><strong>{{ customer.nickname }}</strong><small>@{{ customer.username }}</small></span></span>
          <span class="customer-email">{{ customer.email }}</span>
          <span class="customer-created">{{ formatOrderDate(customer.createdAt) }}</span>
          <span class="customer-row-action">查看<span aria-hidden="true"> →</span></span>
        </RouterLink>
      </li>
    </ul>
    <div v-if="!customers.length && !error" class="customer-empty" role="status">
      <h2>{{ busy ? '正在读取客户…' : keyword ? '没有找到匹配的客户' : '还没有顾客注册' }}</h2>
      <p v-if="!busy">{{ keyword ? '可以换一个昵称、用户名或邮箱再试。' : '顾客完成注册后，会出现在这里。' }}</p>
    </div>
    <ElPagination v-if="total" class="admin-pagination" :current-page="page" :total="total" :page-size="10" :pager-count="5"
      :disabled="busy" layout="total, prev, pager, next" @current-change="findCustomers" />
  </section>
</template>
