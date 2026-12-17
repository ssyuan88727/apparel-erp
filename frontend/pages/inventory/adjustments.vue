<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">盤點調整單</h1>
      <div class="d-flex align-center ga-2">
        <v-btn variant="outlined" color="secondary" prepend-icon="mdi-arrow-left" to="/inventory">
          即時庫存
        </v-btn>
        <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
          新增
        </v-btn>
      </div>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="4" md="2">
          <v-select
            v-model="reasonFilter"
            label="類型"
            :items="ADJUSTMENT_REASON_TYPE_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="4" md="3">
          <v-text-field
            v-model="keyword"
            label="單號 / 備註"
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

    <!-- Adjustments Table -->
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
        <template #item.adjustmentNo="{ item }">
          <span class="mono-code font-weight-bold text-secondary">{{ item.adjustmentNo }}</span>
        </template>

        <template #item.reasonType="{ item }">
          <v-chip :color="getAdjustmentReasonMeta(item.reasonType).color" variant="tonal" size="x-small">
            {{ getAdjustmentReasonMeta(item.reasonType).label }}
          </v-chip>
        </template>

        <template #item.itemCount="{ item }">
          <span class="tabular-nums">{{ item.items.length }} 項</span>
        </template>

        <template #item.adjustedAt="{ item }">
          <span class="tabular-nums text-caption">{{ formatDateTime(item.adjustedAt) }}</span>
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
                調整明細（{{ item.adjustmentNo }}）
              </div>
              <v-table density="compact" class="erp-border rounded bg-surface">
                <thead>
                  <tr>
                    <th>內部 SKU</th>
                    <th>品名 / 規格</th>
                    <th class="text-right">調整數量</th>
                    <th class="text-right">單位成本快照</th>
                    <th>明細備註</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="detail in item.items" :key="detail.id">
                    <td class="mono-code font-weight-medium">{{ detail.internalSkuCode }}</td>
                    <td>{{ detail.spuName }}（{{ detail.color }} / {{ detail.size }}）</td>
                    <td class="text-right tabular-nums font-weight-bold">
                      {{ item.reasonType === 'SURPLUS' ? `+${detail.quantity}` : `-${detail.quantity}` }}
                    </td>
                    <td class="text-right mono-code">{{ formatUnitCost(detail.unitCostSnapshot) }}</td>
                    <td class="text-caption text-medium-emphasis">{{ detail.note || '—' }}</td>
                  </tr>
                </tbody>
              </v-table>
            </td>
          </tr>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Create & Post Adjustment Dialog -->
    <v-dialog v-model="createDialogOpen" max-width="920" persistent scrollable>
      <v-card color="surface">
        <v-card-title class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <span class="text-subtitle-1 font-weight-bold text-secondary">
            新增盤點調整單（送出即過帳）
          </span>
          <v-tooltip text="關閉" location="bottom">
            <template #activator="{ props: tooltipProps }">
              <v-btn v-bind="tooltipProps" icon="mdi-close" variant="text" size="small" :disabled="postAction.loading.value" @click="createDialogOpen = false" />
            </template>
          </v-tooltip>
        </v-card-title>

        <v-form @submit.prevent="submitAdjustment">
          <v-card-text class="pa-4">
            <v-row dense class="mb-3">
              <v-col cols="12" md="4">
                <v-select
                  v-model="reasonType"
                  label="調整類型 *"
                  :items="ADJUSTMENT_REASON_TYPE_OPTIONS"
                  item-title="title"
                  item-value="value"
                  :error-messages="errors.reasonType"
                />
              </v-col>
              <v-col cols="12" md="4">
                <v-text-field
                  v-model="adjustedDate"
                  label="調整歸屬日期 *"
                  type="date"
                  :error-messages="errors.adjustedDate"
                />
              </v-col>
              <v-col cols="12" md="4">
                <v-text-field
                  v-model="note"
                  label="單據備註"
                  placeholder="例如：期初盤點開帳 / 倉庫實盤差異"
                  :error-messages="errors.note"
                />
              </v-col>
            </v-row>

            <div class="d-flex align-center justify-space-between mb-2">
              <div class="text-subtitle-2 font-weight-bold text-secondary">
                調整明細（共 {{ draftItems.length }} 筆）
              </div>
              <v-btn
                variant="tonal"
                color="primary"
                size="small"
                prepend-icon="mdi-plus"
                @click="addDraftRow"
              >
                新增列
              </v-btn>
            </div>

            <v-alert v-if="itemsRootError" type="error" class="mb-3">
              {{ itemsRootError }}
            </v-alert>

            <v-card
              v-for="(row, index) in draftItems"
              :key="row.rowId"
              class="pa-3 mb-2"
              color="background"
            >
              <v-row dense align="start">
                <v-col cols="12" md="5">
                  <CommonSkuSearchSelect
                    v-model="row.skuId"
                    label="選擇 SKU *"
                    :error-messages="getItemError(index, 'skuId')"
                    @select="(sku) => onRowSkuSelected(row, sku)"
                  />
                  <div v-if="row.stockLoaded" class="text-caption mt-1 d-flex align-center ga-2">
                    <span class="tabular-nums">
                      目前實際庫存：
                      <strong :class="row.currentOnHand === 0 ? 'text-warning' : 'text-secondary'">
                        {{ row.currentOnHand }}
                      </strong>
                    </span>
                    <span class="mono-code text-medium-emphasis">
                      現行均價：{{ formatUnitCost(row.currentAvgCost) }}
                    </span>
                  </div>
                </v-col>

                <v-col cols="6" md="2">
                  <v-text-field
                    v-model="row.quantity"
                    label="調整數量 *"
                    type="number"
                    min="1"
                    step="1"
                    class="tabular-nums"
                    :error-messages="getItemError(index, 'quantity')"
                  />
                </v-col>

                <v-col cols="6" md="2">
                  <v-text-field
                    v-model="row.unitCost"
                    :label="isUnitCostRequired(row) ? '單位成本 *' : '單位成本'"
                    type="number"
                    min="0"
                    step="0.0001"
                    class="mono-code"
                    :disabled="reasonType !== 'SURPLUS'"
                    :placeholder="reasonType !== 'SURPLUS' ? '自動帶入現行均價' : isUnitCostRequired(row) ? '庫存為 0 必填' : '選填'"
                    :error-messages="getItemError(index, 'unitCost')"
                  />
                </v-col>

                <v-col cols="10" md="2">
                  <v-text-field
                    v-model="row.note"
                    label="明細備註"
                    :error-messages="getItemError(index, 'note')"
                  />
                </v-col>

                <v-col cols="2" md="1" class="d-flex justify-end pt-1">
                  <v-tooltip text="移除列" location="top">
                    <template #activator="{ props: tooltipProps }">
                      <v-btn
                        v-bind="tooltipProps"
                        icon="mdi-delete-outline"
                        variant="text"
                        color="error"
                        size="small"
                        :disabled="draftItems.length <= 1"
                        @click="removeDraftRow(index)"
                      />
                    </template>
                  </v-tooltip>
                </v-col>
              </v-row>
            </v-card>
          </v-card-text>

          <v-card-actions class="px-4 py-3 justify-end" style="border-top: 1px solid #E2E8F0;">
            <v-btn variant="outlined" color="secondary" :disabled="postAction.loading.value" @click="createDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              prepend-icon="mdi-check-circle-outline"
              :loading="postAction.loading.value"
              :disabled="postAction.loading.value"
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
import { useForm } from 'vee-validate'
import { toTypedSchema } from '@vee-validate/zod'
import {
  ADJUSTMENT_REASON_TYPE_FILTER_OPTIONS,
  ADJUSTMENT_REASON_TYPE_OPTIONS,
  getAdjustmentReasonMeta,
} from '~/constants/options'
import { inventoryAdjustmentSchema } from '~/schemas/inventory'
import type { PageResponse } from '~/types/api'
import type { SkuLookupItem } from '~/types/catalog'
import type {
  AdjustmentReasonType,
  CreateInventoryAdjustmentRequest,
  InventoryAdjustmentResponse,
  InventoryOverviewItem,
} from '~/types/inventory'
import { apiRequest } from '~/utils/apiClient'
import {
  formatDateTime,
  formatUnitCost,
  getTodayTaipeiDate,
  toTaipeiOffsetDateTime,
} from '~/utils/formatters'

