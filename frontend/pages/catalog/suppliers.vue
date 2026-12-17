<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">廠商管理</h1>
      <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
        新增
      </v-btn>
    </div>

    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="6" md="4">
          <v-text-field
            v-model="keyword"
            label="廠商代碼 / 名稱"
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
        <template #item.supplierCode="{ item }">
          <span class="mono-code font-weight-bold text-secondary">{{ item.supplierCode }}</span>
        </template>

        <template #item.bankAccount="{ item }">
          <span class="mono-code text-caption">{{ item.bankAccount || '—' }}</span>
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

    <!-- Create Supplier Dialog -->
    <v-dialog v-model="createDialogOpen" max-width="580" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          新增廠商
        </v-card-title>
        <v-form @submit.prevent="submitCreate">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12" md="5">
                <v-text-field
                  v-model="cSupplierCode"
                  label="廠商代碼 *"
                  placeholder="例如：SUP-001"
                  class="mono-code"
                  :error-messages="createErrors.supplierCode"
                />
              </v-col>
              <v-col cols="12" md="7">
                <v-text-field
                  v-model="cName"
                  label="廠商名稱 *"
                  :error-messages="createErrors.name"
                />
              </v-col>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="cContactName"
                  label="聯絡人"
                  :error-messages="createErrors.contactName"
                />
              </v-col>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="cPhone"
                  label="聯絡電話"
                  :error-messages="createErrors.phone"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="cBankAccount"
                  label="匯款銀行帳號"
                  class="mono-code"
                  :error-messages="createErrors.bankAccount"
                />
              </v-col>
              <v-col cols="12">
                <v-textarea
                  v-model="cNote"
                  label="備註"
                  rows="2"
                  auto-grow
                  :error-messages="createErrors.note"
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

    <!-- Edit Supplier Dialog -->
    <v-dialog v-model="editDialogOpen" max-width="580" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          編輯廠商：{{ editingTarget?.supplierCode }}
        </v-card-title>
        <v-form @submit.prevent="submitEdit">
          <v-card-text class="pa-4">
            <v-row dense>
              <v-col cols="12">
                <v-text-field
                  v-model="eName"
                  label="廠商名稱 *"
                  :error-messages="editErrors.name"
                />
              </v-col>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="eContactName"
                  label="聯絡人"
                  :error-messages="editErrors.contactName"
                />
              </v-col>
              <v-col cols="12" md="6">
                <v-text-field
                  v-model="ePhone"
                  label="聯絡電話"
                  :error-messages="editErrors.phone"
                />
              </v-col>
              <v-col cols="12">
                <v-text-field
                  v-model="eBankAccount"
                  label="匯款銀行帳號"
                  class="mono-code"
                  :error-messages="editErrors.bankAccount"
                />
              </v-col>
              <v-col cols="12">
                <v-textarea
                  v-model="eNote"
                  label="備註"
                  rows="2"
                  auto-grow
                  :error-messages="editErrors.note"
                />
              </v-col>
              <v-col cols="12">
                <v-switch v-model="eIsActive" label="啟用此廠商" />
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
import { supplierCreateSchema, supplierEditSchema } from '~/schemas/catalog'
import type { PageResponse } from '~/types/api'
import type {
  CreateSupplierRequest,
  SupplierResponse,
  UpdateSupplierRequest,
} from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'
import { formatDateTime } from '~/utils/formatters'

