<template>
  <div>
    <!-- Page Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">銷貨退回驗收</h1>
      <v-btn variant="outlined" color="secondary" prepend-icon="mdi-format-list-bulleted-square" to="/sales/orders">
        銷售訂單
      </v-btn>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="4" md="2">
          <v-select
            v-model="statusFilter"
            label="狀態"
            :items="SALES_RETURN_STATUS_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="8" md="3">
          <v-text-field
            v-model="keyword"
            label="銷退單號 / 訂單編號"
            prepend-inner-icon="mdi-magnify"
            clearable
            @keyup.enter="triggerSearch"
            @click:clear="triggerSearch"
          />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field v-model="startDate" label="起日" type="date" clearable />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field v-model="endDate" label="迄日" type="date" clearable />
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

    <!-- Sales Returns Table -->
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
          <span class="mono-code font-weight-bold text-secondary text-no-wrap">{{ item.returnNo }}</span>
        </template>

        <template #item.platformOrderNo="{ item }">
          <span class="mono-code text-primary text-no-wrap">{{ item.platformOrderNo }}</span>
        </template>

        <template #item.status="{ item }">
          <v-chip
            :color="getSalesReturnStatusMeta(item.status).color"
            variant="tonal"
            size="x-small"
            class="text-no-wrap"
          >
            {{ getSalesReturnStatusMeta(item.status).label }}
          </v-chip>
        </template>

        <template #item.qtySummary="{ item }">
          <div class="tabular-nums text-caption text-no-wrap">
            退 <strong>{{ item.totalReturnQty }}</strong>
            <template v-if="item.status === 'COMPLETED'">
              （良 <span class="text-success font-weight-bold">{{ item.totalGoodQty }}</span>
              / 瑕 <span class="text-error font-weight-bold">{{ item.totalDefectiveQty }}</span>）
            </template>
          </div>
        </template>

        <template #item.createdAt="{ item }">
          <span class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(item.createdAt) }}</span>
        </template>

        <template #item.inspectedAt="{ item }">
          <div v-if="item.inspectedAt" class="tabular-nums text-caption text-no-wrap">
            <div>{{ formatDateTime(item.inspectedAt) }}</div>
            <div class="text-medium-emphasis">{{ item.inspectedByName }}</div>
          </div>
          <span v-else class="text-caption text-medium-emphasis text-no-wrap">—</span>
        </template>

        <template #item.actions="{ item }">
          <v-btn
            v-if="item.status === 'PENDING_INSPECTION'"
            color="warning"
            variant="flat"
            size="small"
            class="text-no-wrap"
            prepend-icon="mdi-clipboard-check-outline"
            @click="openInspectDialog(item)"
          >
            驗收
          </v-btn>
          <span v-else class="text-caption text-success font-weight-medium text-no-wrap">已結案</span>
        </template>

        <template #expanded-row="{ columns, item }">
          <tr>
            <td :colspan="columns.length" class="bg-grey-lighten-5 pa-3">
              <div class="text-caption font-weight-bold text-secondary mb-2">
                銷退商品明細（{{ item.returnNo }}）
              </div>
              <v-table density="compact" class="erp-border rounded bg-surface">
                <thead>
                  <tr>
                    <th>內部 SKU</th>
                    <th>品名 / 規格</th>
                    <th class="text-right">退回數</th>
                    <th class="text-right">良品數</th>
                    <th class="text-right">瑕疵數</th>
                    <th>瑕疵品處置</th>
                    <th class="text-right">原銷售單位成本</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="detail in item.items" :key="detail.id">
                    <td class="mono-code font-weight-medium">{{ detail.internalSkuCode }}</td>
                    <td>{{ detail.spuName }}（{{ detail.color }} / {{ detail.size }}）</td>
                    <td class="text-right tabular-nums font-weight-bold">{{ detail.returnQty }}</td>
                    <td class="text-right tabular-nums text-success font-weight-bold">{{ detail.goodQty }}</td>
                    <td class="text-right tabular-nums text-error font-weight-bold">{{ detail.defectiveQty }}</td>
                    <td>
                      <v-chip
                        v-if="detail.defectiveDisposition"
                        size="x-small"
                        variant="tonal"
                        :color="getDefectiveDispositionMeta(detail.defectiveDisposition).color"
                      >
                        {{ getDefectiveDispositionMeta(detail.defectiveDisposition).label }}
                      </v-chip>
                      <span v-else class="text-caption text-medium-emphasis">—</span>
                    </td>
                    <td class="text-right mono-code">{{ formatUnitCost(detail.originalUnitCost) }}</td>
                  </tr>
                </tbody>
              </v-table>
            </td>
          </tr>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Inspect Sales Return Dialog -->
    <v-dialog v-model="inspectDialogOpen" max-width="960" persistent scrollable>
      <v-card color="surface">
        <v-card-title class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <div class="d-flex align-center ga-2">
            <span class="text-subtitle-1 font-weight-bold text-secondary">執行銷貨退回驗收</span>
            <span v-if="inspectTarget" class="mono-code text-primary font-weight-bold">
              {{ inspectTarget.returnNo }}
            </span>
          </div>
          <v-tooltip text="關閉" location="bottom">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-close"
                variant="text"
                size="small"
                :disabled="inspectAction.loading.value"
                @click="inspectDialogOpen = false"
              />
            </template>
          </v-tooltip>
        </v-card-title>

        <v-form @submit.prevent="submitInspection">
          <v-card-text class="pa-4">
            <div class="d-flex flex-column ga-2 mb-4">
              <v-card
                v-for="(row, index) in inspectRows"
                :key="row.itemId"
                class="pa-3"
                color="background"
              >
                <v-row dense align="center">
                  <v-col cols="12" md="4">
                    <div class="mono-code font-weight-bold text-secondary">{{ row.internalSkuCode }}</div>
                    <div class="text-caption text-medium-emphasis">
                      {{ row.spuName }}（{{ row.color }} / {{ row.size }}）
                    </div>
                    <div class="text-caption text-medium-emphasis tabular-nums mt-1">
                      應驗收退回數：<strong class="text-primary">{{ row.returnQty }}</strong> 件
                      ｜原銷售成本：<span class="mono-code">{{ formatUnitCost(row.originalUnitCost) }}</span>
                    </div>
                  </v-col>
                  <v-col cols="6" md="2">
                    <v-text-field
                      v-model.number="row.goodQty"
                      label="良品數 *"
                      type="number"
                      min="0"
                      :max="row.returnQty"
                      step="1"
                      :error-messages="inspectRowErrors[index]?.goodQty"
                      @update:model-value="syncDefectiveFromGood(index)"
                    />
                  </v-col>
                  <v-col cols="6" md="2">
                    <v-text-field
                      v-model.number="row.defectiveQty"
                      label="瑕疵數 *"
                      type="number"
                      min="0"
                      :max="row.returnQty"
                      step="1"
                      :error-messages="inspectRowErrors[index]?.defectiveQty"
                    />
                  </v-col>
                  <v-col cols="12" md="4">
                    <v-select
                      v-model="row.defectiveDisposition"
                      :label="row.defectiveQty > 0 ? '瑕疵處置 *' : '瑕疵處置（無瑕疵免填）'"
                      :items="DEFECTIVE_DISPOSITION_OPTIONS"
                      item-title="title"
                      item-value="value"
                      :disabled="row.defectiveQty <= 0"
                      clearable
                      :error-messages="inspectRowErrors[index]?.defectiveDisposition"
                    />
                  </v-col>
                </v-row>
              </v-card>
            </div>

            <v-text-field
              v-model="inspectNote"
              label="驗收備註（選填）"
              placeholder="例如：包裝完整可再售 / 污漬報廢"
              :error-messages="inspectNoteError"
            />
          </v-card-text>

          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn
              variant="outlined"
              color="secondary"
              :disabled="inspectAction.loading.value"
              @click="inspectDialogOpen = false"
            >
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              prepend-icon="mdi-check-circle-outline"
              :loading="inspectAction.loading.value"
              :disabled="inspectAction.loading.value"
            >
              確認驗收
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup lang="ts">
import {
  DEFECTIVE_DISPOSITION_OPTIONS,
  SALES_RETURN_STATUS_FILTER_OPTIONS,
  getDefectiveDispositionMeta,
  getSalesReturnStatusMeta,
} from '~/constants/options'
import type { PageResponse } from '~/types/api'
import type {
  DefectiveDisposition,
  InspectSalesReturnRequest,
  SalesReturnResponse,
  SalesReturnStatus,
} from '~/types/sales'
import { inspectSalesReturnSchema } from '~/schemas/sales'
import { apiRequest } from '~/utils/apiClient'
import { formatDateTime, formatUnitCost } from '~/utils/formatters'