interface DraftAdjustmentRow {
  rowId: number
  skuId: number | null
  quantity: string
  unitCost: string
  currentOnHand: number
  currentAvgCost: number
  stockLoaded: boolean
  note: string
}

const headers = [
  { title: '調整單號', key: 'adjustmentNo', sortable: false },
  { title: '調整類型', key: 'reasonType', sortable: false, width: 120 },
  { title: '品項數', key: 'itemCount', sortable: false, width: 90 },
  { title: '調整時間', key: 'adjustedAt', sortable: false, width: 160 },
  { title: '備註', key: 'note', sortable: false },
  { title: '狀態', key: 'status', sortable: false, width: 96 },
]

const reasonFilter = ref<AdjustmentReasonType | null>(null)
const keyword = ref<string | null>('')
const startDate = ref<string | null>('')
const endDate = ref<string | null>('')
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<InventoryAdjustmentResponse[]>([])
const expanded = ref<string[]>([])
const tableLoading = ref(false)

const createDialogOpen = ref(false)
let nextRowId = 1
const draftItems = ref<DraftAdjustmentRow[]>([])

const postAction = useAsyncAction()
const uiStore = useUiStore()

async function fetchAdjustments() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<InventoryAdjustmentResponse>>(
      '/api/v1/inventory-adjustments',
      {
        query: {
          reasonType: reasonFilter.value ?? undefined,
          keyword: (keyword.value ?? '').trim() || undefined,
          startDate: (startDate.value ?? '').trim() || undefined,
          endDate: (endDate.value ?? '').trim() || undefined,
          page: page.value,
          size: itemsPerPage.value,
        },
      },
    )
    items.value = res.items
    totalElements.value = res.totalElements
  }
  catch (err: unknown) {
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入盤點調整單清單')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchAdjustments()
}

