<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">SPU / SKU 商品維護</h1>
      <v-btn
        color="primary"
        prepend-icon="mdi-plus"
        @click="matrixDialogOpen = true"
      >
        新增
      </v-btn>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="6" md="4">
          <v-text-field
            v-model="keyword"
            label="款號 / 品名 / SKU"
            prepend-inner-icon="mdi-magnify"
            clearable
            @keyup.enter="triggerSearch"
            @click:clear="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="4" md="2">
          <v-select
            v-model="activeFilter"
            label="狀態"
            :items="ACTIVE_STATUS_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="auto" class="d-flex align-center ga-1">
          <v-btn color="primary" variant="tonal" prepend-icon="mdi-magnify" @click="triggerSearch">
            查詢
          </v-btn>
          <v-tooltip text="重設篩選" location="top">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-filter-off-outline"
                variant="text"
                color="secondary"
                size="small"
                @click="resetFilters"
              />
            </template>
          </v-tooltip>
        </v-col>
      </v-row>
    </v-card>

    <!-- SPU Data Table -->
    <v-card color="surface">
      <v-data-table-server
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        v-model:expanded="expanded"
        :headers="headers"
        :items="items"
        :items-length="totalElements"
        :loading="tableLoading"
        item-value="id"
        show-expand
        :items-per-page-options="[10, 20, 50, 100]"
        @update:options="onTableOptionsUpdate"
      >
        <template #item.imageUrl="{ item }">
          <div
            class="erp-border rounded d-flex align-center justify-center bg-grey-lighten-4 my-1 overflow-hidden"
            style="width: 40px; height: 40px;"
          >
            <v-img v-if="item.imageUrl" :src="item.imageUrl" width="40" height="40" cover>
              <template #error>
                <div class="d-flex align-center justify-center fill-height w-100">
                  <v-icon icon="mdi-image-outline" size="18" color="grey" />
                </div>
              </template>
            </v-img>
            <v-icon v-else icon="mdi-image-outline" size="18" color="grey" />
          </div>
        </template>

        <template #item.spuCode="{ item }">
          <span class="mono-code font-weight-bold text-secondary">{{ item.spuCode }}</span>
        </template>

        <template #item.skuCount="{ item }">
          <v-chip size="x-small" variant="tonal" color="primary" class="tabular-nums">
            {{ item.skus.length }} 個規格
          </v-chip>
        </template>

        <template #item.isActive="{ item }">
          <v-chip :color="getActiveStatusMeta(item.isActive).color" variant="tonal" size="x-small">
            {{ getActiveStatusMeta(item.isActive).label }}
          </v-chip>
        </template>

        <template #item.updatedAt="{ item }">
          <span class="tabular-nums text-caption text-medium-emphasis">
            {{ formatDateTime(item.updatedAt) }}
          </span>
        </template>

        <template #item.actions="{ item }">
          <div class="d-flex align-center ga-1 justify-end">
            <v-tooltip text="編輯" location="top">
              <template #activator="{ props: tooltipProps }">
                <v-btn
                  v-bind="tooltipProps"
                  icon="mdi-pencil-outline"
                  variant="text"
                  color="primary"
                  size="small"
                  @click="openEditSpuDialog(item)"
                />
              </template>
            </v-tooltip>
            <v-tooltip text="新增 SKU" location="top">
              <template #activator="{ props: tooltipProps }">
                <v-btn
                  v-bind="tooltipProps"
                  icon="mdi-plus-box-outline"
                  variant="text"
                  color="secondary"
                  size="small"
                  @click="openAddSkuDialog(item)"
                />
              </template>
            </v-tooltip>
          </div>
        </template>

        <!-- Expanded SKU Sub-table -->
        <template #expanded-row="{ columns, item }">
          <tr>
            <td :colspan="columns.length" class="bg-grey-lighten-5 pa-3">
              <div class="text-caption font-weight-bold text-secondary mb-2">
                款式 {{ item.spuCode }} — SKU 明細（{{ item.skus.length }} 筆）
              </div>
              <v-table density="compact" class="erp-border rounded bg-surface">
                <thead>
                  <tr>
                    <th style="width: 56px;">圖片</th>
                    <th>內部 SKU 編碼</th>
                    <th>顏色</th>
                    <th>尺碼</th>
                    <th class="text-right">預設售價</th>
                    <th style="width: 110px;">狀態</th>
                    <th style="width: 180px;" class="text-right">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="sku in item.skus" :key="sku.id">
                    <td class="py-1">
                      <div
                        class="erp-border rounded d-flex align-center justify-center bg-grey-lighten-4 overflow-hidden"
                        style="width: 36px; height: 36px;"
                      >
                        <v-img
                          v-if="sku.imageUrl || item.imageUrl"
                          :src="sku.imageUrl || item.imageUrl || ''"
                          width="36"
                          height="36"
                          cover
                        >
                          <template #error>
                            <div class="d-flex align-center justify-center fill-height w-100">
                              <v-icon icon="mdi-image-outline" size="16" color="grey" />
                            </div>
                          </template>
                        </v-img>
                        <v-icon v-else icon="mdi-image-outline" size="16" color="grey" />
                      </div>
                    </td>
                    <td class="mono-code font-weight-medium">{{ sku.internalSkuCode }}</td>
                    <td>{{ sku.color }}</td>
                    <td>{{ sku.size }}</td>
                    <td class="text-right tabular-nums">
                      {{ formatCurrency(sku.defaultRetailPrice) }}
                    </td>
                    <td>
                      <v-chip
                        :color="getActiveStatusMeta(sku.isActive).color"
                        variant="tonal"
                        size="x-small"
                      >
                        {{ getActiveStatusMeta(sku.isActive).label }}
                      </v-chip>
                    </td>
                    <td class="text-right">
                      <div class="d-flex align-center justify-end ga-1">
                        <v-tooltip text="編輯圖片" location="top">
                          <template #activator="{ props: tooltipProps }">
                            <v-btn
                              v-bind="tooltipProps"
                              icon="mdi-image-edit-outline"
                              variant="text"
                              color="primary"
                              size="small"
                              @click="openSkuImageDialog(sku, item.imageUrl)"
                            />
                          </template>
                        </v-tooltip>
                        <v-btn
                          variant="text"
                          :color="sku.isActive ? 'warning' : 'success'"
                          size="small"
                          :loading="statusAction.loading.value && togglingSkuId === sku.id"
                          :disabled="statusAction.loading.value"
                          @click="toggleSkuStatus(sku)"
                        >
                          {{ sku.isActive ? '停用' : '啟用' }}
                        </v-btn>
                      </div>
                    </td>
                  </tr>
                </tbody>
              </v-table>
            </td>
          </tr>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Dialog 1: Create SPU/SKU Matrix -->
    <v-dialog v-model="matrixDialogOpen" max-width="960" persistent scrollable>
      <v-card color="background">
        <v-card-title class="d-flex align-center justify-space-between bg-surface px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <span class="text-subtitle-1 font-weight-bold text-secondary">
            新增商品款式（SPU / SKU 矩陣建檔）
          </span>
          <v-tooltip text="關閉" location="bottom">
            <template #activator="{ props: tooltipProps }">
              <v-btn v-bind="tooltipProps" icon="mdi-close" variant="text" size="small" @click="matrixDialogOpen = false" />
            </template>
          </v-tooltip>
        </v-card-title>
        <v-card-text class="pa-4">
          <CatalogSpuSkuMatrixForm
            @created="handleSpuCreated"
            @cancel="matrixDialogOpen = false"
          />
        </v-card-text>
      </v-card>
    </v-dialog>

    <!-- Dialog 2: Edit SPU -->
    <v-dialog v-model="editSpuDialogOpen" max-width="640" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          編輯 SPU：{{ editingSpu?.spuCode }}
        </v-card-title>
        <v-form @submit.prevent="submitEditSpu">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12" md="8">
                <v-text-field
                  v-model="editName"
                  label="商品品名 *"
                  :error-messages="editErrors.name"
                />
              </v-col>
              <v-col cols="12" md="4">
                <v-text-field
                  v-model="editCategory"
                  label="分類"
                  :error-messages="editErrors.category"
                />
              </v-col>
              <v-col cols="12">
                <v-textarea
                  v-model="editDescription"
                  label="款式描述"
                  rows="2"
                  auto-grow
                  :error-messages="editErrors.description"
                />
              </v-col>
              <v-col cols="12">
                <CommonProductImageUploader
                  v-model="editImageUrl"
                  label="SPU 主圖（更新或清除）"
                />
              </v-col>
              <v-col cols="12">
                <v-switch v-model="editIsActive" label="啟用此款式" />
              </v-col>
            </v-row>
          </v-card-text>
          <v-card-actions class="px-4 pb-3 justify-end">
            <v-btn variant="outlined" color="secondary" :disabled="editSpuAction.loading.value" @click="editSpuDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="editSpuAction.loading.value"
              :disabled="editSpuAction.loading.value"
            >
              儲存
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Dialog 3: Add Single SKU to SPU -->
    <v-dialog v-model="addSkuDialogOpen" max-width="560" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          為 {{ addingSkuSpu?.spuCode }} 新增規格 SKU
        </v-card-title>
        <v-form @submit.prevent="submitAddSku">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12">
                <v-text-field
                  v-model="addSkuCode"
                  label="內部 SKU 編碼 *"
                  class="mono-code"
                  :error-messages="addSkuErrors.internalSkuCode"
                />
              </v-col>
              <v-col cols="6">
                <v-text-field
                  v-model="addSkuColor"
                  label="顏色 *"
                  :error-messages="addSkuErrors.color"
                />
              </v-col>
              <v-col cols="6">
                <v-text-field
                  v-model="addSkuSize"
                  label="尺碼 *"
                  :error-messages="addSkuErrors.size"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="addSkuPrice"
                  label="預設售價（NT$）"
                  type="number"
                  min="0"
                  step="1"
                  :error-messages="addSkuErrors.defaultRetailPrice"
                />
              </v-col>
              <v-col cols="12">
                <CommonProductImageUploader
                  v-model="addSkuImageUrl"
                  label="SKU 專屬圖片（選填，留空則沿用 SPU 主圖）"
                />
              </v-col>
            </v-row>
          </v-card-text>
          <v-card-actions class="px-4 pb-3 justify-end">
            <v-btn variant="outlined" color="secondary" :disabled="addSkuAction.loading.value" @click="addSkuDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="addSkuAction.loading.value"
              :disabled="addSkuAction.loading.value"
            >
              新增 SKU
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Dialog 4: Update / Clear Single SKU Image -->
    <v-dialog v-model="skuImageDialogOpen" max-width="520" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          設定 SKU 專屬圖片：{{ editingSkuImageTarget?.internalSkuCode }}
        </v-card-title>
        <v-card-text class="pa-4">
          <div v-if="editingSkuParentImage" class="text-caption text-medium-emphasis mb-3">
            清除後將自動沿用 SPU 主圖。
          </div>
          <CommonProductImageUploader
            v-model="skuImageDraft"
            label="上傳或清除 SKU 圖片"
            :preview-size="88"
          />
        </v-card-text>
        <v-card-actions class="px-4 pb-3 justify-end">
          <v-btn variant="outlined" color="secondary" :disabled="skuImageAction.loading.value" @click="skuImageDialogOpen = false">
            取消
          </v-btn>
          <v-btn
            color="primary"
            :loading="skuImageAction.loading.value"
            :disabled="skuImageAction.loading.value"
            @click="submitSkuImage"
          >
            儲存
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup lang="ts">
import { useForm } from 'vee-validate'
import { toTypedSchema } from '@vee-validate/zod'
import {
  ACTIVE_STATUS_FILTER_OPTIONS,
  getActiveStatusMeta,
  type ActiveStatusFilterValue,
} from '~/constants/options'
import { addSingleSkuSchema, spuEditSchema } from '~/schemas/catalog'
import type { PageResponse } from '~/types/api'
import type {
  AddSkusToSpuRequest,
  SkuResponse,
  SpuResponse,
  UpdateSkuImageRequest,
  UpdateSpuRequest,
  UpdateStatusRequest,
} from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'
import { formatCurrency, formatDateTime } from '~/utils/formatters'

