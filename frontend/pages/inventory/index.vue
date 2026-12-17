<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">即時庫存總覽</h1>
      <v-btn
        color="primary"
        prepend-icon="mdi-clipboard-edit-outline"
        to="/inventory/adjustments"
      >
        盤點調整單
      </v-btn>
    </div>

    <!-- Filter Bar -->
    <v-card class="pa-3 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" sm="5" md="4">
          <v-text-field
            v-model="keyword"
            label="SKU / 款號 / 品名"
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
        <v-col cols="auto">
          <v-switch
            v-model="shortageOnly"
            label="僅看缺口"
            color="error"
            class="mx-2"
            @update:model-value="onShortageToggle"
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

    <!-- Inventory Overview Table -->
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

        <template #item.internalSkuCode="{ item }">
          <div class="d-flex align-center ga-1">
            <span class="mono-code font-weight-bold text-secondary">{{ item.internalSkuCode }}</span>
            <v-chip v-if="!item.skuActive" size="x-small" color="secondary" variant="tonal">
              停用
            </v-chip>
          </div>
          <div class="text-caption text-medium-emphasis">
            {{ item.spuName }}（{{ item.color }} / {{ item.size }}）
          </div>
        </template>

        <template #item.onHand="{ item }">
          <span class="tabular-nums font-weight-medium">{{ formatNumber(item.onHand) }}</span>
        </template>

        <template #item.reserved="{ item }">
          <span class="tabular-nums text-medium-emphasis">{{ formatNumber(item.reserved) }}</span>
        </template>

        <template #item.available="{ item }">
          <div class="d-flex align-center justify-end ga-1">
            <v-chip
              v-if="item.available < 0"
              color="error"
              variant="tonal"
              size="x-small"
              prepend-icon="mdi-alert-circle-outline"
            >
              缺口
            </v-chip>
            <span
              class="tabular-nums font-weight-bold"
              :class="item.available < 0 ? 'text-error' : item.available === 0 ? 'text-medium-emphasis' : 'text-success'"
            >
              {{ formatNumber(item.available) }}
            </span>
          </div>
        </template>

        <template #item.avgUnitCost="{ item }">
          <span class="mono-code text-body-2">{{ formatUnitCost(item.avgUnitCost) }}</span>
        </template>

        <template #item.updatedAt="{ item }">
          <span class="tabular-nums text-caption text-medium-emphasis text-no-wrap">
            {{ formatDateTime(item.updatedAt) }}
          </span>
        </template>

        <template #item.actions="{ item }">
          <v-tooltip text="異動流水" location="top">
            <template #activator="{ props: tooltipProps }">
              <v-btn
                v-bind="tooltipProps"
                icon="mdi-history"
                variant="text"
                color="primary"
                size="small"
                @click="openLedgerDrawer(item)"
              />
            </template>
          </v-tooltip>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- SKU Inventory Ledger Drawer -->
    <v-navigation-drawer
      v-model="ledgerDrawerOpen"
      location="right"
      temporary
      width="820"
      color="surface"
      style="max-width: calc(100vw - 24px); z-index: 2400;"
    >
      <div class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
        <div>
          <div class="text-subtitle-1 font-weight-bold text-secondary">
            庫存異動流水帳
          </div>
          <div v-if="ledgerTarget" class="text-caption text-medium-emphasis">
            <span class="mono-code font-weight-bold text-primary">{{ ledgerTarget.internalSkuCode }}</span>
            — {{ ledgerTarget.spuName }}（{{ ledgerTarget.color }} / {{ ledgerTarget.size }}）
          </div>
        </div>
        <v-tooltip text="關閉" location="bottom">
          <template #activator="{ props: tooltipProps }">
            <v-btn v-bind="tooltipProps" icon="mdi-close" variant="text" size="small" @click="ledgerDrawerOpen = false" />
          </template>
        </v-tooltip>
      </div>

      <div v-if="ledgerTarget" class="pa-4">
        <v-row dense class="mb-3">
          <v-col cols="3">
            <v-card class="pa-2 text-center" color="background">
              <div class="text-caption text-medium-emphasis">實際庫存</div>
              <div class="text-subtitle-1 font-weight-bold tabular-nums">{{ formatNumber(ledgerTarget.onHand) }}</div>
            </v-card>
          </v-col>
          <v-col cols="3">
            <v-card class="pa-2 text-center" color="background">
              <div class="text-caption text-medium-emphasis">已鎖定</div>
              <div class="text-subtitle-1 font-weight-bold tabular-nums">{{ formatNumber(ledgerTarget.reserved) }}</div>
            </v-card>
          </v-col>
          <v-col cols="3">
            <v-card class="pa-2 text-center" color="background">
              <div class="text-caption text-medium-emphasis">可用庫存</div>
              <div
                class="text-subtitle-1 font-weight-bold tabular-nums"
                :class="ledgerTarget.available < 0 ? 'text-error' : 'text-success'"
              >
                {{ formatNumber(ledgerTarget.available) }}
              </div>
            </v-card>
          </v-col>
          <v-col cols="3">
            <v-card class="pa-2 text-center" color="background">
              <div class="text-caption text-medium-emphasis">平均單位成本</div>
              <div class="text-subtitle-1 font-weight-bold mono-code">{{ formatUnitCost(ledgerTarget.avgUnitCost) }}</div>
            </v-card>
          </v-col>
        </v-row>

        <v-card color="surface">
          <v-data-table-server
            v-model:page="ledgerPage"
            v-model:items-per-page="ledgerSize"
            :headers="ledgerHeaders"
            :items="ledgerItems"
            :items-length="ledgerTotal"
            :loading="ledgerLoading"
            :items-per-page-options="[10, 20, 50]"
            @update:options="onLedgerOptionsUpdate"
          >
            <template #item.createdAt="{ item }">
              <span class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(item.createdAt) }}</span>
            </template>

            <template #item.changeType="{ item }">
              <v-chip
                size="x-small"
                variant="tonal"
                :color="getInventoryChangeTypeMeta(item.changeType).color"
              >
                {{ getInventoryChangeTypeMeta(item.changeType).label }}
              </v-chip>
            </template>

            <template #item.onHandDelta="{ item }">
              <span
                class="tabular-nums font-weight-bold"
                :class="item.onHandDelta > 0 ? 'text-success' : item.onHandDelta < 0 ? 'text-error' : 'text-medium-emphasis'"
              >
                {{ item.onHandDelta > 0 ? `+${item.onHandDelta}` : item.onHandDelta }}
              </span>
              <span class="text-caption text-medium-emphasis tabular-nums ml-1">
                ({{ item.onHandBefore }} → {{ item.onHandAfter }})
              </span>
            </template>

            <template #item.reservedDelta="{ item }">
              <span class="tabular-nums text-caption">
                {{ item.reservedDelta > 0 ? `+${item.reservedDelta}` : item.reservedDelta }}
                ({{ item.reservedBefore }} → {{ item.reservedAfter }})
              </span>
            </template>

            <template #item.transactionUnitCost="{ item }">
              <div class="mono-code text-caption">
                {{ formatUnitCost(item.transactionUnitCost) }}
              </div>
              <div class="text-caption text-medium-emphasis mono-code">
                均價 → {{ formatUnitCost(item.avgUnitCostAfter) }}
              </div>
            </template>

            <template #item.createdByName="{ item }">
              <span class="text-caption text-no-wrap">{{ item.createdByName || `#${item.createdBy}` }}</span>
            </template>
          </v-data-table-server>
        </v-card>
      </div>
    </v-navigation-drawer>
  </div>
