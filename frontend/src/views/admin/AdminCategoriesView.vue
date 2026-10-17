<script setup lang="ts">
import InPagePanel from '../../components/InPagePanel.vue'
import { onMounted, reactive, ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElForm,
  ElFormItem,
  ElInput,
  ElPopconfirm,
  ElTable,
  ElTableColumn,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { deleteCategory, fetchAdminCategories, saveCategory } from '../../api/admin-catalog'
import type { Category, Id } from '../../domain/types'
import { useSessionScope } from '../../shared/sessionScope'
import { errorMessage } from '../../shared/errors'
import { isCancelled } from '../../api/http'

const panelTrigger = ref<HTMLElement | null>(null)
const items = ref<Category[]>([])
const busy = ref(false),
  error = ref(''),
  notice = ref(''),
  editorOpen = ref(false)
const editingId = ref<Id | null>(null),
  form = ref<FormInstance>()
const draft = reactive({ name: '', enabled: true })
const rules: FormRules = {
  name: [{ required: true, whitespace: true, message: '请填写分类名称', trigger: 'blur' }],
}
const scope = useSessionScope(() => {
  items.value = []
  editorOpen.value = false
  busy.value = false
  error.value = ''
  notice.value = ''
})
async function perform(task: (signal: AbortSignal) => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  const request = scope.request()
  try {
    await task(request.signal)
    const list = await fetchAdminCategories(request.signal)
    if (request.valid()) items.value = list
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) busy.value = false
  }
}
function load() {
  return perform(async () => {})
}
function edit(category?: Category) {
  panelTrigger.value = document.activeElement as HTMLElement | null
  editingId.value = category?.id ?? null
  Object.assign(
    draft,
    category ? { name: category.name, enabled: category.enabled } : { name: '', enabled: true },
  )
  error.value = ''
  notice.value = ''
  editorOpen.value = true
}
async function save() {
  if (!(await form.value?.validate().catch(() => false))) return
  await perform(async (signal) => {
    await saveCategory(editingId.value, { name: draft.name.trim(), enabled: draft.enabled }, signal)
    if (signal.aborted) return
    editorOpen.value = false
    notice.value = '分类已保存。'
  })
}
function remove(category: Category) {
  return perform(async (signal) => {
    await deleteCategory(category.id, signal)
    if (!signal.aborted) notice.value = `分类“${category.name}”已删除。`
  })
}
onMounted(load)
</script>
<template>
  <section class="admin-panel admin-categories" :aria-busy="busy">
    <div v-show="!editorOpen">
      <div class="section-heading">
        <div>
          <h2>游戏分类</h2>
        </div>
        <ElButton type="primary" :disabled="busy" @click="edit()">新增分类</ElButton>
      </div>
      <p class="section-hint">
        停用分类后，其中游戏不能新加入租赁车或建单，已有订单继续履约。只有空分类可以删除。
      </p>
      <ElAlert v-if="error && !editorOpen" :title="error" type="error" :closable="false" show-icon />
      <ElAlert v-if="notice" :title="notice" type="success" :closable="false" show-icon />
      <ElButton :loading="busy" class="refresh-categories" @click="load">刷新分类</ElButton>
      <ElTable :data="items" row-key="id" :empty-text="busy ? '正在读取分类…' : '暂无分类'">
        <ElTableColumn prop="name" label="分类名称" min-width="170" />
        <ElTableColumn label="状态" width="100"
          ><template #default="{ row }"
            ><ElTag :type="row.enabled ? 'success' : 'info'">{{
              row.enabled ? '启用' : '停用'
            }}</ElTag></template
          ></ElTableColumn
        >
        <ElTableColumn label="操作" width="190"
          ><template #default="{ row }">
            <ElButton text type="primary" :disabled="busy" @click="edit(row as Category)">编辑分类</ElButton>
            <ElPopconfirm
              title="确认删除这个空分类？分类中有游戏时将拒绝删除。"
              :width="280"
              confirm-button-text="删除分类"
              cancel-button-text="取消"
              @confirm="remove(row as Category)"
              ><template #reference
                ><ElButton text type="danger" :disabled="busy">删除</ElButton></template
              ></ElPopconfirm
            >
          </template></ElTableColumn
        >
      </ElTable>
    </div>
    <InPagePanel :return-focus="panelTrigger" v-if="editorOpen" :title="editingId ? '编辑分类' : '新增分类'"
      back-label="返回分类列表" :busy="busy" @back="editorOpen = false">
      <ElForm
        ref="form"
        :model="draft"
        :rules="rules"
        label-position="top"
        :disabled="busy"
        @submit.prevent="save"
      >
        <ElFormItem label="分类名称" prop="name"><ElInput v-model="draft.name" /></ElFormItem>
        <ElFormItem><ElCheckbox v-model="draft.enabled">启用分类</ElCheckbox></ElFormItem>
        <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <div class="editor-actions">
          <ElButton :disabled="busy" @click="editorOpen = false">取消</ElButton
          ><ElButton type="primary" native-type="submit" :loading="busy">保存分类</ElButton>
        </div>
      </ElForm>
    </InPagePanel>
  </section>
</template>
<style scoped>
.refresh-categories {
  margin: 12px 0;
}
.editor-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 20px;
}
</style>