const headers = [
  { title: '主圖', key: 'imageUrl', sortable: false, width: 64 },
  { title: 'SPU 款號', key: 'spuCode', sortable: false },
  { title: '品名', key: 'name', sortable: false },
  { title: '分類', key: 'category', sortable: false },
  { title: '規格數', key: 'skuCount', sortable: false },
  { title: '狀態', key: 'isActive', sortable: false, width: 80 },
  { title: '更新時間', key: 'updatedAt', sortable: false, width: 150 },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 96 },
]

const keyword = ref<string | null>('')
const activeFilter = ref<ActiveStatusFilterValue>(null)
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SpuResponse[]>([])
const expanded = ref<string[]>([])
const tableLoading = ref(false)

const matrixDialogOpen = ref(false)
const editSpuDialogOpen = ref(false)
const editingSpu = ref<SpuResponse | null>(null)
const addSkuDialogOpen = ref(false)
const addingSkuSpu = ref<SpuResponse | null>(null)
const skuImageDialogOpen = ref(false)
const editingSkuImageTarget = ref<SkuResponse | null>(null)
const editingSkuParentImage = ref<string | null>(null)
const skuImageDraft = ref<string | null>(null)
const togglingSkuId = ref<number | null>(null)

const editSpuAction = useAsyncAction()
const addSkuAction = useAsyncAction()
const skuImageAction = useAsyncAction()
const statusAction = useAsyncAction()
const uiStore = useUiStore()

