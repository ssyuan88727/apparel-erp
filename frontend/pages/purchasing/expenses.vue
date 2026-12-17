<template>
  <div>
    <!-- Page Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">營業費用與成本價差</h1>
      <v-btn
        v-if="activeTab === 'expenses'"
        color="primary"
        prepend-icon="mdi-plus"
        @click="openCreateExpenseDialog"
      >
        新增
      </v-btn>
    </div>

    <v-card color="surface">
      <v-tabs v-model="activeTab" color="primary" style="border-bottom: 1px solid #E2E8F0;">
        <v-tab value="expenses" prepend-icon="mdi-cash-minus">營業費用管理</v-tab>
        <v-tab value="variances" prepend-icon="mdi-scale-unbalanced">成本價差稽核（唯讀）</v-tab>
      </v-tabs>

      <v-tabs-window v-model="activeTab">
        <!-- Tab 1: Operating Expenses -->
        <v-tabs-window-item value="expenses">
          <div class="pa-3" style="border-bottom: 1px solid #E2E8F0;">
            <v-row dense align="center">
              <v-col cols="12" sm="4" md="2">
                <v-select
                  v-model="expTypeFilter"
                  label="類型"
                  :items="OPERATING_EXPENSE_TYPE_FILTER_OPTIONS"
                  item-title="title"
                  item-value="value"
                  @update:model-value="triggerExpSearch"
                />
              </v-col>
              <v-col cols="12" sm="4" md="3">
                <v-text-field
                  v-model="expKeyword"
                  label="單號 / 備註"
                  prepend-inner-icon="mdi-magnify"
                  clearable
                  @keyup.enter="triggerExpSearch"
                  @click:clear="triggerExpSearch"
                />
              </v-col>
              <v-col cols="6" sm="4" md="2">
                <v-text-field v-model="expStartDate" label="起日" type="date" clearable />
              </v-col>
              <v-col cols="6" sm="4" md="2">
                <v-text-field v-model="expEndDate" label="迄日" type="date" clearable />
              </v-col>
              <v-col cols="auto" class="d-flex align-center ga-1">
                <v-btn color="primary" variant="tonal" prepend-icon="mdi-magnify" @click="triggerExpSearch">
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
                      @click="resetExpFilters"
                    />
                  </template>
                </v-tooltip>
              </v-col>
            </v-row>
          </div>

          <v-data-table-server
            v-model:page="expPage"
            v-model:items-per-page="expSize"
            :headers="expHeaders"
            :items="expItems"
            :items-length="expTotal"
            :loading="expLoading"
            item-value="id"
            :items-per-page-options="[10, 20, 50, 100]"
            @update:options="onExpOptionsUpdate"
          >
            <template #item.expenseNo="{ item }">
              <span class="mono-code font-weight-bold text-secondary text-no-wrap">{{ item.expenseNo }}</span>
            </template>

            <template #item.expenseType="{ item }">
              <v-chip
                :color="getOperatingExpenseTypeMeta(item.expenseType).color"
                variant="tonal"
                size="x-small"
                class="text-no-wrap"
              >
                {{ getOperatingExpenseTypeMeta(item.expenseType).label }}
              </v-chip>
            </template>

            <template #item.poNo="{ item }">
              <span v-if="item.poNo" class="mono-code text-primary text-no-wrap">{{ item.poNo }}</span>
              <span v-else class="text-caption text-medium-emphasis text-no-wrap">—</span>
            </template>

            <template #item.amount="{ item }">
              <span class="tabular-nums font-weight-bold text-secondary text-no-wrap">
                {{ formatCurrency(item.amount, 2) }}
              </span>
            </template>

            <template #item.incurredAt="{ item }">
              <span class="tabular-nums text-caption text-no-wrap">{{ formatDate(item.incurredAt) }}</span>
            </template>

            <template #item.note="{ item }">
              <span class="text-caption text-medium-emphasis">{{ item.note || '—' }}</span>
            </template>

            <template #item.createdByName="{ item }">
              <span class="text-no-wrap">{{ item.createdByName || '—' }}</span>
            </template>
          </v-data-table-server>
        </v-tabs-window-item>

        <!-- Tab 2: Cost Variances (Read-Only) -->
        <v-tabs-window-item value="variances">
          <div class="pa-3" style="border-bottom: 1px solid #E2E8F0;">
            <v-row dense align="center">
              <v-col cols="12" sm="4" md="2">
                <v-select
                  v-model="varTypeFilter"
                  label="類型"
                  :items="COST_VARIANCE_TYPE_FILTER_OPTIONS"
                  item-title="title"
                  item-value="value"
                  @update:model-value="triggerVarSearch"
                />
              </v-col>
              <v-col cols="6" sm="4" md="2">
                <v-text-field v-model="varStartDate" label="起日" type="date" clearable />
              </v-col>
              <v-col cols="6" sm="4" md="2">
                <v-text-field v-model="varEndDate" label="迄日" type="date" clearable />
              </v-col>
              <v-col cols="auto" class="d-flex align-center ga-1">
                <v-btn color="primary" variant="tonal" prepend-icon="mdi-magnify" @click="triggerVarSearch">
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
                      @click="resetVarFilters"
                    />
                  </template>
                </v-tooltip>
              </v-col>
            </v-row>
          </div>

          <v-data-table-server
            v-model:page="varPage"
            v-model:items-per-page="varSize"
            :headers="varHeaders"
            :items="varItems"
            :items-length="varTotal"
            :loading="varLoading"
            item-value="id"
            :items-per-page-options="[10, 20, 50, 100]"
            @update:options="onVarOptionsUpdate"
          >
            <template #item.occurredAt="{ item }">
              <span class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(item.occurredAt) }}</span>
            </template>

            <template #item.varianceType="{ item }">
              <v-chip
                :color="getCostVarianceTypeMeta(item.varianceType).color"
                variant="tonal"
                size="x-small"
                class="text-no-wrap"
              >
                {{ getCostVarianceTypeMeta(item.varianceType).label }}
              </v-chip>
            </template>

            <template #item.referenceNo="{ item }">
              <span class="mono-code font-weight-medium text-secondary text-no-wrap">
                {{ item.referenceNo || `${item.referenceType} #${item.referenceId}` }}
              </span>
            </template>

            <template #item.varianceAmount="{ item }">
              <span
                class="tabular-nums font-weight-bold text-no-wrap"
                :class="item.varianceAmount > 0 ? 'text-success' : item.varianceAmount < 0 ? 'text-error' : 'text-secondary'"
              >
                {{ item.varianceAmount > 0 ? '+' : '' }}{{ formatCurrency(item.varianceAmount, 2) }}
              </span>
            </template>

            <template #item.note="{ item }">
              <span class="text-caption text-medium-emphasis">{{ item.note || '—' }}</span>
            </template>

            <template #item.createdByName="{ item }">
              <span class="text-no-wrap">{{ item.createdByName || '—' }}</span>
            </template>
          </v-data-table-server>
        </v-tabs-window-item>
      </v-tabs-window>
    </v-card>

    <!-- Create Operating Expense Dialog -->
    <v-dialog v-model="createExpDialogOpen" max-width="500" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          新增營業費用
        </v-card-title>
        <v-form @submit.prevent="submitCreateExpense">
          <v-card-text class="pa-4">
            <v-select
              v-model="expForm.expenseType"
              label="費用類型 *"
              :items="OPERATING_EXPENSE_TYPE_OPTIONS"
              item-title="title"
              item-value="value"
              class="mb-2"
              :error-messages="expErrors.expenseType"
            />
            <v-autocomplete
              v-model="expForm.purchaseOrderId"
              label="關聯進貨單（選填，僅供追溯）"
              :items="recentPoOptions"
              item-title="label"
              item-value="id"
              clearable
              class="mb-2"
              :error-messages="expErrors.purchaseOrderId"
            />
            <v-text-field
              v-model="expForm.amount"
              label="費用金額 *"
              type="number"
              min="0.01"
              step="0.01"
              class="mb-2"
              :error-messages="expErrors.amount"
            />
            <v-text-field
              v-model="expForm.incurredDate"
              label="發生日期（台灣）*"
              type="date"
              class="mb-2"
              :error-messages="expErrors.incurredDate"
            />
            <v-text-field
              v-model="expForm.note"
              label="費用說明 / 備註（選填）"
              :error-messages="expErrors.note"
            />
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="createExpAction.loading.value" @click="createExpDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="createExpAction.loading.value"
              :disabled="createExpAction.loading.value"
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
import {
  COST_VARIANCE_TYPE_FILTER_OPTIONS,
  OPERATING_EXPENSE_TYPE_FILTER_OPTIONS,
  OPERATING_EXPENSE_TYPE_OPTIONS,
  getCostVarianceTypeMeta,
  getOperatingExpenseTypeMeta,
} from '~/constants/options'
import type { PageResponse } from '~/types/api'
import type {
  CostVarianceResponse,
  CostVarianceType,
  CreateOperatingExpenseRequest,
  OperatingExpenseResponse,
  OperatingExpenseType,
} from '~/types/finance'
import type { PurchaseOrderSummaryResponse } from '~/types/purchasing'
import { createOperatingExpenseSchema } from '~/schemas/finance'
import { apiRequest } from '~/utils/apiClient'
import {
  formatCurrency,
  formatDate,
  formatDateTime,
  getTodayTaipeiDate,
  toTaipeiOffsetDateTime,
} from '~/utils/formatters'