function triggerSearch() {
  page.value = 1
  void fetchAdjustments()
}

function resetFilters() {
  reasonFilter.value = null
  keyword.value = ''
  startDate.value = ''
  endDate.value = ''
  triggerSearch()
}

// Create form
const { defineField, errors, handleSubmit, setFieldValue, resetForm } = useForm({
  validationSchema: toTypedSchema(inventoryAdjustmentSchema),
  initialValues: {
    reasonType: 'SURPLUS' as AdjustmentReasonType,
    adjustedDate: getTodayTaipeiDate(),
    note: '',
    items: [] as Array<{
      skuId: number
      quantity: number
      unitCost: number | string | null
      currentOnHand: number
      note: string | null
    }>,
  },
})

const [reasonType] = defineField('reasonType')
const [adjustedDate] = defineField('adjustedDate')
const [note] = defineField('note')

function createEmptyRow(): DraftAdjustmentRow {
  return {
    rowId: nextRowId++,
    skuId: null,
    quantity: '1',
    unitCost: '',
    currentOnHand: 0,
    currentAvgCost: 0,
    stockLoaded: false,
    note: '',
  }
}

function openCreateDialog() {
  resetForm({
    values: {
      reasonType: 'SURPLUS',
      adjustedDate: getTodayTaipeiDate(),
      note: '',
      items: [],
    },
  })
  draftItems.value = [createEmptyRow()]
  createDialogOpen.value = true
}

function addDraftRow() {
  draftItems.value.push(createEmptyRow())
}

function removeDraftRow(index: number) {
  if (draftItems.value.length > 1) {
    draftItems.value.splice(index, 1)
  }
}

async function onRowSkuSelected(row: DraftAdjustmentRow, sku: SkuLookupItem | null) {
  if (!sku) {
    row.currentOnHand = 0
    row.currentAvgCost = 0
    row.stockLoaded = false
    return
  }
  try {
    const res = await apiRequest<PageResponse<InventoryOverviewItem>>('/api/v1/inventories', {
      query: {
        keyword: sku.internalSkuCode,
        page: 1,
        size: 10,
      },
    })
    const matched = res.items.find((item) => item.skuId === sku.skuId)
    if (matched) {
      row.currentOnHand = matched.onHand
      row.currentAvgCost = matched.avgUnitCost
      row.stockLoaded = true
    }
    else {
      row.currentOnHand = 0
      row.currentAvgCost = 0
      row.stockLoaded = true
    }
  }
  catch {
    row.currentOnHand = 0
    row.currentAvgCost = 0
    row.stockLoaded = false
  }
}

function isUnitCostRequired(row: DraftAdjustmentRow): boolean {
  return reasonType.value === 'SURPLUS' && row.stockLoaded && row.currentOnHand === 0
}

watch(
  draftItems,
  (rows) => {
    setFieldValue(
      'items',
      rows.map((r) => ({
        skuId: r.skuId ?? 0,
        quantity: Number(r.quantity),
        unitCost: reasonType.value === 'SURPLUS' ? (r.unitCost === '' ? null : Number(r.unitCost)) : null,
        currentOnHand: r.currentOnHand,
        note: r.note || null,
      })),
      false,
    )
  },
  { deep: true },
)

watch(reasonType, (newReason) => {
  if (newReason !== 'SURPLUS') {
    for (const row of draftItems.value) {
      row.unitCost = ''
    }
  }
})

const itemsRootError = computed(() => {
  const errRecord = errors.value as Record<string, string | undefined>
  return errRecord.items || null
})

function getItemError(index: number, field: string): string | undefined {
  const errRecord = errors.value as Record<string, string | undefined>
  return errRecord[`items[${index}].${field}`]
}

const submitAdjustment = handleSubmit(async (values) => {
  const payload: CreateInventoryAdjustmentRequest = {
    reasonType: values.reasonType,
    adjustedAt: toTaipeiOffsetDateTime(values.adjustedDate),
    note: values.note?.trim() || null,
    items: values.items.map((item) => ({
      skuId: item.skuId,
      quantity: item.quantity,
      unitCost: values.reasonType === 'SURPLUS' ? (item.unitCost ?? null) : null,
      note: item.note?.trim() || null,
    })),
  }

  const created = await postAction.execute(
    () =>
      apiRequest<InventoryAdjustmentResponse>('/api/v1/inventory-adjustments', {
        method: 'POST',
        body: payload,
      }),
    {
      fullScreenOverlay: true,
      overlayMessage: '盤點調整單過帳中，請稍候...',
      successMessage: '盤點調整單已成功過帳並更新庫存',
    },
  )

  if (created) {
    createDialogOpen.value = false
    page.value = 1
    await fetchAdjustments()
  }
})
</script>
