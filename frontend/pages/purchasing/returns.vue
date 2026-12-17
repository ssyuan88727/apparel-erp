<template>
  <div>
    <!-- Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">廠商退貨單</h1>
      <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
        新增
      </v-btn>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="6" md="3">
          <v-autocomplete
            v-model="supplierFilter"
            label="廠商"
            :items="supplierOptions"
            item-title="label"
            item-value="id"
            clearable
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="6" md="3">
          <v-text-field
            v-model="keyword"
            label="退貨單號 / 備註"
            prepend-inner-icon="mdi-magnify"
            clearable
            @keyup.enter="triggerSearch"
            @click:clear="triggerSearch"
          />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field
            v-model="startDate"
            label="起日"
            type="date"
            clearable
          />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field
            v-model="endDate"
            label="迄日"
            type="date"
            clearable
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

    <!-- Data Table -->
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
        <template #item.returnNo="{ item }">
          <span class="mono-code font-weight-bold text-secondary">{{ item.returnNo }}</span>
        </template>

        <template #item.supplierName="{ item }">
          <div>
            <div class="text-body-2 font-weight-medium text-secondary">{{ item.supplierName }}</div>
            <div class="mono-code text-caption text-medium-emphasis">{{ item.supplierCode }}</div>
          </div>
        </template>

        <template #item.returnedAt="{ item }">
          <span class="tabular-nums text-caption">{{ formatDate(item.returnedAt) }}</span>
        </template>

        <template #item.deductedInventoryCost="{ item }">
          <span class="tabular-nums">{{ formatCurrency(item.deductedInventoryCost, 2) }}</span>
        </template>

        <template #item.creditRefundAmount="{ item }">
          <span class="tabular-nums font-weight-bold text-primary">
            {{ formatCurrency(item.creditRefundAmount, 2) }}
          </span>
        </template>

        <template #item.varianceAmount="{ item }">
          <span
            class="tabular-nums font-weight-bold"
            :class="item.varianceAmount > 0 ? 'text-success' : item.varianceAmount < 0 ? 'text-error' : 'text-secondary'"
          >
            {{ item.varianceAmount > 0 ? '+' : '' }}{{ formatCurrency(item.varianceAmount, 2) }}
          </span>
        </template>

        <template #item.status="{ item }">
          <v-chip color="success" variant="tonal" size="x-small">
            {{ item.status === 'POSTED' ? '已過帳' : item.status }}
          </v-chip>
        </template>

        <template #expanded-row="{ columns, item }">
          <tr>
            <td :colspan="columns.length" class="bg-grey-lighten-5 pa-3">
              <div class="text-caption font-weight-bold text-secondary mb-2">
                退貨商品明細（{{ item.returnNo }}）
              </div>
              <v-table density="compact" class="erp-border rounded bg-surface">
                <thead>
                  <tr>
                    <th>內部 SKU</th>
                    <th>品名 / 規格</th>
                    <th class="text-right">退貨數量</th>
                    <th class="text-right">當下均價快照</th>
                    <th class="text-right">扣減庫存成本</th>
                    <th class="text-right">退還儲值金</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="detail in item.items" :key="detail.id">
                    <td class="mono-code font-weight-medium">{{ detail.internalSkuCode }}</td>
                    <td>{{ detail.spuName }}（{{ detail.color }} / {{ detail.size }}）</td>
                    <td class="text-right tabular-nums font-weight-bold">{{ detail.quantity }}</td>
                    <td class="text-right mono-code">{{ formatUnitCost(detail.unitCostSnapshot) }}</td>
                    <td class="text-right tabular-nums">
                      {{ formatCurrency(detail.quantity * detail.unitCostSnapshot, 2) }}
                    </td>
                    <td class="text-right tabular-nums font-weight-bold text-primary">
                      {{ formatCurrency(detail.refundAmount, 2) }}
                    </td>
                  </tr>
                </tbody>
              </v-table>
            </td>
          </tr>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Create Purchase Return Dialog -->
    <v-dialog v-model="createDialogOpen" max-width="1040" persistent scrollable>
      <v-card color="surface">
        <v-card-title class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <span class="text-subtitle-1 font-weight-bold text-secondary">
            新增廠商退貨單（送出即過帳）
          </span>
          <v-tooltip text="關閉" location="bottom">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-close"
                variant="text"
                size="small"
                :disabled="createAction.loading.value"
                @click="createDialogOpen = false"
              />
            </template>
          </v-tooltip>
        </v-card-title>

        <v-form @submit.prevent="submitCreateReturn">
          <v-card-text class="pa-4">
            <v-row dense class="mb-3">
              <v-col cols="12" md="4">
                <v-autocomplete
                  v-model="createForm.supplierId"
                  label="退貨廠商 *"
                  :items="supplierOptions"
                  item-title="label"
                  item-value="id"
                  :error-messages="createErrors.supplierId"
                />
              </v-col>
              <v-col cols="12" md="3">
                <v-text-field
                  v-model="createForm.returnedDate"
                  label="退貨日期（台灣）*"
                  type="date"
                  :error-messages="createErrors.returnedDate"
                />
              </v-col>
              <v-col cols="12" md="5">
                <v-text-field
                  v-model="createForm.note"
                  label="退貨原因 / 備註（選填）"
                  :error-messages="createErrors.note"
                />
              </v-col>
            </v-row>

            <div class="d-flex align-center justify-space-between mb-2">
              <div class="text-subtitle-2 font-weight-bold text-secondary">
                退貨明細（共 {{ createForm.items.length }} 筆）
              </div>
              <v-btn variant="tonal" color="primary" size="small" prepend-icon="mdi-plus" @click="addCreateRow">
                新增列
              </v-btn>
            </div>

            <v-alert v-if="createErrors.items" type="error" class="mb-3">
              {{ createErrors.items }}
            </v-alert>

            <div class="d-flex flex-column ga-2">
              <v-card
                v-for="(row, index) in createForm.items"
                :key="row.key"
                class="pa-3"
                color="background"
              >
                <v-row dense align="start">
                  <v-col cols="12" md="5">
                    <CommonSkuSearchSelect
                      v-model="row.skuId"
                      :supplier-id="createForm.supplierId"
                      :initial-item="row.selectedSku"
                      label="選擇退貨 SKU *"
                      :error-messages="createRowErrors[index]?.skuId"
                      @select="(item) => handleSkuSelect(index, item)"
                    />
                    <div v-if="row.skuId" class="text-caption text-medium-emphasis mt-1 tabular-nums">
                      目前庫存：<strong>{{ row.currentOnHand }}</strong> 件
                      ｜現行均價：<strong class="mono-code">{{ formatUnitCost(row.currentAvgCost) }}</strong>
                    </div>
                  </v-col>
                  <v-col cols="6" md="2">
                    <v-text-field
                      v-model.number="row.quantity"
                      label="退貨數量 *"
                      type="number"
                      min="1"
                      step="1"
                      :error-messages="createRowErrors[index]?.quantity"
                    />
                  </v-col>
                  <v-col cols="6" md="3">
                    <v-text-field
                      v-model="row.refundAmount"
                      label="廠商實際退還儲值金 *"
                      type="number"
                      min="0"
                      step="0.01"
                      :error-messages="createRowErrors[index]?.refundAmount"
                    />
                  </v-col>
                  <v-col cols="12" md="2" class="d-flex align-center justify-space-between pt-1">
                    <div class="text-right flex-grow-1 pr-2">
                      <div class="text-caption text-medium-emphasis">預估扣減成本</div>
                      <div class="tabular-nums font-weight-bold text-secondary">
                        {{ formatCurrency(calcRowDeductedCost(row), 2) }}
                      </div>
                    </div>
                    <v-tooltip text="移除列" location="top">
                      <template #activator="{ props: tooltipProps }">
                        <v-btn
                          v-bind="tooltipProps"
                          icon="mdi-delete-outline"
                          variant="text"
                          color="error"
                          size="small"
                          :disabled="createForm.items.length <= 1"
                          @click="removeCreateRow(index)"
                        />
                      </template>
                    </v-tooltip>
                  </v-col>
                </v-row>
              </v-card>
            </div>

            <!-- Estimated Cost & Variance Summary -->
            <v-card class="pa-3 mt-4" color="background">
              <v-row dense class="tabular-nums">
                <v-col cols="12" sm="4">
                  <div class="text-caption text-medium-emphasis">預估扣減庫存總成本</div>
                  <div class="text-subtitle-1 font-weight-bold text-secondary">
                    {{ formatCurrency(estimatedDeductedTotal, 2) }}
                  </div>
                </v-col>
                <v-col cols="12" sm="4">
                  <div class="text-caption text-medium-emphasis">退還廠商儲值金總額</div>
                  <div class="text-subtitle-1 font-weight-bold text-primary">
                    {{ formatCurrency(estimatedRefundTotal, 2) }}
                  </div>
                </v-col>
                <v-col cols="12" sm="4">
                  <div class="text-caption text-medium-emphasis">預估退貨價差（退還 - 扣減成本）</div>
                  <div
                    class="text-subtitle-1 font-weight-bold"
                    :class="estimatedVariance > 0 ? 'text-success' : estimatedVariance < 0 ? 'text-error' : 'text-secondary'"
                  >
                    {{ estimatedVariance > 0 ? '+' : '' }}{{ formatCurrency(estimatedVariance, 2) }}
                  </div>
                </v-col>
              </v-row>
            </v-card>
          </v-card-text>

          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="createAction.loading.value" @click="createDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              prepend-icon="mdi-check-circle-outline"
              :loading="createAction.loading.value"
              :disabled="createAction.loading.value"
            >
              確認過帳
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup lang="ts">
import type { PageResponse } from '~/types/api'
import type { SkuLookupItem } from '~/types/catalog'
import type { InventoryOverviewItem } from '~/types/inventory'
import type { CreatePurchaseReturnRequest, PurchaseReturnResponse } from '~/types/purchasing'
import { createPurchaseReturnSchema } from '~/schemas/purchasing'
import { apiRequest } from '~/utils/apiClient'
import {
  formatCurrency,
  formatDate,
  formatUnitCost,
  getTodayTaipeiDate,
  toTaipeiOffsetDateTime,
} from '~/utils/formatters'

