<template>
  <div>
    <!-- Page Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">廠商儲值金帳本</h1>
      <v-btn
        color="primary"
        prepend-icon="mdi-plus"
        :disabled="!selectedSupplierId"
        @click="openManualDialog"
      >
        新增
      </v-btn>
    </div>

    <!-- Supplier Selection & Balance Summary -->
    <v-card class="pa-4 mb-4" color="surface">
      <v-row dense align="center">
        <v-col cols="12" md="5">
          <v-autocomplete
            v-model="selectedSupplierId"
            label="廠商 *"
            :items="supplierOptions"
            item-title="label"
            item-value="id"
            placeholder="請選擇廠商以檢視儲值金餘額與帳本分錄"
            @update:model-value="handleSupplierChange"
          />
        </v-col>
        <v-col cols="12" sm="6" md="3">
          <v-select
            v-model="entryTypeFilter"
            label="類型"
            :items="SUPPLIER_CREDIT_ENTRY_TYPE_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            :disabled="!selectedSupplierId"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="12" sm="6" md="4">
          <v-card class="pa-3" color="background">
            <div class="d-flex align-center justify-space-between ga-2">
              <div class="min-width-0">
                <div class="text-caption text-medium-emphasis">目前可用儲值金餘額</div>
                <div v-if="supplierMeta" class="text-caption text-secondary">
                  {{ supplierMeta.supplierName }}（<span class="mono-code">{{ supplierMeta.supplierCode }}</span>）
                </div>
              </div>
              <div class="text-h5 font-weight-bold tabular-nums text-primary text-no-wrap flex-shrink-0">
                {{ selectedSupplierId ? formatCurrency(currentBalance, 2) : '—' }}
              </div>
            </div>
          </v-card>
        </v-col>
      </v-row>
    </v-card>

    <!-- Ledger Table -->
    <v-card color="surface">
      <div v-if="!selectedSupplierId" class="pa-6 text-center text-body-2 text-medium-emphasis">
        請先選擇上方廠商以檢視儲值金餘額與明細。
      </div>

      <v-data-table-server
        v-else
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
        <template #item.createdAt="{ item }">
          <span class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(item.createdAt) }}</span>
        </template>

        <template #item.entryType="{ item }">
          <v-chip :color="getSupplierCreditEntryTypeMeta(item.entryType).color" variant="tonal" size="x-small" class="text-no-wrap">
            {{ getSupplierCreditEntryTypeMeta(item.entryType).label }}
          </v-chip>
        </template>

        <template #item.referenceNo="{ item }">
          <span v-if="item.referenceNo" class="mono-code font-weight-medium text-secondary text-no-wrap">
            {{ item.referenceNo }}
          </span>
          <span v-else class="text-caption text-medium-emphasis text-no-wrap">
            {{ item.referenceType || '手動登錄' }}
          </span>
        </template>

        <template #item.amount="{ item }">
          <span
            class="tabular-nums font-weight-bold text-no-wrap"
            :class="item.amount >= 0 ? 'text-success' : 'text-error'"
          >
            {{ item.amount >= 0 ? '+' : '' }}{{ formatCurrency(item.amount, 2) }}
          </span>
        </template>

        <template #item.balanceAfter="{ item }">
          <span class="tabular-nums font-weight-bold text-secondary text-no-wrap">
            {{ formatCurrency(item.balanceAfter, 2) }}
          </span>
        </template>

        <template #item.note="{ item }">
          <span class="text-caption text-medium-emphasis">{{ item.note || '—' }}</span>
        </template>

        <template #item.createdByName="{ item }">
          <span class="text-caption text-no-wrap">{{ item.createdByName || '—' }}</span>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Manual Credit Entry Dialog -->
    <v-dialog v-model="manualDialogOpen" max-width="480" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          手動登錄儲值金分錄
        </v-card-title>
        <v-form @submit.prevent="submitManualEntry">
          <v-card-text class="pa-4">
            <div class="text-caption text-medium-emphasis mb-3">
              對象廠商：<strong class="text-secondary">{{ supplierMeta?.supplierName }}</strong>
              ｜目前餘額：<strong class="tabular-nums text-primary">{{ formatCurrency(currentBalance, 2) }}</strong>
            </div>

            <v-select
              v-model="manualForm.entryType"
              label="分錄類型 *"
              :items="MANUAL_CREDIT_ENTRY_TYPE_OPTIONS"
              item-title="title"
              item-value="value"
              class="mb-2"
              :error-messages="manualErrors.entryType"
            />
            <v-text-field
              v-model="manualForm.amount"
              label="金額（請輸入正數）*"
              type="number"
              min="0.01"
              step="0.01"
              class="mb-2"
              :error-messages="manualErrors.amount"
            />
            <v-text-field
              v-model="manualForm.note"
              label="備註（選填）"
              placeholder="例如：系統上線期初餘額導入 / 廠商退現結清"
              :error-messages="manualErrors.note"
            />
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="manualAction.loading.value" @click="manualDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="manualAction.loading.value"
              :disabled="manualAction.loading.value"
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
  MANUAL_CREDIT_ENTRY_TYPE_OPTIONS,
  SUPPLIER_CREDIT_ENTRY_TYPE_FILTER_OPTIONS,
  getSupplierCreditEntryTypeMeta,
} from '~/constants/options'
import type {
  ManualCreditEntryType,
  ManualSupplierCreditRequest,
  SupplierCreditEntryType,
  SupplierCreditLedgerItemResponse,
  SupplierCreditLedgerPageResponse,
} from '~/types/purchasing'
import { manualSupplierCreditSchema } from '~/schemas/purchasing'
import { apiRequest } from '~/utils/apiClient'
import { formatCurrency, formatDateTime } from '~/utils/formatters'

