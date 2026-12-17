<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">廠商貨號映射</h1>
      <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
        新增
      </v-btn>
    </div>

    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="4" md="3">
          <v-select
            v-model="supplierFilter"
            label="廠商"
            :items="masterCache.activeSuppliers"
            item-title="name"
            item-value="id"
            clearable
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="4" md="4">
          <v-text-field
            v-model="keyword"
            label="廠商貨號 / SKU / 品名"
            prepend-inner-icon="mdi-magnify"
            clearable
            @keyup.enter="triggerSearch"
            @click:clear="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="3" md="2">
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
        <template #item.supplierName="{ item }">
          <div class="font-weight-medium">{{ item.supplierName }}</div>
          <div class="mono-code text-caption text-medium-emphasis">{{ item.supplierCode }}</div>
        </template>

        <template #item.supplierSkuCode="{ item }">
          <span class="mono-code font-weight-bold text-primary">{{ item.supplierSkuCode }}</span>
        </template>

        <template #item.internalSkuCode="{ item }">
          <div class="mono-code font-weight-medium">{{ item.internalSkuCode }}</div>
          <div class="text-caption text-medium-emphasis">
            {{ item.spuName }}（{{ item.color }} / {{ item.size }}）
          </div>
        </template>

        <template #item.referencePurchasePrice="{ item }">
          <span class="tabular-nums">{{ formatCurrency(item.referencePurchasePrice, 2) }}</span>
        </template>

        <template #item.isActive="{ item }">
          <v-chip :color="getActiveStatusMeta(item.isActive).color" variant="tonal" size="x-small">
            {{ getActiveStatusMeta(item.isActive).label }}
          </v-chip>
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
          新增廠商貨號映射
        </v-card-title>
        <v-form @submit.prevent="submitCreate">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12">
                <v-select
                  v-model="cSupplierId"
                  label="選擇廠商 *"
                  :items="masterCache.activeSuppliers"
                  item-title="name"
                  item-value="id"
                  :error-messages="createErrors.supplierId"
                />
              </v-col>
              <v-col cols="12">
                <CommonSkuSearchSelect
                  v-model="cSkuId"
                  label="選擇內部 SKU *"
                  :error-messages="createErrors.skuId"
                />
              </v-col>
              <v-col cols="12" md="7">
                <v-text-field
                  v-model="cSupplierSkuCode"
                  label="廠商貨號 *"
                  placeholder="例如：K-8821-BLK"
                  class="mono-code"
                  :error-messages="createErrors.supplierSkuCode"
                />
              </v-col>
              <v-col cols="12" md="5">
                <v-text-field
                  v-model="cRefPrice"
                  label="參考進價（NT$）"
                  type="number"
                  min="0"
                  step="0.01"
                  :error-messages="createErrors.referencePurchasePrice"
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
    <v-dialog v-model="editDialogOpen" max-width="480" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          編輯廠商貨號映射
        </v-card-title>
        <v-form @submit.prevent="submitEdit">
          <v-card-text class="pa-4">
            <div class="mb-3 text-body-2">
              <div><strong>廠商：</strong>{{ editingTarget?.supplierName }}</div>
              <div><strong>廠商貨號：</strong><span class="mono-code">{{ editingTarget?.supplierSkuCode }}</span></div>
              <div><strong>內部 SKU：</strong><span class="mono-code">{{ editingTarget?.internalSkuCode }}</span></div>
            </div>
            <v-text-field
              v-model="eRefPrice"
              label="參考進價（NT$）"
              type="number"
              min="0"
              step="0.01"
              class="mb-3"
              :error-messages="editErrors.referencePurchasePrice"
            />
            <v-switch v-model="eIsActive" label="啟用此映射" />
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
import {
  supplierSkuMappingCreateSchema,
  supplierSkuMappingEditSchema,
} from '~/schemas/catalog'
import type { PageResponse } from '~/types/api'
import type {
  CreateSupplierSkuMappingRequest,
  PatchSupplierSkuMappingRequest,
  SupplierSkuMappingResponse,
} from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'
import { formatCurrency } from '~/utils/formatters'

