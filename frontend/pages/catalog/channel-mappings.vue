<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">通路商品映射</h1>
      <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
        新增
      </v-btn>
    </div>

    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="6" md="5">
          <v-text-field
            v-model="keyword"
            label="通路商品碼 / 品名 / SKU"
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

    <v-card color="surface">
      <v-data-table-server
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        :headers="headers"
        :items="items"
        :items-length="totalElements"
        :loading="tableLoading"
        :items-per-page-options="[10, 20, 50, 100]"
        @update:options="onTableOptionsUpdate"
      >
        <template #item.shopeeItemModelCode="{ item }">
          <span class="mono-code font-weight-bold text-primary">{{ item.shopeeItemModelCode }}</span>
        </template>

        <template #item.shopeeItemName="{ item }">
          <div class="text-body-2">{{ item.shopeeItemName || '—' }}</div>
          <div v-if="item.shopeeModelName" class="text-caption text-medium-emphasis">
            規格：{{ item.shopeeModelName }}
          </div>
        </template>

        <template #item.internalSkuCode="{ item }">
          <div class="mono-code font-weight-medium">{{ item.internalSkuCode }}</div>
          <div class="text-caption text-medium-emphasis">
            {{ item.spuName }}（{{ item.color }} / {{ item.size }}）
          </div>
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
          <v-tooltip text="編輯" location="top">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-pencil-outline"
                variant="text"
                color="primary"
                size="small"
                @click="openEditDialog(item)"
              />
            </template>
          </v-tooltip>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Create Dialog -->
    <v-dialog v-model="createDialogOpen" max-width="600" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          新增通路商品映射
        </v-card-title>
        <v-form @submit.prevent="submitCreate">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12">
                <v-text-field
                  v-model="cCode"
                  label="通路商品規格碼（商品ID_規格ID）*"
                  placeholder="例如：24819201_9928172"
                  class="mono-code"
                  :error-messages="createErrors.shopeeItemModelCode"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="cItemName"
                  label="通路商品名稱（供核對用）"
                  :error-messages="createErrors.shopeeItemName"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="cModelName"
                  label="通路規格名稱（供核對用）"
                  :error-messages="createErrors.shopeeModelName"
                />
              </v-col>
              <v-col cols="12">
                <CommonSkuSearchSelect
                  v-model="cSkuId"
                  label="對應內部 SKU *"
                  :error-messages="createErrors.skuId"
                />
              </v-col>
            </v-row>
          </v-card-text>
          <v-card-actions class="px-4 pb-3 justify-end">
            <v-btn variant="outlined" color="secondary" :disabled="createAction.loading.value" @click="createDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="createAction.loading.value"
              :disabled="createAction.loading.value"
            >
              儲存
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Edit Dialog -->
    <v-dialog v-model="editDialogOpen" max-width="580" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          編輯通路映射：<span class="mono-code">{{ editingTarget?.shopeeItemModelCode }}</span>
        </v-card-title>
        <v-form @submit.prevent="submitEdit">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12">
                <v-text-field
                  v-model="eItemName"
                  label="通路商品名稱"
                  :error-messages="editErrors.shopeeItemName"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="eModelName"
                  label="通路規格名稱"
                  :error-messages="editErrors.shopeeModelName"
                />
              </v-col>
              <v-col cols="12">
                <CommonSkuSearchSelect
                  v-model="eSkuId"
                  :initial-item="editingSkuInitialItem"
                  label="對應內部 SKU *"
                  :error-messages="editErrors.skuId"
                />
              </v-col>
              <v-col cols="12">
                <v-switch v-model="eIsActive" label="啟用此通路映射" />
              </v-col>
            </v-row>
          </v-card-text>
          <v-card-actions class="px-4 pb-3 justify-end">
            <v-btn variant="outlined" color="secondary" :disabled="editAction.loading.value" @click="editDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="editAction.loading.value"
              :disabled="editAction.loading.value"
            >
              儲存
            </v-btn>
          </v-card-actions>
        </v-form>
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
import { shopeeMappingCreateSchema, shopeeMappingEditSchema } from '~/schemas/catalog'
import type { PageResponse } from '~/types/api'
import type {
  CreateShopeeSkuMappingRequest,
  PatchShopeeSkuMappingRequest,
  ShopeeSkuMappingResponse,
  SkuLookupItem,
} from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'
import { formatDateTime } from '~/utils/formatters'