const uiStore = useUiStore()
const activeTab = ref<'expenses' | 'variances'>('expenses')

// Tab 1: Operating Expenses
const expTypeFilter = ref<OperatingExpenseType | null>(null)
const expKeyword = ref<string | null>('')
const expStartDate = ref<string | null>('')
const expEndDate = ref<string | null>('')
const expPage = ref(1)
const expSize = ref(20)
const expTotal = ref(0)
const expItems = ref<OperatingExpenseResponse[]>([])
const expLoading = ref(false)

const expHeaders = [
  { title: '費用單號', key: 'expenseNo', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '費用類型', key: 'expenseType', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '關聯進貨單', key: 'poNo', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '金額', key: 'amount', sortable: false, align: 'end' as const, headerProps: { class: 'text-no-wrap' } },
  { title: '發生日期', key: 'incurredAt', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '備註', key: 'note', sortable: false },
  { title: '建立人', key: 'createdByName', sortable: false, headerProps: { class: 'text-no-wrap' } },
]

async function fetchExpenses() {
  expLoading.value = true
  try {
    const res = await apiRequest<PageResponse<OperatingExpenseResponse>>('/api/v1/operating-expenses', {
      query: {
        expenseType: expTypeFilter.value ?? undefined,
        keyword: (expKeyword.value ?? '').trim() || undefined,
        startDate: (expStartDate.value ?? '').trim() || undefined,
        endDate: (expEndDate.value ?? '').trim() || undefined,
        page: expPage.value,
        size: expSize.value,
      },
    })
    expItems.value = res.items
    expTotal.value = res.totalElements
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入營業費用失敗')
  }
  finally {
    expLoading.value = false
  }
}

function onExpOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  expPage.value = options.page
  expSize.value = options.itemsPerPage
  void fetchExpenses()
}

function triggerExpSearch() {
  expPage.value = 1
  void fetchExpenses()
}

function resetExpFilters() {
  expTypeFilter.value = null
  expKeyword.value = ''
  expStartDate.value = ''
  expEndDate.value = ''
  triggerExpSearch()
}

// Recent POs for optional reference in expense dialog
const recentPoOptions = ref<{ id: number; label: string }[]>([])

async function fetchRecentPos() {
  try {
    const res = await apiRequest<PageResponse<PurchaseOrderSummaryResponse>>('/api/v1/purchase-orders', {
      query: { page: 1, size: 50 },
    })
    recentPoOptions.value = res.items.map((po) => ({
      id: po.id,
      label: `${po.poNo} — ${po.supplierName} (${formatCurrency(po.totalAmount, 0)})`,
    }))
  }
  catch {
    recentPoOptions.value = []
  }
}

// Create Expense Dialog
const createExpDialogOpen = ref(false)
const createExpAction = useAsyncAction()

const expForm = reactive<{
  expenseType: OperatingExpenseType
  purchaseOrderId: number | null
  amount: string | number
  incurredDate: string
  note: string
}>({
  expenseType: 'PURCHASE_SHIPPING',
  purchaseOrderId: null,
  amount: '',
  incurredDate: getTodayTaipeiDate(),
  note: '',
})

