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
  ElInputNumber,
  ElOption,
  ElPagination,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  ElUpload,
  type FormInstance,
  type FormRules,
  type UploadRequestOptions,
} from 'element-plus'
import 'element-plus/es/components/upload/style/css'
import {
  fetchAdminCategories,
  fetchAdminGames,
  saveGame,
  updateGameStock,
  uploadCover,
  type AdminGame,
} from '../../api/admin-catalog'
import type { Category, Id } from '../../domain/types'
import GameCover from '../../components/GameCover.vue'
import { useSessionScope } from '../../shared/sessionScope'
import { errorMessage } from '../../shared/errors'
import { showMessage } from '../../shared/message'
import { isCancelled } from '../../api/http'
import { formatMoney } from '../../shared/format'

const panelTrigger = ref<HTMLElement | null>(null)
const items = ref<AdminGame[]>([]),
  categories = ref<Category[]>([])
const page = ref(1),
  total = ref(0),
  keyword = ref(''),
  loading = ref(false)
const error = ref(''),
  editorOpen = ref(false),
  editingId = ref<Id | null>(null)
const saving = ref(false),
  uploading = ref(false),
  form = ref<FormInstance>()
function emptyForm() {
  return {
    categoryId: '',
    name: '',
    coverUrl: '',
    description: '',
    languages: [] as string[],
    minPlayers: 1,
    maxPlayers: 1,
    dailyRent: '0.00',
    deposit: '0.00',
    published: false,
    totalStock: 0,
  }
}
const draft = reactive(emptyForm())
const stockGame = ref<AdminGame | null>(null),
  stockOpen = ref(false),
  stockSaving = ref(false),
  stockError = ref('')