</template>

<script setup lang="ts">
import {
  ACTIVE_STATUS_FILTER_OPTIONS,
  getInventoryChangeTypeMeta,
  type ActiveStatusFilterValue,
} from '~/constants/options'
import type { PageResponse } from '~/types/api'
import type { InventoryLedgerItem, InventoryOverviewItem } from '~/types/inventory'
import { apiRequest } from '~/utils/apiClient'
import { formatDateTime, formatNumber, formatUnitCost } from '~/utils/formatters'

const route = useRoute()
const router = useRouter()
const uiStore = useUiStore()

const headers = [
  { title: '圖片', key: 'imageUrl', sortable: false, width: 64 },
  { title: '內部 SKU / 商品規格', key: 'internalSkuCode', sortable: false },
  { title: '實際庫存', key: 'onHand', sortable: false, align: 'end' as const, width: 100 },
  { title: '已鎖定', key: 'reserved', sortable: false, align: 'end' as const, width: 90 },
  { title: '可用庫存', key: 'available', sortable: false, align: 'end' as const, width: 120 },
  { title: '平均成本', key: 'avgUnitCost', sortable: false, align: 'end' as const, width: 120 },
  { title: '異動時間', key: 'updatedAt', sortable: false, width: 150 },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

const ledgerHeaders = [
  { title: '時間', key: 'createdAt', sortable: false, width: 136 },
  { title: '異動類型', key: 'changeType', sortable: false, width: 120 },
  { title: '實際庫存變動', key: 'onHandDelta', sortable: false },
  { title: '鎖定變動', key: 'reservedDelta', sortable: false },
  { title: '交易成本 / 新均價', key: 'transactionUnitCost', sortable: false, align: 'end' as const },
  { title: '操作員', key: 'createdByName', sortable: false, width: 90 },
]

const keyword = ref<string | null>('')
const activeFilter = ref<ActiveStatusFilterValue>(null)
const shortageOnly = ref(route.query.shortageOnly === 'true')
const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<InventoryOverviewItem[]>([])
const tableLoading = ref(false)

// Ledger drawer state
const ledgerDrawerOpen = ref(false)
const ledgerTarget = ref<InventoryOverviewItem | null>(null)
const ledgerPage = ref(1)
const ledgerSize = ref(20)
const ledgerTotal = ref(0)
const ledgerItems = ref<InventoryLedgerItem[]>([])
const ledgerLoading = ref(false)

watch(
  () => route.query.shortageOnly,
  (val) => {
    const next = val === 'true'
    if (shortageOnly.value !== next) {
      shortageOnly.value = next
      page.value = 1
      void fetchInventories()
    }
  },
)

async function fetchInventories() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<InventoryOverviewItem>>('/api/v1/inventories', {
      query: {
        keyword: (keyword.value ?? '').trim() || undefined,
        shortageOnly: shortageOnly.value ? true : undefined,
        isActive: activeFilter.value ?? undefined,
        page: page.value,
        size: itemsPerPage.value,
      },
    })
    items.value = res.items
    totalElements.value = res.totalElements
  }
  catch (err: unknown) {
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入即時庫存總覽')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchInventories()
}