interface CreateReturnRow {
  key: number
  skuId: number | null
  selectedSku: SkuLookupItem | null
  currentOnHand: number
  currentAvgCost: number
  quantity: number
  refundAmount: string | number
}

const masterCache = useMasterCacheStore()
const uiStore = useUiStore()

const supplierOptions = computed(() =>
  masterCache.activeSuppliers.map((s) => ({
    id: s.id,
    label: `${s.supplierCode} — ${s.name}`,
  })),
)

const supplierFilter = ref<number | null>(null)
const keyword = ref<string | null>('')
const startDate = ref<string | null>('')
const endDate = ref<string | null>('')

const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<PurchaseReturnResponse[]>([])
const expanded = ref<readonly string[]>([])
const tableLoading = ref(false)

const headers = [
  { title: '退貨單號', key: 'returnNo', sortable: false },
  { title: '廠商', key: 'supplierName', sortable: false },
  { title: '退貨日期', key: 'returnedAt', sortable: false },
  { title: '扣減庫存成本', key: 'deductedInventoryCost', sortable: false, align: 'end' as const },
  { title: '退還儲值金', key: 'creditRefundAmount', sortable: false, align: 'end' as const },
  { title: '退貨價差', key: 'varianceAmount', sortable: false, align: 'end' as const },
  { title: '狀態', key: 'status', sortable: false },
  { title: '備註', key: 'note', sortable: false },
]