async function fetchSpus() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<SpuResponse>>('/api/v1/spus', {
      query: {
        keyword: (keyword.value ?? '').trim() || undefined,
        isActive: activeFilter.value ?? undefined,
        page: page.value,
        size: itemsPerPage.value,
      },
    })
    items.value = res.items
    totalElements.value = res.totalElements
  }
  catch (err: unknown) {
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入商品清單')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchSpus()
}

function triggerSearch() {
  page.value = 1
  void fetchSpus()
}

function resetFilters() {
  keyword.value = ''
  activeFilter.value = null
  triggerSearch()
}

function handleSpuCreated() {
  matrixDialogOpen.value = false
  page.value = 1
  void fetchSpus()
}

// Edit SPU Form
const {
  defineField: defineEditField,
  errors: editErrors,
  handleSubmit: handleEditSubmit,
  resetForm: resetEditForm,
} = useForm({
  validationSchema: toTypedSchema(spuEditSchema),
  initialValues: {
    name: '',
    category: '',
    description: '',
    imageUrl: null as string | null,
    isActive: true,
  },
})

const [editName] = defineEditField('name')
const [editCategory] = defineEditField('category')
const [editDescription] = defineEditField('description')
const [editImageUrl] = defineEditField('imageUrl')
const [editIsActive] = defineEditField('isActive')