const headers = [
  { title: '廠商代碼', key: 'supplierCode', sortable: false },
  { title: '廠商名稱', key: 'name', sortable: false },
  { title: '聯絡人', key: 'contactName', sortable: false },
  { title: '電話', key: 'phone', sortable: false },
  { title: '匯款帳號', key: 'bankAccount', sortable: false },
  { title: '狀態', key: 'isActive', sortable: false, width: 80 },
  { title: '更新時間', key: 'updatedAt', sortable: false, width: 150 },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

const keyword = ref<string | null>('')
const activeFilter = ref<ActiveStatusFilterValue>(null)
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SupplierResponse[]>([])
const tableLoading = ref(false)

const createDialogOpen = ref(false)
const editDialogOpen = ref(false)
const editingTarget = ref<SupplierResponse | null>(null)

const createAction = useAsyncAction()
const editAction = useAsyncAction()
const masterCache = useMasterCacheStore()
const uiStore = useUiStore()

async function fetchSuppliers() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<SupplierResponse>>('/api/v1/suppliers', {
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
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入廠商清單')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchSuppliers()
}

function triggerSearch() {
  page.value = 1
  void fetchSuppliers()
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
  validationSchema: toTypedSchema(supplierCreateSchema),
  initialValues: {
    supplierCode: '',
    name: '',
    contactName: '',
    phone: '',
    bankAccount: '',
    note: '',
  },
})

const [cSupplierCode] = defineCreateField('supplierCode')
const [cName] = defineCreateField('name')
const [cContactName] = defineCreateField('contactName')
const [cPhone] = defineCreateField('phone')
const [cBankAccount] = defineCreateField('bankAccount')
const [cNote] = defineCreateField('note')

function openCreateDialog() {
  resetCreateForm()
  createDialogOpen.value = true
}

const submitCreate = handleCreateSubmit(async (values) => {
  const payload: CreateSupplierRequest = {
    supplierCode: (values.supplierCode ?? '').trim(),
    name: (values.name ?? '').trim(),
    contactName: values.contactName?.trim() || null,
    phone: values.phone?.trim() || null,
    bankAccount: values.bankAccount?.trim() || null,
    note: values.note?.trim() || null,
  }
  const created = await createAction.execute(
    () =>
      apiRequest<SupplierResponse>('/api/v1/suppliers', {
        method: 'POST',
        body: payload,
      }),
    { successMessage: `已建立廠商 ${payload.name}` },
  )
  if (created) {
    masterCache.invalidate()
    createDialogOpen.value = false
    await fetchSuppliers()
  }
})

// Edit form
const {
  defineField: defineEditField,
  errors: editErrors,
  handleSubmit: handleEditSubmit,
  resetForm: resetEditForm,
} = useForm({
  validationSchema: toTypedSchema(supplierEditSchema),
  initialValues: {
    name: '',
    contactName: '',
    phone: '',
    bankAccount: '',
    note: '',
    isActive: true,
  },
})

const [eName] = defineEditField('name')
const [eContactName] = defineEditField('contactName')
const [ePhone] = defineEditField('phone')
const [eBankAccount] = defineEditField('bankAccount')
const [eNote] = defineEditField('note')
const [eIsActive] = defineEditField('isActive')

function openEditDialog(supplier: SupplierResponse) {
  editingTarget.value = supplier
  resetEditForm({
    values: {
      name: supplier.name,
      contactName: supplier.contactName ?? '',
      phone: supplier.phone ?? '',
      bankAccount: supplier.bankAccount ?? '',
      note: supplier.note ?? '',
      isActive: supplier.isActive,
    },
  })
  editDialogOpen.value = true
}

const submitEdit = handleEditSubmit(async (values) => {
  if (!editingTarget.value) return
  const payload: UpdateSupplierRequest = {
    name: (values.name ?? '').trim(),
    contactName: values.contactName?.trim() || null,
    phone: values.phone?.trim() || null,
    bankAccount: values.bankAccount?.trim() || null,
    note: values.note?.trim() || null,
    isActive: values.isActive,
  }
  const updated = await editAction.execute(
    () =>
      apiRequest<SupplierResponse>(`/api/v1/suppliers/${editingTarget.value!.id}`, {
        method: 'PUT',
        body: payload,
      }),
    { successMessage: '廠商資料已更新' },
  )
  if (updated) {
    masterCache.invalidate()
    editDialogOpen.value = false
    await fetchSuppliers()
  }
})
</script>