interface InspectRowState {
  itemId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  returnQty: number
  originalUnitCost: number
  goodQty: number
  defectiveQty: number
  defectiveDisposition: DefectiveDisposition | null
}

const uiStore = useUiStore()

// Default to PENDING_INSPECTION as specified
const statusFilter = ref<SalesReturnStatus | null>('PENDING_INSPECTION')
const keyword = ref<string | null>('')
const startDate = ref<string | null>('')
const endDate = ref<string | null>('')

const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SalesReturnResponse[]>([])
const expanded = ref<readonly string[]>([])
const tableLoading = ref(false)

const headers = [
  { title: '銷退單號', key: 'returnNo', sortable: false },
  { title: '通路訂單編號', key: 'platformOrderNo', sortable: false },
  { title: '狀態', key: 'status', sortable: false },
  { title: '數量摘要', key: 'qtySummary', sortable: false },
  { title: '建立時間', key: 'createdAt', sortable: false },
  { title: '驗收時間 / 人員', key: 'inspectedAt', sortable: false },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const },
]

async function fetchReturns() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<SalesReturnResponse>>('/api/v1/sales-returns', {
      query: {
        status: statusFilter.value ?? undefined,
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
    uiStore.notifyError(err instanceof Error ? err.message : '載入銷貨退回單失敗')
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
  statusFilter.value = 'PENDING_INSPECTION'
  keyword.value = ''
  startDate.value = ''
  endDate.value = ''
  triggerSearch()
}

// Inspect Dialog
const inspectDialogOpen = ref(false)
const inspectTarget = ref<SalesReturnResponse | null>(null)
const inspectRows = ref<InspectRowState[]>([])
const inspectNote = ref('')
const inspectNoteError = ref<string | undefined>(undefined)
const inspectRowErrors = ref<Record<number, {
  goodQty?: string
  defectiveQty?: string
  defectiveDisposition?: string
}>>({})
const inspectAction = useAsyncAction()

function openInspectDialog(sr: SalesReturnResponse) {
  inspectTarget.value = sr
  inspectNote.value = sr.note || ''
  inspectNoteError.value = undefined
  inspectRowErrors.value = {}
  inspectRows.value = sr.items.map((item) => ({
    itemId: item.id,
    internalSkuCode: item.internalSkuCode,
    spuName: item.spuName,
    color: item.color,
    size: item.size,
    returnQty: item.returnQty,
    originalUnitCost: item.originalUnitCost,
    goodQty: item.returnQty,
    defectiveQty: 0,
    defectiveDisposition: null,
  }))
  inspectDialogOpen.value = true
}

function syncDefectiveFromGood(index: number) {
  const row = inspectRows.value[index]
  if (!row) return
  const g = Number(row.goodQty)
  if (!Number.isNaN(g) && g >= 0 && g <= row.returnQty) {
    row.defectiveQty = row.returnQty - g
    if (row.defectiveQty === 0) {
      row.defectiveDisposition = null
    }
  }
}

async function submitInspection() {
  if (!inspectTarget.value) return
  inspectNoteError.value = undefined
  inspectRowErrors.value = {}

  const parsed = inspectSalesReturnSchema.safeParse({
    items: inspectRows.value.map((r) => ({
      itemId: r.itemId,
      returnQty: r.returnQty,
      goodQty: r.goodQty,
      defectiveQty: r.defectiveQty,
      defectiveDisposition: r.defectiveQty > 0 ? r.defectiveDisposition : null,
    })),
    note: inspectNote.value || null,
  })

  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      if (issue.path[0] === 'note') {
        inspectNoteError.value = issue.message
      }
      else if (issue.path[0] === 'items' && typeof issue.path[1] === 'number') {
        const idx = issue.path[1]
        const field = String(issue.path[2] || 'goodQty') as 'goodQty' | 'defectiveQty' | 'defectiveDisposition'
        inspectRowErrors.value[idx] = {
          ...(inspectRowErrors.value[idx] || {}),
          [field]: issue.message,
        }
      }
    }
    return
  }

  const payload: InspectSalesReturnRequest = {
    items: parsed.data.items.map((item) => ({
      itemId: item.itemId,
      goodQty: item.goodQty,
      defectiveQty: item.defectiveQty,
      defectiveDisposition: item.defectiveQty > 0 ? (item.defectiveDisposition ?? null) : null,
    })),
    note: parsed.data.note || null,
  }

  const updated = await inspectAction.execute(
    () => apiRequest<SalesReturnResponse>(`/api/v1/sales-returns/${inspectTarget.value!.id}/inspect`, {
      method: 'POST',
      body: payload,
    }),
    {
      fullScreenOverlay: true,
      overlayMessage: '銷貨退回驗收結案與良品庫存回沖中...',
      successMessage: `銷退單 ${inspectTarget.value.returnNo} 已完成驗收結案`,
    },
  )

  if (updated) {
    inspectDialogOpen.value = false
    await fetchReturns()
  }
}
</script>