async function fetchReturns() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<PurchaseReturnResponse>>('/api/v1/purchase-returns', {
      query: {
        supplierId: supplierFilter.value ?? undefined,
        keyword: (keyword.value ?? '').trim() || undefined,
        startDate: (startDate.value ?? '').trim() || undefined,
        endDate: (endDate.value ?? '').trim() || undefined,
        page: page.value,
        size: itemsPerPage.value,
      },
    })
    items.value = res.items
    totalElements.value = res.totalElements
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入廠商退貨單失敗')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchReturns()
}

function triggerSearch() {
  page.value = 1
  void fetchReturns()
}

function resetFilters() {
  supplierFilter.value = null
  keyword.value = ''
  startDate.value = ''
  endDate.value = ''
  triggerSearch()
}

// Create Dialog
const createDialogOpen = ref(false)
const createAction = useAsyncAction()
let rowKeySeq = 1

const createForm = reactive<{
  supplierId: number | null
  returnedDate: string
  note: string
  items: CreateReturnRow[]
}>({
  supplierId: null,
  returnedDate: getTodayTaipeiDate(),
  note: '',
  items: [],
})

const createErrors = reactive<{
  supplierId?: string
  returnedDate?: string
  note?: string
  items?: string
}>({})

const createRowErrors = ref<Record<number, {
  skuId?: string
  quantity?: string
  refundAmount?: string
}>>({})

function openCreateDialog() {
  createForm.supplierId = supplierFilter.value ?? null
  createForm.returnedDate = getTodayTaipeiDate()
  createForm.note = ''
  createForm.items = [
    {
      key: rowKeySeq++,
      skuId: null,
      selectedSku: null,
      currentOnHand: 0,
      currentAvgCost: 0,
      quantity: 1,
      refundAmount: 0,
    },
  ]
  createErrors.supplierId = undefined
  createErrors.returnedDate = undefined
  createErrors.note = undefined
  createErrors.items = undefined
  createRowErrors.value = {}
  createDialogOpen.value = true
}