function triggerSearch() {
  page.value = 1
  void fetchInventories()
}

function resetFilters() {
  keyword.value = ''
  activeFilter.value = null
  if (shortageOnly.value) {
    shortageOnly.value = false
    void router.replace({ query: { ...route.query, shortageOnly: undefined } })
  }
  triggerSearch()
}

function onShortageToggle(val: boolean | null) {
  shortageOnly.value = Boolean(val)
  void router.replace({
    query: shortageOnly.value ? { ...route.query, shortageOnly: 'true' } : { ...route.query, shortageOnly: undefined },
  })
  triggerSearch()
}

function openLedgerDrawer(row: InventoryOverviewItem) {
  ledgerTarget.value = row
  ledgerPage.value = 1
  ledgerDrawerOpen.value = true
  void fetchLedger()
}

async function fetchLedger() {
  if (!ledgerTarget.value) return
  ledgerLoading.value = true
  try {
    const res = await apiRequest<PageResponse<InventoryLedgerItem>>(
      `/api/v1/inventories/${ledgerTarget.value.skuId}/ledger`,
      {
        query: {
          page: ledgerPage.value,
          size: ledgerSize.value,
        },
      },
    )
    ledgerItems.value = res.items
    ledgerTotal.value = res.totalElements
  }
  catch (err: unknown) {
    uiStore.notifyError(err instanceof Error ? err.message : '無法載入庫存異動流水帳')
  }
  finally {
    ledgerLoading.value = false
  }
}

function onLedgerOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  ledgerPage.value = options.page
  ledgerSize.value = options.itemsPerPage
  void fetchLedger()
}
</script>