const headers = [
  { title: '通路商品規格碼', key: 'shopeeItemModelCode', sortable: false },
  { title: '通路品名 / 規格', key: 'shopeeItemName', sortable: false },
  { title: '對應內部 SKU', key: 'internalSkuCode', sortable: false },
  { title: '狀態', key: 'isActive', sortable: false, width: 80 },
  { title: '更新時間', key: 'updatedAt', sortable: false, width: 150 },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

const keyword = ref<string | null>('')
const activeFilter = ref<ActiveStatusFilterValue>(null)
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<ShopeeSkuMappingResponse[]>([])
const tableLoading = ref(false)

const createDialogOpen = ref(false)
const editDialogOpen = ref(false)
const editingTarget = ref<ShopeeSkuMappingResponse | null>(null)
const editingSkuInitialItem = ref<SkuLookupItem | null>(null)

const createAction = useAsyncAction()
const editAction = useAsyncAction()
const uiStore = useUiStore()

async function fetchMappings() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<ShopeeSkuMappingResponse>>(
      '/api/v1/mappings/shopee',
      {
        query: {
          keyword: (keyword.value ?? '').trim() || undefined,
          isActive: activeFilter.value ?? undefined,
          page: page.value,
          size: itemsPerPage.value,
        },
      },
    )
    items.value = res.items
    totalElements.value = res.totalElements
  }
  catch (err: unknown) {
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入通路商品映射')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchMappings()
}

function triggerSearch() {
  page.value = 1
  void fetchMappings()
}

function resetFilters() {
  keyword.value = ''
  activeFilter.value = null
  triggerSearch()
}

// Create form
const {
  defineField: defineCreateField,
  errors: createErrors,
  handleSubmit: handleCreateSubmit,
  resetForm: resetCreateForm,
} = useForm({
  validationSchema: toTypedSchema(shopeeMappingCreateSchema),
  initialValues: {
    shopeeItemModelCode: '',
    shopeeItemName: '',
    shopeeModelName: '',
    skuId: undefined as unknown as number,
  },
})

const [cCode] = defineCreateField('shopeeItemModelCode')
const [cItemName] = defineCreateField('shopeeItemName')
const [cModelName] = defineCreateField('shopeeModelName')
const [cSkuId] = defineCreateField('skuId')

function openCreateDialog() {
  resetCreateForm()
  createDialogOpen.value = true
}

const submitCreate = handleCreateSubmit(async (values) => {
  const payload: CreateShopeeSkuMappingRequest = {
    shopeeItemModelCode: (values.shopeeItemModelCode ?? '').trim(),
    shopeeItemName: values.shopeeItemName?.trim() || null,
    shopeeModelName: values.shopeeModelName?.trim() || null,
    skuId: values.skuId,
  }
  const created = await createAction.execute(
    () =>
      apiRequest<ShopeeSkuMappingResponse>('/api/v1/mappings/shopee', {
        method: 'POST',
        body: payload,
      }),
    { successMessage: '已建立通路商品映射' },
  )
  if (created) {
    createDialogOpen.value = false
    await fetchMappings()
  }
})

// Edit form
const {
  defineField: defineEditField,
  errors: editErrors,
  handleSubmit: handleEditSubmit,
  resetForm: resetEditForm,
} = useForm({
  validationSchema: toTypedSchema(shopeeMappingEditSchema),
  initialValues: {
    shopeeItemName: '',
    shopeeModelName: '',
    skuId: undefined as unknown as number,
    isActive: true,
  },
})

const [eItemName] = defineEditField('shopeeItemName')
const [eModelName] = defineEditField('shopeeModelName')
const [eSkuId] = defineEditField('skuId')
const [eIsActive] = defineEditField('isActive')

function openEditDialog(row: ShopeeSkuMappingResponse) {
  editingTarget.value = row
  editingSkuInitialItem.value = {
    skuId: row.skuId,
    spuId: 0,
    spuCode: '',
    spuName: row.spuName,
    internalSkuCode: row.internalSkuCode,
    color: row.color,
    size: row.size,
    defaultRetailPrice: null,
    imageUrl: null,
    isActive: true,
    supplierId: null,
    supplierCode: null,
    supplierName: null,
    supplierSkuCode: null,
    referencePurchasePrice: null,
  }
  resetEditForm({
    values: {
      shopeeItemName: row.shopeeItemName ?? '',
      shopeeModelName: row.shopeeModelName ?? '',
      skuId: row.skuId,
      isActive: row.isActive,
    },
  })
  editDialogOpen.value = true
}

const submitEdit = handleEditSubmit(async (values) => {
  if (!editingTarget.value) return
  const payload: PatchShopeeSkuMappingRequest = {
    shopeeItemName: values.shopeeItemName?.trim() || null,
    shopeeModelName: values.shopeeModelName?.trim() || null,
    skuId: values.skuId,
    isActive: values.isActive,
  }
  const updated = await editAction.execute(
    () =>
      apiRequest<ShopeeSkuMappingResponse>(
        `/api/v1/mappings/shopee/${editingTarget.value!.id}`,
        {
          method: 'PATCH',
          body: payload,
        },
      ),
    { successMessage: '通路商品映射已更新' },
  )
  if (updated) {
    editDialogOpen.value = false
    await fetchMappings()
  }
})
</script>
