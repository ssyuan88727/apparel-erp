<template>
  <div>
    <!-- Page Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">銷售訂單查詢</h1>
      <v-btn color="primary" prepend-icon="mdi-file-excel-outline" to="/sales/import">
        報表匯入
      </v-btn>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="4" md="2">
          <v-select
            v-model="statusFilter"
            label="狀態"
            :items="SALES_ORDER_STATUS_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="8" md="3">
          <v-text-field
            v-model="orderNoKeyword"
            label="訂單編號"
            prepend-inner-icon="mdi-magnify"
            clearable
            @keyup.enter="triggerSearch"
            @click:clear="triggerSearch"
          />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field
            v-model="startDate"
            label="完成起日"
            type="date"
            clearable
          />
        </v-col>
        <v-col cols="6" sm="4" md="2">
          <v-text-field
            v-model="endDate"
            label="完成迄日"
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

    <!-- Orders Table -->
    <v-card color="surface">
      <v-data-table-server
        v-model:page="page"
        v-model:items-per-page="itemsPerPage"
        :headers="headers"
        :items="items"
        :items-length="totalElements"
        :loading="tableLoading"
        item-value="id"
        :items-per-page-options="[10, 20, 50, 100]"
        @update:options="onTableOptionsUpdate"
      >
        <template #item.platformOrderNo="{ item }">
          <button
            type="button"
            class="mono-code font-weight-bold text-primary text-decoration-underline bg-transparent border-0 pa-0 cursor-pointer text-no-wrap"
            @click="openDetailDrawer(item.id)"
          >
            {{ item.platformOrderNo }}
          </button>
        </template>

        <template #item.status="{ item }">
          <v-chip :color="getSalesOrderStatusMeta(item.status).color" variant="tonal" size="x-small" class="text-no-wrap">
            {{ getSalesOrderStatusMeta(item.status).label }}
          </v-chip>
        </template>

        <template #item.completedAt="{ item }">
          <span class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(item.completedAt) }}</span>
        </template>

        <template #item.qtySummary="{ item }">
          <span class="tabular-nums text-no-wrap">
            {{ item.totalQuantity }} 件
            <span v-if="item.totalReturnedQuantity > 0" class="text-warning font-weight-bold ml-1">
              (退 {{ item.totalReturnedQuantity }})
            </span>
          </span>
        </template>

        <template #item.productTotalAmount="{ item }">
          <span class="tabular-nums font-weight-medium text-no-wrap">{{ formatCurrency(item.productTotalAmount, 2) }}</span>
        </template>

        <template #item.totalCogs="{ item }">
          <span class="tabular-nums text-secondary text-no-wrap">
            {{ item.totalCogs !== null ? formatCurrency(item.totalCogs, 2) : '未認列' }}
          </span>
        </template>

        <template #item.grossProfit="{ item }">
          <span
            v-if="item.grossProfit !== null"
            class="tabular-nums font-weight-bold text-no-wrap"
            :class="item.grossProfit >= 0 ? 'text-success' : 'text-error'"
          >
            {{ formatCurrency(item.grossProfit, 2) }}
          </span>
          <span v-else class="text-caption text-medium-emphasis text-no-wrap">未認列</span>
        </template>

        <template #item.actions="{ item }">
          <v-tooltip text="檢視明細" location="top">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-eye-outline"
                variant="text"
                color="primary"
                size="small"
                @click="openDetailDrawer(item.id)"
              />
            </template>
          </v-tooltip>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Order Detail Drawer -->
    <v-navigation-drawer
      v-model="drawerOpen"
      location="right"
      temporary
      width="720"
      color="surface"
      style="max-width: calc(100vw - 24px); z-index: 2400;"
    >
      <div class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
        <div class="d-flex align-center ga-2">
          <span class="text-subtitle-1 font-weight-bold text-secondary">銷售訂單明細快照</span>
          <span v-if="selectedOrder" class="mono-code text-primary font-weight-bold">
            {{ selectedOrder.platformOrderNo }}
          </span>
        </div>
        <v-tooltip text="關閉" location="bottom">
          <template #activator="{ props: tooltipProps }">
            <v-btn v-bind="tooltipProps" icon="mdi-close" variant="text" size="small" @click="drawerOpen = false" />
          </template>
        </v-tooltip>
      </div>

      <div class="pa-4">
        <div v-if="detailLoading" class="d-flex justify-center py-8">
          <v-progress-circular indeterminate color="primary" />
        </div>

        <template v-else-if="selectedOrder">
          <!-- Header Status & Dates -->
          <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-3">
            <v-chip :color="getSalesOrderStatusMeta(selectedOrder.status).color" variant="tonal" size="small">
              {{ getSalesOrderStatusMeta(selectedOrder.status).label }}
            </v-chip>
            <div class="text-caption text-medium-emphasis tabular-nums">
              成立：{{ formatDateTime(selectedOrder.orderCreatedAt) }}
              ｜完成（認列基準）：<strong class="text-secondary">{{ formatDateTime(selectedOrder.completedAt) }}</strong>
            </div>
          </div>

          <!-- Financial Breakdown Card -->
          <v-card class="pa-3 mb-4" color="background">
            <div class="text-caption font-weight-bold text-secondary mb-2">
              費用、成本與毛利明細（訂單完成後認列）
            </div>

            <v-table density="compact" class="bg-transparent">
              <tbody>
                <tr>
                  <td class="text-body-2 font-weight-medium">商品總價（營收基準）</td>
                  <td class="text-right tabular-nums font-weight-bold text-secondary">
                    {{ formatCurrency(selectedOrder.productTotalAmount, 2) }}
                  </td>
                </tr>
                <tr>
                  <td class="text-body-2 text-medium-emphasis">
                    買家支付運費
                    <v-chip size="x-small" variant="tonal" color="secondary" class="ml-1">
                      代收轉付・不計入毛利
                    </v-chip>
                  </td>
                  <td class="text-right tabular-nums text-medium-emphasis">
                    {{ formatCurrency(selectedOrder.buyerShippingFee, 2) }}
                  </td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 賣家優惠券折抵</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.sellerVoucher, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 賣家負擔平台回饋金</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.sellerCoinCashback, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 成交手續費</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.transactionFee, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 平台服務費</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.serviceFee, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 金流處理費</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.paymentProcessingFee, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-caption text-medium-emphasis">(-) 退貨運費</td>
                  <td class="text-right tabular-nums text-error">-{{ formatCurrency(selectedOrder.returnShippingFee, 2) }}</td>
                </tr>
                <tr>
                  <td class="text-body-2 font-weight-medium">(-) 鎖定銷貨成本（Total COGS）</td>
                  <td class="text-right tabular-nums font-weight-bold text-secondary">
                    {{ selectedOrder.totalCogs !== null ? `-${formatCurrency(selectedOrder.totalCogs, 2)}` : '尚未認列' }}
                  </td>
                </tr>
                <tr style="border-top: 2px solid #CBD5E1;">
                  <td class="text-subtitle-2 font-weight-bold text-secondary">單筆鎖定毛利（Gross Profit）</td>
                  <td
                    class="text-right text-subtitle-1 tabular-nums font-weight-bold"
                    :class="selectedOrder.grossProfit === null ? 'text-medium-emphasis' : selectedOrder.grossProfit >= 0 ? 'text-success' : 'text-error'"
                  >
                    {{ selectedOrder.grossProfit !== null ? formatCurrency(selectedOrder.grossProfit, 2) : '尚未認列' }}
                  </td>
                </tr>
              </tbody>
            </v-table>
          </v-card>

          <!-- Order Items -->
          <div class="text-subtitle-2 font-weight-bold text-secondary mb-2">
            訂單商品明細（{{ selectedOrder.items.length }} 項）
          </div>
          <v-table density="compact" class="erp-border rounded mb-4">
            <thead>
              <tr>
                <th>內部 SKU / 品名</th>
                <th class="text-right">訂購 / 退貨</th>
                <th class="text-right">成交單價</th>
                <th class="text-right">鎖定單位成本</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in selectedOrder.items" :key="item.id">
                <td>
                  <div class="mono-code font-weight-bold text-secondary">{{ item.internalSkuCode }}</div>
                  <div class="text-caption text-medium-emphasis">
                    {{ item.spuName }}（{{ item.color }} / {{ item.size }}）
                  </div>
                  <div class="mono-code text-caption text-medium-emphasis">
                    通路編碼：{{ item.shopeeItemModelCode }}
                  </div>
                </td>
                <td class="text-right tabular-nums">
                  <span class="font-weight-bold">{{ item.quantity }}</span>
                  <span v-if="item.returnedQuantity > 0" class="text-warning font-weight-bold ml-1">
                    / 退 {{ item.returnedQuantity }}
                  </span>
                </td>
                <td class="text-right tabular-nums">{{ formatCurrency(item.unitPrice, 2) }}</td>
                <td class="text-right mono-code">
                  {{ item.unitCostSnapshot !== null ? formatUnitCost(item.unitCostSnapshot) : '—' }}
                </td>
              </tr>
            </tbody>
          </v-table>

          <!-- Linked Sales Returns -->
          <div class="text-subtitle-2 font-weight-bold text-secondary mb-2">
            關聯銷貨退回單（{{ selectedOrder.salesReturns.length }} 筆）
          </div>
          <div v-if="selectedOrder.salesReturns.length === 0" class="text-caption text-medium-emphasis">
            無關聯銷貨退回單
          </div>
          <div v-else class="d-flex flex-column ga-2">
            <v-card
              v-for="sr in selectedOrder.salesReturns"
              :key="sr.id"
              class="pa-3"
              color="background"
            >
              <div class="d-flex align-center justify-space-between mb-1">
                <span class="mono-code font-weight-bold text-secondary">{{ sr.returnNo }}</span>
                <v-chip
                  :color="getSalesReturnStatusMeta(sr.status).color"
                  variant="tonal"
                  size="x-small"
                >
                  {{ getSalesReturnStatusMeta(sr.status).label }}
                </v-chip>
              </div>
              <div class="text-caption text-medium-emphasis tabular-nums">
                退回總數：<strong>{{ sr.totalReturnQty }}</strong>
                ｜良品：<strong>{{ sr.totalGoodQty }}</strong>
                ｜瑕疵：<strong>{{ sr.totalDefectiveQty }}</strong>
                <template v-if="sr.inspectedAt">
                  ｜驗收時間：{{ formatDateTime(sr.inspectedAt) }}（{{ sr.inspectedByName }}）
                </template>
              </div>
              <div v-if="sr.status === 'PENDING_INSPECTION'" class="mt-2">
                <v-btn size="small" color="warning" variant="tonal" to="/sales/returns">
                  前往執行驗收
                </v-btn>
              </div>
            </v-card>
          </div>
        </template>
      </div>
    </v-navigation-drawer>
  </div>