const masterCache = useMasterCacheStore()
const uiStore = useUiStore()

const supplierOptions = computed(() =>
  masterCache.activeSuppliers.map((s) => ({
    id: s.id,
    label: `${s.supplierCode} — ${s.name}`,
  })),
)

const selectedSupplierId = ref<number | null>(null)
const entryTypeFilter = ref<SupplierCreditEntryType | null>(null)
const currentBalance = ref(0)
const supplierMeta = ref<{ supplierCode: string; supplierName: string } | null>(null)

const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<SupplierCreditLedgerItemResponse[]>([])
const tableLoading = ref(false)

const headers = [
  { title: '異動時間', key: 'createdAt', sortable: false },
  { title: '分錄類型', key: 'entryType', sortable: false },
  { title: '關聯單號', key: 'referenceNo', sortable: false },
  { title: '變動金額', key: 'amount', sortable: false, align: 'end' as const },
  { title: '異動後餘額', key: 'balanceAfter', sortable: false, align: 'end' as const },
  { title: '備註', key: 'note', sortable: false },
  { title: '操作人', key: 'createdByName', sortable: false },
]

async function fetchLedger() {
  if (!selectedSupplierId.value) return
  tableLoading.value = true
  try {
    const res = await apiRequest<SupplierCreditLedgerPageResponse>(
      `/api/v1/suppliers/${selectedSupplierId.value}/credit-ledger`,
      {
        query: {
          entryType: entryTypeFilter.value ?? undefined,
          page: page.value,
          size: itemsPerPage.value,
        },
      },
    )
    currentBalance.value = res.currentBalance
    supplierMeta.value = {
      supplierCode: res.supplierCode,
      supplierName: res.supplierName,
    }
    items.value = res.ledger.items
    totalElements.value = res.ledger.totalElements
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入廠商儲值金帳本失敗')
  }
  finally {
    tableLoading.value = false
  }
}

function handleSupplierChange() {
  page.value = 1
  if (selectedSupplierId.value) {
    void fetchLedger()
  }
  else {
    items.value = []
    totalElements.value = 0
    currentBalance.value = 0
    supplierMeta.value = null
  }
}

function triggerSearch() {
  page.value = 1
  void fetchLedger()
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchLedger()
}

// Manual Entry Dialog
const manualDialogOpen = ref(false)
const manualAction = useAsyncAction()

const manualForm = reactive<{
  entryType: ManualCreditEntryType
  amount: string | number
  note: string
}>({
  entryType: 'OPENING_BALANCE',
  amount: '',
  note: '',
})

const manualErrors = reactive<{
  entryType?: string
  amount?: string
  note?: string
}>({})

function openManualDialog() {
  manualForm.entryType = 'OPENING_BALANCE'
  manualForm.amount = ''
  manualForm.note = ''
  manualErrors.entryType = undefined
  manualErrors.amount = undefined
  manualErrors.note = undefined
  manualDialogOpen.value = true
}

async function submitManualEntry() {
  if (!selectedSupplierId.value) return
  manualErrors.entryType = undefined
  manualErrors.amount = undefined
  manualErrors.note = undefined

  const parsed = manualSupplierCreditSchema.safeParse({
    entryType: manualForm.entryType,
    amount: manualForm.amount,
    note: manualForm.note || null,
  })
  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      const field = issue.path[0] as keyof typeof manualErrors
      manualErrors[field] = issue.message
    }
    return
  }

  const payload: ManualSupplierCreditRequest = {
    entryType: parsed.data.entryType,
    amount: parsed.data.amount,
    note: parsed.data.note || null,
  }

  const created = await manualAction.execute(
    () => apiRequest<SupplierCreditLedgerItemResponse>(
      `/api/v1/suppliers/${selectedSupplierId.value}/credit-ledger/manual`,
      { method: 'POST', body: payload },
    ),
    { successMessage: '手動儲值金分錄已登錄' },
  )

  if (created) {
    manualDialogOpen.value = false
    page.value = 1
    await fetchLedger()
  }
}

onMounted(async () => {
  const suppliers = await masterCache.fetchActiveSuppliers()
  if (suppliers.length > 0 && !selectedSupplierId.value) {
    selectedSupplierId.value = suppliers[0]!.id
    await fetchLedger()
  }
})
</script>