function openEditSpuDialog(spu: SpuResponse) {
  editingSpu.value = spu
  resetEditForm({
    values: {
      name: spu.name,
      category: spu.category ?? '',
      description: spu.description ?? '',
      imageUrl: spu.imageUrl ?? null,
      isActive: spu.isActive,
    },
  })
  editSpuDialogOpen.value = true
}

const submitEditSpu = handleEditSubmit(async (values) => {
  if (!editingSpu.value) return
  const payload: UpdateSpuRequest = {
    name: (values.name ?? '').trim(),
    category: values.category?.trim() || null,
    description: values.description?.trim() || null,
    imageUrl: values.imageUrl || null,
    isActive: values.isActive,
  }
  const updated = await editSpuAction.execute(
    () =>
      apiRequest<SpuResponse>(`/api/v1/spus/${editingSpu.value!.id}`, {
        method: 'PUT',
        body: payload,
      }),
    { successMessage: 'SPU 基本資訊已更新' },
  )
  if (updated) {
    editSpuDialogOpen.value = false
    await fetchSpus()
  }
})

// Add Single SKU Form
const {
  defineField: defineAddSkuField,
  errors: addSkuErrors,
  handleSubmit: handleAddSkuSubmit,
  resetForm: resetAddSkuForm,
} = useForm({
  validationSchema: toTypedSchema(addSingleSkuSchema),
  initialValues: {
    internalSkuCode: '',
    color: '',
    size: '',
    defaultRetailPrice: '' as string | number | null,
    imageUrl: null as string | null,
  },
})