</template>

<script setup lang="ts">
import {
  SALES_ORDER_STATUS_FILTER_OPTIONS,
  getSalesOrderStatusMeta,
  getSalesReturnStatusMeta,
} from '~/constants/options'
import type { PageResponse } from '~/types/api'
import type {
  SalesOrderDetailResponse,
  SalesOrderStatus,
  SalesOrderSummaryResponse,
} from '~/types/sales'
import { apiRequest } from '~/utils/apiClient'
import { formatCurrency, formatDateTime, formatUnitCost } from '~/utils/formatters'

const uiStore = useUiStore()

const statusFilter = ref<SalesOrderStatus | null>(null)
const orderNoKeyword = ref<string | null>('')
const startDate = ref<string | null>('')
const endDate = ref<string | null>('')

const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SalesOrderSummaryResponse[]>([])
const tableLoading = ref(false)

const headers = [
  { title: '通路訂單編號', key: 'platformOrderNo', sortable: false },
  { title: '狀態', key: 'status', sortable: false },
  { title: '完成時間', key: 'completedAt', sortable: false },
  { title: '件數', key: 'qtySummary', sortable: false, align: 'end' as const },
  { title: '商品總價', key: 'productTotalAmount', sortable: false, align: 'end' as const },
  { title: '銷貨成本', key: 'totalCogs', sortable: false, align: 'end' as const },
  { title: '毛利', key: 'grossProfit', sortable: false, align: 'end' as const },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

async function fetchSalesOrders() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<SalesOrderSummaryResponse>>('/api/v1/sales-orders', {
      query: {
        status: statusFilter.value ?? undefined,
        platformOrderNo: (orderNoKeyword.value ?? '').trim() || undefined,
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
    uiStore.notifyError(err instanceof Error ? err.message : '載入銷售訂單失敗')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchSalesOrders()
}

function triggerSearch() {
  page.value = 1
  void fetchSalesOrders()
}

function resetFilters() {
  statusFilter.value = null
  orderNoKeyword.value = ''
  startDate.value = ''
  endDate.value = ''
  triggerSearch()
}

// Detail Drawer
const drawerOpen = ref(false)
const detailLoading = ref(false)
const selectedOrder = ref<SalesOrderDetailResponse | null>(null)

async function openDetailDrawer(orderId: number) {
  drawerOpen.value = true
  detailLoading.value = true
  selectedOrder.value = null
  try {
    selectedOrder.value = await apiRequest<SalesOrderDetailResponse>(`/api/v1/sales-orders/${orderId}`)
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入銷售訂單明細失敗')
  }
  finally {
    detailLoading.value = false
  }
}
</script>