const expErrors = reactive<{
  expenseType?: string
  purchaseOrderId?: string
  amount?: string
  incurredDate?: string
  note?: string
}>({})

function openCreateExpenseDialog() {
  expForm.expenseType = 'PURCHASE_SHIPPING'
  expForm.purchaseOrderId = null
  expForm.amount = ''
  expForm.incurredDate = getTodayTaipeiDate()
  expForm.note = ''
  expErrors.expenseType = undefined
  expErrors.purchaseOrderId = undefined
  expErrors.amount = undefined
  expErrors.incurredDate = undefined
  expErrors.note = undefined
  createExpDialogOpen.value = true
  if (recentPoOptions.value.length === 0) {
    void fetchRecentPos()
  }
}

async function submitCreateExpense() {
  expErrors.expenseType = undefined
  expErrors.purchaseOrderId = undefined
  expErrors.amount = undefined
  expErrors.incurredDate = undefined
  expErrors.note = undefined

  const parsed = createOperatingExpenseSchema.safeParse({
    expenseType: expForm.expenseType,
    purchaseOrderId: expForm.purchaseOrderId,
    amount: expForm.amount,
    incurredDate: expForm.incurredDate,
    note: expForm.note || null,
  })
  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      const field = issue.path[0] as keyof typeof expErrors
      expErrors[field] = issue.message
    }
    return
  }

  const payload: CreateOperatingExpenseRequest = {
    expenseType: parsed.data.expenseType,
    purchaseOrderId: parsed.data.purchaseOrderId,
    amount: parsed.data.amount,
    incurredAt: toTaipeiOffsetDateTime(parsed.data.incurredDate),
    note: parsed.data.note || null,
  }

  const created = await createExpAction.execute(
    () => apiRequest<OperatingExpenseResponse>('/api/v1/operating-expenses', {
      method: 'POST',
      body: payload,
    }),
    { successMessage: '營業費用已登錄' },
  )
  if (created) {
    createExpDialogOpen.value = false
    expPage.value = 1
    await fetchExpenses()
  }
}

// Tab 2: Cost Variances
const varTypeFilter = ref<CostVarianceType | null>(null)
const varStartDate = ref<string | null>('')
const varEndDate = ref<string | null>('')
const varPage = ref(1)
const varSize = ref(20)
const varTotal = ref(0)
const varItems = ref<CostVarianceResponse[]>([])
const varLoading = ref(false)

const varHeaders = [
  { title: '發生時間', key: 'occurredAt', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '價差類型', key: 'varianceType', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '關聯單據', key: 'referenceNo', sortable: false, headerProps: { class: 'text-no-wrap' } },
  { title: '價差金額', key: 'varianceAmount', sortable: false, align: 'end' as const, headerProps: { class: 'text-no-wrap' } },
  { title: '備註說明', key: 'note', sortable: false },
  { title: '操作人', key: 'createdByName', sortable: false, headerProps: { class: 'text-no-wrap' } },
]

async function fetchVariances() {
  varLoading.value = true
  try {
    const res = await apiRequest<PageResponse<CostVarianceResponse>>('/api/v1/cost-variances', {
      query: {
        varianceType: varTypeFilter.value ?? undefined,
        startDate: (varStartDate.value ?? '').trim() || undefined,
        endDate: (varEndDate.value ?? '').trim() || undefined,
        page: varPage.value,
        size: varSize.value,
      },
    })
    varItems.value = res.items
    varTotal.value = res.totalElements
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入成本價差紀錄失敗')
  }
  finally {
    varLoading.value = false
  }
}

function onVarOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  varPage.value = options.page
  varSize.value = options.itemsPerPage
  void fetchVariances()
}

function triggerVarSearch() {
  varPage.value = 1
  void fetchVariances()
}

function resetVarFilters() {
  varTypeFilter.value = null
  varStartDate.value = ''
  varEndDate.value = ''
  triggerVarSearch()
}

watch(activeTab, (tab) => {
  if (tab === 'variances' && varItems.value.length === 0) {
    void fetchVariances()
  }
})
</script>