function addCreateRow() {
  createForm.items.push({
    key: rowKeySeq++,
    skuId: null,
    selectedSku: null,
    currentOnHand: 0,
    currentAvgCost: 0,
    quantity: 1,
    refundAmount: 0,
  })
}

function removeCreateRow(index: number) {
  if (createForm.items.length <= 1) return
  createForm.items.splice(index, 1)
}

async function handleSkuSelect(index: number, sku: SkuLookupItem | null) {
  const row = createForm.items[index]
  if (!row) return
  row.selectedSku = sku
  row.currentOnHand = 0
  row.currentAvgCost = 0
  if (!sku) return

  try {
    const invPage = await apiRequest<PageResponse<InventoryOverviewItem>>('/api/v1/inventories', {
      query: { keyword: sku.internalSkuCode, page: 1, size: 10 },
    })
    const matched = invPage.items.find((inv) => inv.skuId === sku.skuId)
    if (matched) {
      row.currentOnHand = matched.onHand
      row.currentAvgCost = matched.avgUnitCost
      const suggestedRefund = Math.round((Number(row.quantity) || 1) * matched.avgUnitCost * 100) / 100
      if (Number(row.refundAmount) === 0) {
        row.refundAmount = suggestedRefund
      }
    }
  }
  catch {
    // Non-blocking preview fetch
  }
}

function calcRowDeductedCost(row: CreateReturnRow): number {
  const qty = Number(row.quantity) || 0
  return Math.round(qty * row.currentAvgCost * 100) / 100
}

const estimatedDeductedTotal = computed(() =>
  createForm.items.reduce((sum, r) => sum + calcRowDeductedCost(r), 0),
)

const estimatedRefundTotal = computed(() =>
  createForm.items.reduce((sum, r) => sum + (Number(r.refundAmount) || 0), 0),
)

const estimatedVariance = computed(() =>
  Math.round((estimatedRefundTotal.value - estimatedDeductedTotal.value) * 100) / 100,
)

async function submitCreateReturn() {
  createErrors.supplierId = undefined
  createErrors.returnedDate = undefined
  createErrors.note = undefined
  createErrors.items = undefined
  createRowErrors.value = {}

  const parsed = createPurchaseReturnSchema.safeParse({
    supplierId: createForm.supplierId,
    returnedDate: createForm.returnedDate,
    note: createForm.note || null,
    items: createForm.items.map((r) => ({
      skuId: r.skuId,
      quantity: r.quantity,
      refundAmount: r.refundAmount,
    })),
  })

  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      if (issue.path[0] === 'supplierId') createErrors.supplierId = issue.message
      else if (issue.path[0] === 'returnedDate') createErrors.returnedDate = issue.message
      else if (issue.path[0] === 'note') createErrors.note = issue.message
      else if (issue.path[0] === 'items' && typeof issue.path[1] === 'number') {
        const idx = issue.path[1]
        const field = String(issue.path[2] || 'skuId') as 'skuId' | 'quantity' | 'refundAmount'
        createRowErrors.value[idx] = {
          ...(createRowErrors.value[idx] || {}),
          [field]: issue.message,
        }
      }
      else if (issue.path[0] === 'items') {
        createErrors.items = issue.message
      }
    }
    return
  }

  const payload: CreatePurchaseReturnRequest = {
    supplierId: parsed.data.supplierId,
    returnedAt: toTaipeiOffsetDateTime(parsed.data.returnedDate),
    note: parsed.data.note || null,
    items: parsed.data.items.map((item) => ({
      skuId: item.skuId,
      quantity: item.quantity,
      refundAmount: item.refundAmount,
    })),
  }

  const created = await createAction.execute(
    () => apiRequest<PurchaseReturnResponse>('/api/v1/purchase-returns', {
      method: 'POST',
      body: payload,
    }),
    {
      fullScreenOverlay: true,
      overlayMessage: '廠商退貨單過帳與儲值金入帳中...',
      successMessage: '廠商退貨單已過帳，退還金額已轉入廠商儲值金帳本',
    },
  )

  if (created) {
    createDialogOpen.value = false
    await fetchReturns()
  }
}

onMounted(() => {
  void masterCache.fetchActiveSuppliers()
})
</script>
