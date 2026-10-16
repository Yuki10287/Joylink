<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElDialog,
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
import { isCancelled } from '../../api/http'
import { formatMoney } from '../../shared/format'

const items = ref<AdminGame[]>([]),
  categories = ref<Category[]>([])
const page = ref(1),
  total = ref(0),
  keyword = ref(''),
  loading = ref(false)
const error = ref(''),
  notice = ref(''),
  dialogOpen = ref(false),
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
    playerCounts: [] as number[],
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
  dialogOpen.value = false
  error.value = ''
  notice.value = ''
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
  playerCounts: [
    { required: true, type: 'array', min: 1, message: '至少选择一种游玩人数', trigger: 'change' },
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
  editingId.value = game?.id ?? null
  Object.assign(
    draft,
    game ? { ...game, languages: [...game.languages], playerCounts: [...game.playerCounts] } : emptyForm(),
  )
  error.value = ''
  notice.value = ''
  dialogOpen.value = true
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
      playerCounts: draft.playerCounts,
      dailyRent: draft.dailyRent,
      deposit: draft.deposit,
      published: draft.published,
      ...(!editingId.value ? { totalStock: draft.totalStock } : {}),
    }
    await saveGame(editingId.value, input, request.signal)
    if (request.valid()) {
      dialogOpen.value = false
      notice.value = '游戏资料已保存。'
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
      notice.value = '总库存已更新。'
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
  <section class="admin-catalog">
    <div class="section-heading">
      <div>
        <p class="eyebrow">CATALOG</p>
        <h2>目录与库存</h2>
      </div>
      <ElButton type="primary" @click="edit()">新增游戏</ElButton>
    </div>
    <ElForm inline @submit.prevent="changePage(1)"
      ><ElFormItem><ElInput v-model="keyword" placeholder="按游戏名称查询" clearable /></ElFormItem
      ><ElButton native-type="submit" :loading="loading">查询</ElButton></ElForm
    >
    <ElAlert v-if="error && !dialogOpen" :title="error" type="error" :closable="false" show-icon />
    <ElAlert v-if="notice" :title="notice" type="success" :closable="false" show-icon />
    <p class="section-hint">编辑资料可设置上下架；总库存单独调整，游戏仅支持下架，不提供删除。</p>
    <ElTable :data="items" row-key="id" :empty-text="loading ? '正在读取游戏…' : '没有符合条件的游戏'">
      <ElTableColumn label="封面" width="110"
        ><template #default="{ row }"
          ><GameCover class="table-cover" :src="row.coverUrl" :name="row.name" /></template
      ></ElTableColumn>
      <ElTableColumn prop="name" label="游戏" min-width="180" /><ElTableColumn
        prop="categoryName"
        label="分类"
        min-width="130"
      />
      <ElTableColumn label="日租 / 押金" min-width="140"
        ><template #default="{ row }"
          >{{ formatMoney(row.dailyRent) }} / {{ formatMoney(row.deposit) }}</template
        ></ElTableColumn
      >
      <ElTableColumn label="可租 / 占用 / 总量" width="155"
        ><template #default="{ row }"
          >{{ row.availableStock }} / {{ row.occupiedStock }} / {{ row.totalStock }}</template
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
    <ElDialog
      v-model="dialogOpen"
      :title="editingId ? '编辑游戏资料' : '新增游戏'"
      width="700px"
      destroy-on-close
      :close-on-click-modal="false"
      :close-on-press-escape="!uploading && !saving"
      :show-close="!uploading && !saving"
    >
      <ElForm
        ref="form"
        :model="draft"
        :rules="rules"
        label-position="top"
        :disabled="saving"
        @submit.prevent="save"
      >
        <ElFormItem label="游戏名称" prop="name"><ElInput v-model="draft.name" /></ElFormItem>
        <ElFormItem label="分类" prop="categoryId"
          ><ElSelect v-model="draft.categoryId" filterable
            ><ElOption
              v-for="category in categories"
              :key="category.id"
              :value="category.id"
              :label="category.name + (category.enabled ? '' : '（已停用）')" /></ElSelect
        ></ElFormItem>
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
        <div class="game-form-grid">
          <ElFormItem label="支持语言" prop="languages"
            ><ElSelect v-model="draft.languages" multiple filterable allow-create default-first-option
              ><ElOption label="简体中文" value="zh-CN" /><ElOption label="英语" value="en-US" /><ElOption
                label="日语"
                value="ja-JP" /></ElSelect
          ></ElFormItem>
          <ElFormItem label="游玩人数" prop="playerCounts"
            ><ElSelect v-model="draft.playerCounts" multiple
              ><ElOption
                v-for="count in [
                  ...new Set([...Array.from({ length: 8 }, (_, i) => i + 1), ...draft.playerCounts]),
                ]"
                :key="count"
                :label="`${count} 人`"
                :value="count" /></ElSelect
          ></ElFormItem>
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
        <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <div class="editor-actions">
          <ElButton :disabled="saving || uploading" @click="dialogOpen = false">取消</ElButton
          ><ElButton type="primary" native-type="submit" :loading="saving" :disabled="uploading"
            >保存游戏</ElButton
          >
        </div>
      </ElForm>
    </ElDialog>
    <ElDialog
      v-model="stockOpen"
      title="调整总库存"
      width="460px"
      destroy-on-close
      :close-on-click-modal="false"
      :show-close="!stockSaving"
      :close-on-press-escape="!stockSaving"
    >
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
    </ElDialog>
  </section>
</template>

<style scoped>
.admin-catalog {
  padding: 28px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 12px;
  background: var(--el-fill-color-blank);
}
.table-cover {
  width: 80px;
  height: 64px;
  min-height: 0;
}
.cover-editor {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
  align-items: center;
}
.editor-cover {
  width: 180px;
  height: 120px;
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
  .admin-catalog {
    padding: 16px;
  }
  .game-form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