const headers = [
  { title: '廠商', key: 'supplierName', sortable: false },
  { title: '廠商貨號', key: 'supplierSkuCode', sortable: false },
  { title: '內部 SKU / 商品', key: 'internalSkuCode', sortable: false },
  { title: '參考進價', key: 'referencePurchasePrice', sortable: false, align: 'end' as const },
  { title: '狀態', key: 'isActive', sortable: false, width: 80 },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

const supplierFilter = ref<number | null>(null)
const keyword = ref<string | null>('')
const activeFilter = ref<ActiveStatusFilterValue>(null)
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SupplierSkuMappingResponse[]>([])
const tableLoading = ref(false)

const createDialogOpen = ref(false)
const editDialogOpen = ref(false)
const editingTarget = ref<SupplierSkuMappingResponse | null>(null)

const masterCache = useMasterCacheStore()
const createAction = useAsyncAction()
const editAction = useAsyncAction()
const uiStore = useUiStore()

onMounted(() => {
  void masterCache.fetchActiveSuppliers()
})

async function fetchMappings() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<SupplierSkuMappingResponse>>(
      '/api/v1/mappings/supplier-skus',
      {
        query: {
          supplierId: supplierFilter.value ?? undefined,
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
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入廠商貨號映射')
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
  supplierFilter.value = null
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
  validationSchema: toTypedSchema(supplierSkuMappingCreateSchema),
  initialValues: {
    supplierId: undefined as unknown as number,
    skuId: undefined as unknown as number,
    supplierSkuCode: '',
    referencePurchasePrice: '' as string | number | null,
  },
})

const [cSupplierId] = defineCreateField('supplierId')
const [cSkuId] = defineCreateField('skuId')
const [cSupplierSkuCode] = defineCreateField('supplierSkuCode')
const [cRefPrice] = defineCreateField('referencePurchasePrice')

function openCreateDialog() {
  resetCreateForm()
  createDialogOpen.value = true
}

const submitCreate = handleCreateSubmit(async (values) => {
  const payload: CreateSupplierSkuMappingRequest = {
    supplierId: values.supplierId,
    skuId: values.skuId,
    supplierSkuCode: (values.supplierSkuCode ?? '').trim(),
    referencePurchasePrice: values.referencePurchasePrice ?? null,
  }
  const created = await createAction.execute(
    () =>
      apiRequest<SupplierSkuMappingResponse>('/api/v1/mappings/supplier-skus', {
        method: 'POST',
        body: payload,
      }),
    { successMessage: '已建立廠商貨號映射' },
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
  validationSchema: toTypedSchema(supplierSkuMappingEditSchema),
  initialValues: {
    referencePurchasePrice: '' as string | number | null,
    isActive: true,
  },
})

const [eRefPrice] = defineEditField('referencePurchasePrice')
const [eIsActive] = defineEditField('isActive')

function openEditDialog(row: SupplierSkuMappingResponse) {
  editingTarget.value = row
  resetEditForm({
    values: {
      referencePurchasePrice: row.referencePurchasePrice ?? '',
      isActive: row.isActive,
    },
  })
  editDialogOpen.value = true
}

const submitEdit = handleEditSubmit(async (values) => {
  if (!editingTarget.value) return
  const payload: PatchSupplierSkuMappingRequest = {
    referencePurchasePrice: values.referencePurchasePrice ?? null,
    isActive: values.isActive,
  }
  const updated = await editAction.execute(
    () =>
      apiRequest<SupplierSkuMappingResponse>(
        `/api/v1/mappings/supplier-skus/${editingTarget.value!.id}`,
        {
          method: 'PATCH',
          body: payload,
        },
      ),
    { successMessage: '廠商貨號映射已更新' },
  )
  if (updated) {
    editDialogOpen.value = false
    await fetchMappings()
  }
})
</script>