const totalStock = ref<number | null>(0)
const scope = useSessionScope(() => {
  items.value = []
  categories.value = []
  editorOpen.value = false
  error.value = ''
  Object.assign(draft, emptyForm())
  stockGame.value = null
  stockOpen.value = false
  stockSaving.value = false
  stockError.value = ''
})
let listRequest: ReturnType<typeof scope.request> | undefined
const rules: FormRules = {
  name: [{ required: true, whitespace: true, message: '请填写游戏名称', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  coverUrl: [{ required: true, message: '请上传游戏封面', trigger: 'change' }],
  description: [
    {
      required: true,
      whitespace: true,
      min: 1,
      max: 2000,
      message: '请填写 1～2000 字的游戏简介',
      trigger: 'blur',
    },
  ],
  languages: [{ required: true, type: 'array', min: 1, message: '至少选择一种语言', trigger: 'change' }],
  minPlayers: [{ required: true, type: 'integer', min: 1, message: '请填写正整数人数', trigger: 'change' }],
  maxPlayers: [
    { required: true, type: 'integer', min: 1, message: '请填写正整数人数', trigger: 'change' },
    { validator: (_rule, value, callback) => callback(value < draft.minPlayers ? new Error('最多人数不能小于最少人数') : undefined), trigger: 'change' },
  ],
  dailyRent: [
    {
      required: true,
      pattern: /^\d{1,10}(\.\d{1,2})?$/,
      message: '请填写非负金额，最多两位小数',
      trigger: 'blur',
    },
  ],
  deposit: [
    {
      required: true,
      pattern: /^\d{1,10}(\.\d{1,2})?$/,
      message: '请填写非负金额，最多两位小数',
      trigger: 'blur',
    },
  ],
}
async function load() {
  listRequest?.abort()
  const request = scope.request()
  listRequest = request
  loading.value = true
  error.value = ''
  try {
    const [games, options] = await Promise.all([
      fetchAdminGames(page.value, keyword.value.trim(), request.signal),
      fetchAdminCategories(request.signal),
    ])
    if (request.valid()) {
      items.value = games.list
      total.value = games.total
      categories.value = options
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid() && request === listRequest) loading.value = false
  }
}
function edit(game?: AdminGame) {
  panelTrigger.value = document.activeElement as HTMLElement | null
  editingId.value = game?.id ?? null
  Object.assign(
    draft,
    game ? { ...game, languages: [...game.languages] } : emptyForm(),
  )
  error.value = ''
  editorOpen.value = true
}
async function upload(options: UploadRequestOptions) {
  if (uploading.value) return
  uploading.value = true
  error.value = ''
  const request = scope.request()
  try {
    const result = await uploadCover(options.file, request.signal)
    if (request.valid()) {
      draft.coverUrl = result.coverUrl
      form.value?.clearValidate('coverUrl')
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) uploading.value = false
  }
}
async function save() {
  if (saving.value || uploading.value || !(await form.value?.validate().catch(() => false))) return
  const request = scope.request()
  saving.value = true
  error.value = ''
  try {
    const input = {
      categoryId: draft.categoryId,
      name: draft.name.trim(),
      coverUrl: draft.coverUrl,
      description: draft.description.trim(),
      languages: draft.languages,
      minPlayers: draft.minPlayers,
      maxPlayers: draft.maxPlayers,
      dailyRent: draft.dailyRent,
      deposit: draft.deposit,
      published: draft.published,
      ...(!editingId.value ? { totalStock: draft.totalStock } : {}),
    }
    await saveGame(editingId.value, input, request.signal)
    if (request.valid()) {
      editorOpen.value = false
      showMessage('游戏资料已保存。')
      await load()
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) saving.value = false
  }
}
function changePage(value: number) {
  page.value = value
  void load()
}
function editStock(game: AdminGame) {
  panelTrigger.value = document.activeElement as HTMLElement | null
  stockGame.value = game
  totalStock.value = game.totalStock
  stockError.value = ''
  stockOpen.value = true
}
async function saveStock() {
  if (stockSaving.value || !stockGame.value) return
  if (
    totalStock.value === null ||
    !Number.isInteger(totalStock.value) ||
    totalStock.value < stockGame.value.occupiedStock
  ) {
    stockError.value = '总库存须为整数，且不能低于当前订单占用量。'
    return
  }
  const request = scope.request()
  stockSaving.value = true
  stockError.value = ''
  try {
    await updateGameStock(stockGame.value.id, totalStock.value, request.signal)
    if (request.valid()) {
      stockOpen.value = false
      showMessage('总库存已更新。')
      await load()
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) stockError.value = errorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) stockSaving.value = false
  }
}
onMounted(load)
</script>

<template>
  <section class="admin-panel admin-catalog">
    <div v-show="!editorOpen && !stockOpen">
      <div class="section-heading">
        <div>
          <h2>目录与库存</h2>
        </div>
        <ElButton type="primary" @click="edit()">新增游戏</ElButton>
      </div>
      <ElForm inline class="catalog-toolbar" @submit.prevent="changePage(1)"
        ><ElFormItem><ElInput v-model="keyword" aria-label="游戏名称" placeholder="按游戏名称查询" clearable /></ElFormItem
        ><ElButton native-type="submit" :loading="loading">查询</ElButton></ElForm
      >
      <ElAlert v-if="error && !editorOpen" :title="error" type="error" :closable="false" show-icon />
      <ElTable :data="items" row-key="id" :empty-text="loading ? '正在读取游戏…' : '没有符合条件的游戏'">
        <ElTableColumn label="游戏" min-width="250"
          ><template #default="{ row }"
            ><div class="catalog-game-cell"><GameCover class="table-cover" :src="row.coverUrl" :name="row.name" /><div><strong>{{ row.name }}</strong><span>{{ row.categoryName }}</span></div></div></template
        ></ElTableColumn>
        <ElTableColumn label="日租 / 押金" min-width="140"
          ><template #default="{ row }"
            >{{ formatMoney(row.dailyRent) }} / 天<div class="table-meta">押金 {{ formatMoney(row.deposit) }}</div></template
          ></ElTableColumn
        >
        <ElTableColumn label="库存" min-width="155"
          ><template #default="{ row }"
            ><strong :class="{ 'stock-unavailable': row.availableStock === 0 }">可租 {{ row.availableStock }} 张</strong><div class="table-meta">占用 {{ row.occupiedStock }} / 总量 {{ row.totalStock }}</div></template
          ></ElTableColumn
        >
        <ElTableColumn label="状态" width="85"
          ><template #default="{ row }"
            ><ElTag :type="row.published ? 'success' : 'info'">{{
              row.published ? '在架' : '下架'
            }}</ElTag></template
          ></ElTableColumn
        >
        <ElTableColumn label="操作" width="190" fixed="right"
          ><template #default="{ row }"
            ><ElButton text type="primary" @click="edit(row as AdminGame)">编辑资料</ElButton
            ><ElButton text type="primary" @click="editStock(row as AdminGame)">调整库存</ElButton></template
          ></ElTableColumn
        >
      </ElTable>
      <ElPagination
        :current-page="page"
        :page-size="10"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="changePage"
      />
    </div>
    <InPagePanel :return-focus="panelTrigger" v-if="editorOpen" :title="editingId ? '编辑游戏资料' : '新增游戏'"
      back-label="返回卡带列表" :busy="saving || uploading" @back="editorOpen = false">
      <ElForm
        ref="form"
        :model="draft"
        :rules="rules"
        label-position="top"
        :disabled="saving"
        @submit.prevent="save"
      >
        <div class="game-form-grid">
        <ElFormItem label="游戏名称" prop="name"><ElInput v-model="draft.name" /></ElFormItem>
        <ElFormItem label="分类" prop="categoryId"
          ><ElSelect v-model="draft.categoryId" filterable
            ><ElOption
              v-for="category in categories"
              :key="category.id"
              :value="category.id"
              :label="category.name + (category.enabled ? '' : '（已停用）')" /></ElSelect
        ></ElFormItem>
        </div>
        <ElFormItem label="游戏封面" prop="coverUrl"
          ><div class="cover-editor">
            <GameCover class="editor-cover" :src="draft.coverUrl" :name="draft.name" /><ElUpload
              accept="image/png,image/jpeg"
              :show-file-list="false"
              :http-request="upload"
              :disabled="saving || uploading"
              ><ElButton :loading="uploading">{{ draft.coverUrl ? '替换封面' : '上传封面' }}</ElButton
              ><template #tip
                ><p class="section-hint">JPG / PNG，最大 5 MiB，宽高各不超过 4096 像素</p></template
              ></ElUpload
            >
          </div></ElFormItem
        >
        <ElFormItem label="游戏简介" prop="description"
          ><ElInput v-model="draft.description" type="textarea" :rows="4" maxlength="2000" show-word-limit
        /></ElFormItem>
        <ElFormItem label="支持语言" prop="languages"
            ><ElSelect v-model="draft.languages" multiple filterable allow-create default-first-option
              ><ElOption label="简体中文" value="zh-CN" /><ElOption label="英语" value="en-US" /><ElOption
                label="日语"
                value="ja-JP" /></ElSelect
          ></ElFormItem>
        <div class="game-form-grid">
          <ElFormItem label="最少同机人数" prop="minPlayers">
            <ElInputNumber v-model="draft.minPlayers" :min="1" :max="2147483647" :precision="0" />
          </ElFormItem>
          <ElFormItem label="最多同机人数" prop="maxPlayers">
            <ElInputNumber v-model="draft.maxPlayers" :min="1" :max="2147483647" :precision="0" />
          </ElFormItem>
          <ElFormItem label="日租金（元）" prop="dailyRent"
            ><ElInput v-model="draft.dailyRent" inputmode="decimal"
          /></ElFormItem>
          <ElFormItem label="押金（元）" prop="deposit"
            ><ElInput v-model="draft.deposit" inputmode="decimal"
          /></ElFormItem>
          <ElFormItem v-if="!editingId" label="初始总库存"
            ><ElInputNumber v-model="draft.totalStock" :min="0" :max="2147483647" :precision="0"
          /></ElFormItem>
          <ElFormItem><ElCheckbox v-model="draft.published">上架游戏</ElCheckbox></ElFormItem>
        </div>
        <p class="section-hint">下架后停止新租赁，已有订单继续履约；总库存通过“调整库存”单独设置</p>
        <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <div class="editor-actions">
          <ElButton :disabled="saving || uploading" @click="editorOpen = false">取消</ElButton
          ><ElButton type="primary" native-type="submit" :loading="saving" :disabled="uploading"
            >保存游戏</ElButton
          >
        </div>
      </ElForm>
    </InPagePanel>
    <InPagePanel :return-focus="panelTrigger" v-if="stockOpen" title="调整总库存"
      back-label="返回卡带列表" :busy="stockSaving" @back="stockOpen = false">
      <ElForm v-if="stockGame" label-position="top" :disabled="stockSaving" @submit.prevent="saveStock">
        <p>{{ stockGame.name }}</p>
        <p>当前订单占用 {{ stockGame.occupiedStock }} 张；总库存不能低于占用量。</p>
        <ElFormItem label="新的总库存"
          ><ElInputNumber
            v-model="totalStock"
            :min="stockGame.occupiedStock"
            :max="2147483647"
            :precision="0"
        /></ElFormItem>
        <ElAlert v-if="stockError" :title="stockError" type="error" :closable="false" show-icon />
        <div class="editor-actions">
          <ElButton :disabled="stockSaving" @click="stockOpen = false">取消</ElButton
          ><ElButton type="primary" native-type="submit" :loading="stockSaving">保存库存</ElButton>
        </div>
      </ElForm>
    </InPagePanel>
  </section>
</template>

<style scoped>
.table-cover {
  width: 72px;
  height: 48px;
  min-height: 0;
  flex: none;
  border-radius: 6px;
}
.catalog-game-cell { display: flex; align-items: center; gap: 16px; }
.catalog-game-cell strong { display: block; font-weight: 600; line-height: 1.6; }
.catalog-game-cell span { display: block; color: var(--jl-muted); font-size: 13px; margin-top: 4px; }
.stock-unavailable { color: var(--el-color-danger); }
.catalog-toolbar :deep(.el-input) { width: min(360px, 100%); }
.catalog-toolbar :deep(.el-form-item:first-child) { flex: 0 1 360px; }
.cover-editor {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
  align-items: center;
}
.editor-cover {
  width: 200px;
  height: 134px;
  min-height: 0;
}
.table-cover :deep(img),
.editor-cover :deep(img) {
  min-height: 0;
}
.game-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}
.editor-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 20px;
}
@media (max-width: 600px) {
  .game-form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