const [addSkuCode] = defineAddSkuField('internalSkuCode')
const [addSkuColor] = defineAddSkuField('color')
const [addSkuSize] = defineAddSkuField('size')
const [addSkuPrice] = defineAddSkuField('defaultRetailPrice')
const [addSkuImageUrl] = defineAddSkuField('imageUrl')

function openAddSkuDialog(spu: SpuResponse) {
  addingSkuSpu.value = spu
  resetAddSkuForm({
    values: {
      internalSkuCode: `${spu.spuCode}-`,
      color: '',
      size: '',
      defaultRetailPrice: '',
      imageUrl: null,
    },
  })
  addSkuDialogOpen.value = true
}

const submitAddSku = handleAddSkuSubmit(async (values) => {
  if (!addingSkuSpu.value) return
  const payload: AddSkusToSpuRequest = {
    skus: [
      {
        internalSkuCode: (values.internalSkuCode ?? '').trim(),
        color: (values.color ?? '').trim(),
        size: (values.size ?? '').trim(),
        defaultRetailPrice: values.defaultRetailPrice ?? null,
        imageUrl: values.imageUrl || null,
      },
    ],
  }
  const created = await addSkuAction.execute(
    () =>
      apiRequest<SkuResponse[]>(`/api/v1/spus/${addingSkuSpu.value!.id}/skus`, {
        method: 'POST',
        body: payload,
      }),
    { successMessage: '已成功新增規格 SKU' },
  )
  if (created) {
    addSkuDialogOpen.value = false
    await fetchSpus()
  }
})

// SKU Image Update
function openSkuImageDialog(sku: SkuResponse, spuImageUrl: string | null) {
  editingSkuImageTarget.value = sku
  editingSkuParentImage.value = spuImageUrl
  skuImageDraft.value = sku.imageUrl
  skuImageDialogOpen.value = true
}

async function submitSkuImage() {
  if (!editingSkuImageTarget.value) return
  const payload: UpdateSkuImageRequest = {
    imageUrl: skuImageDraft.value || null,
  }
  const updated = await skuImageAction.execute(
    () =>
      apiRequest<SkuResponse>(`/api/v1/skus/${editingSkuImageTarget.value!.id}/image`, {
        method: 'PATCH',
        body: payload,
      }),
    { successMessage: payload.imageUrl ? 'SKU 圖片已更新' : '已清除 SKU 專屬圖片' },
  )
  if (updated) {
    skuImageDialogOpen.value = false
    await fetchSpus()
  }
}

// SKU Status Toggle
async function toggleSkuStatus(sku: SkuResponse) {
  togglingSkuId.value = sku.id
  const nextStatus = !sku.isActive
  const payload: UpdateStatusRequest = { isActive: nextStatus }
  const updated = await statusAction.execute(
    () =>
      apiRequest<SkuResponse>(`/api/v1/skus/${sku.id}/status`, {
        method: 'PATCH',
        body: payload,
      }),
    { successMessage: nextStatus ? `已啟用 ${sku.internalSkuCode}` : `已停用 ${sku.internalSkuCode}` },
  )
  togglingSkuId.value = null
  if (updated) {
    await fetchSpus()
  }
}
</script>
