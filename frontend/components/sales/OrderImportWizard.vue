<template>
  <v-card color="surface">
    <v-tabs v-model="activeTab" color="primary" style="border-bottom: 1px solid #E2E8F0;">
      <v-tab value="mappings" prepend-icon="mdi-table-cog">
        1. 欄位標題對照設定
      </v-tab>
      <v-tab value="import" prepend-icon="mdi-file-upload-outline">
        2. 上傳與預檢匯入
      </v-tab>
    </v-tabs>

    <v-tabs-window v-model="activeTab">
      <!-- Tab 1: Excel Column Mappings -->
      <v-tabs-window-item value="mappings">
        <div class="pa-4">
          <v-alert v-if="mappingListError" type="error" class="mb-3">
            {{ mappingListError }}
          </v-alert>

          <div v-if="mappingsLoading" class="d-flex justify-center py-8">
            <v-progress-circular indeterminate color="primary" />
          </div>

          <v-form v-else @submit.prevent="submitColumnMappings">
            <v-table density="compact" class="erp-border rounded mb-4">
              <thead>
                <tr>
                  <th style="width: 220px;">系統欄位代碼</th>
                  <th style="width: 220px;">欄位說明</th>
                  <th style="width: 80px;">必填</th>
                  <th>報表 Excel 標題名稱</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in mappingRows" :key="row.systemFieldKey">
                  <td class="mono-code text-caption font-weight-bold text-secondary">
                    {{ row.systemFieldKey }}
                  </td>
                  <td class="text-body-2 text-secondary">
                    {{ getFieldDescription(row.systemFieldKey) }}
                  </td>
                  <td>
                    <v-chip
                      :color="row.isRequired ? 'error' : 'secondary'"
                      variant="tonal"
                      size="x-small"
                    >
                      {{ row.isRequired ? '必填' : '選填' }}
                    </v-chip>
                  </td>
                  <td class="py-1">
                    <v-text-field
                      v-model="row.excelHeaderName"
                      placeholder="輸入 Excel 欄位標題"
                      hide-details="auto"
                      :error-messages="mappingRowErrors[index]"
                    />
                  </td>
                </tr>
              </tbody>
            </v-table>

            <div class="d-flex justify-end align-center ga-2">
              <v-tooltip text="重新整理" location="top">
                <template #activator="{ props: tooltipProps }">
                  <v-btn
                    v-bind="tooltipProps"
                    icon="mdi-refresh"
                    variant="text"
                    color="secondary"
                    size="small"
                    :loading="mappingsLoading"
                    :disabled="saveMappingsAction.loading.value || mappingsLoading"
                    @click="fetchColumnMappings"
                  />
                </template>
              </v-tooltip>
              <v-btn
                type="submit"
                color="primary"
                prepend-icon="mdi-content-save-outline"
                :loading="saveMappingsAction.loading.value"
                :disabled="saveMappingsAction.loading.value"
              >
                儲存
              </v-btn>
            </div>
          </v-form>
        </div>
      </v-tabs-window-item>

      <!-- Tab 2: Upload & Two-Phase Import -->
      <v-tabs-window-item value="import">
        <div class="pa-4">
          <v-row dense align="start" class="mb-4">
            <v-col cols="12" md="5">
              <v-file-input
                v-model="selectedFiles"
                label="選擇通路訂單報表（僅限 .xlsx）"
                accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                prepend-icon=""
                prepend-inner-icon="mdi-file-excel-outline"
                show-size
                clearable
                :disabled="importAction.loading.value"
                @update:model-value="handleFileChange"
              />
            </v-col>
            <v-col cols="12" md="4">
              <v-text-field
                ref="passwordFieldRef"
                v-model="reportPassword"
                label="報表密碼（選填）"
                :type="showPassword ? 'text' : 'password'"
                :append-inner-icon="showPassword ? 'mdi-eye-off-outline' : 'mdi-eye-outline'"
                autocomplete="off"
                clearable
                hide-details="auto"
                :disabled="importAction.loading.value"
                :error-messages="passwordError || undefined"
                @click:append-inner="showPassword = !showPassword"
                @update:model-value="passwordError = null"
                @keyup.enter="executeImport"
              />
            </v-col>
            <v-col cols="12" md="3" class="d-flex align-center ga-2 pt-md-1">
              <v-btn
                color="primary"
                prepend-icon="mdi-cloud-upload-outline"
                :disabled="!cachedFile || importAction.loading.value"
                :loading="importAction.loading.value"
                @click="executeImport"
              >
                預檢並匯入
              </v-btn>
              <v-tooltip
                v-if="importState === 'UNBOUND_SKU' && allUnboundResolved"
                text="重新匯入原檔案"
                location="top"
              >
                <template #activator="{ props: tooltipProps }">
                  <v-btn
                    v-bind="tooltipProps"
                    icon="mdi-refresh"
                    color="success"
                    size="small"
                    :disabled="!cachedFile || importAction.loading.value"
                    :loading="importAction.loading.value"
                    @click="executeImport"
                  />
                </template>
              </v-tooltip>
            </v-col>
          </v-row>

          <!-- State 1: HTTP 400 MISSING_EXCEL_COLUMNS -->
          <v-alert
            v-if="importState === 'MISSING_COLUMNS'"
            type="error"
            class="mb-4"
            title="報表缺少必填欄位（整批未匯入）"
          >
            <div class="text-body-2 mt-1 mb-2">
              請核對報表標題列，或前往「欄位標題對照設定」調整對應名稱。
            </div>
            <v-table density="compact" class="erp-border rounded bg-surface mb-3">
              <thead>
                <tr>
                  <th>系統欄位代碼</th>
                  <th>欄位說明</th>
                  <th>系統預期之報表標題</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="col in missingColumns" :key="col.systemFieldKey">
                  <td class="mono-code font-weight-bold text-secondary">{{ col.systemFieldKey }}</td>
                  <td>{{ getFieldDescription(col.systemFieldKey) }}</td>
                  <td class="font-weight-bold text-error">{{ col.expectedHeaderName || '（未設定）' }}</td>
                </tr>
              </tbody>
            </v-table>
            <v-btn
              color="primary"
              variant="flat"
              size="small"
              prepend-icon="mdi-table-cog"
              @click="activeTab = 'mappings'"
            >
              前往欄位標題對照設定
            </v-btn>
          </v-alert>

          <!-- State 2: HTTP 422 PHASE_1_UNKNOWN_STATUS -->
          <v-alert
            v-if="importState === 'UNKNOWN_STATUS'"
            type="error"
            class="mb-4"
            title="偵測到無法識別的訂單狀態（整批未匯入）"
          >
            <div class="text-body-2 mt-1 mb-2">
              僅支援標準狀態（尚未付款、待出貨、運送中、已完成、已完成(鑑賞期內)、不成立），請修正報表後重新匯入。
            </div>
            <v-table density="compact" class="erp-border rounded bg-surface">
              <thead>
                <tr>
                  <th>通路訂單編號</th>
                  <th>原始狀態字串</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in unknownStatuses" :key="`${row.platformOrderNo}-${row.rawStatus}`">
                  <td class="mono-code font-weight-bold text-secondary">{{ row.platformOrderNo }}</td>
                  <td class="text-error font-weight-bold">{{ row.rawStatus }}</td>
                </tr>
              </tbody>
            </v-table>
          </v-alert>

          <!-- State 3: HTTP 422 PHASE_1_UNBOUND_SKU -->
          <v-card v-if="importState === 'UNBOUND_SKU'" class="mb-4" color="surface">
            <v-alert type="warning" class="rounded-b-0">
              <div class="font-weight-bold">
                發現 {{ unboundMappings.length }} 筆未綁定商品（整批未匯入），請完成綁定後點擊右側圖示重新匯入。
              </div>
            </v-alert>

            <div class="pa-3">
              <div class="d-flex align-center justify-space-between mb-2">
                <div class="text-caption text-medium-emphasis">
                  綁定進度：
                  <strong class="tabular-nums text-primary">{{ boundCodeSet.size }} / {{ unboundMappings.length }}</strong>
                </div>
                <v-tooltip text="重新匯入原檔案" location="top">
                  <template #activator="{ props: tooltipProps }">
                    <v-btn
                      v-bind="tooltipProps"
                      icon="mdi-refresh"
                      color="success"
                      size="small"
                      :disabled="!allUnboundResolved || !cachedFile || importAction.loading.value"
                      :loading="importAction.loading.value"
                      @click="executeImport"
                    />
                  </template>
                </v-tooltip>
              </div>

              <v-table density="compact" class="erp-border rounded">
                <thead>
                  <tr>
                    <th class="text-no-wrap">狀態</th>
                    <th class="text-no-wrap">通路商品編碼</th>
                    <th>通路品名</th>
                    <th>通路規格</th>
                    <th class="text-right text-no-wrap pr-4" style="min-width: 84px;">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in unboundMappings" :key="item.shopeeItemModelCode">
                    <td class="text-no-wrap">
                      <v-chip
                        v-if="boundCodeSet.has(item.shopeeItemModelCode)"
                        color="success"
                        variant="tonal"
                        size="x-small"
                        prepend-icon="mdi-check"
                        class="text-no-wrap"
                      >
                        已綁定
                      </v-chip>
                      <v-chip v-else color="warning" variant="tonal" size="x-small" class="text-no-wrap">
                        待綁定
                      </v-chip>
                    </td>
                    <td class="mono-code font-weight-bold text-secondary text-no-wrap">
                      {{ item.shopeeItemModelCode }}
                    </td>
                    <td class="text-body-2">{{ item.shopeeItemName || '—' }}</td>
                    <td class="text-caption text-medium-emphasis">{{ item.shopeeModelName || '—' }}</td>
                    <td class="text-right text-no-wrap pr-4" style="min-width: 84px;">
                      <v-tooltip
                        v-if="!boundCodeSet.has(item.shopeeItemModelCode)"
                        text="立即綁定"
                        location="top"
                      >
                        <template #activator="{ props: tooltipProps }">
                          <v-btn
                            v-bind="tooltipProps"
                            icon="mdi-link-plus"
                            color="primary"
                            variant="tonal"
                            size="small"
                            @click="openQuickBindDialog(item)"
                          />
                        </template>
                      </v-tooltip>
                      <span v-else class="text-caption text-success font-weight-medium">
                        完成
                      </span>
                    </td>
                  </tr>
                </tbody>
              </v-table>
            </div>
          </v-card>

          <!-- State 4: HTTP 422 PHASE_2_INSUFFICIENT_STOCK -->
          <v-card v-if="importState === 'INSUFFICIENT_STOCK'" class="mb-4" color="surface">
            <v-alert type="error" class="rounded-b-0">
              <div class="font-weight-bold">
                庫存不足（整批未匯入），請先透過「進貨單」或「盤點調整單」補齊庫存後再重新匯入。
              </div>
            </v-alert>

            <div class="pa-3">
              <div class="d-flex flex-wrap ga-2 mb-3">
                <v-btn
                  color="primary"
                  variant="tonal"
                  size="small"
                  prepend-icon="mdi-cart-arrow-down"
                  to="/purchasing/orders"
                >
                  前往進貨單管理補貨
                </v-btn>
                <v-btn
                  color="secondary"
                  variant="outlined"
                  size="small"
                  prepend-icon="mdi-clipboard-edit-outline"
                  to="/inventory/adjustments"
                >
                  前往盤點調整單（盤盈）
                </v-btn>
              </div>

              <v-table density="compact" class="erp-border rounded">
                <thead>
                  <tr>
                    <th>通路訂單編號</th>
                    <th>內部 SKU</th>
                    <th class="text-right">訂單需求數</th>
                    <th class="text-right">目前實際庫存</th>
                    <th class="text-right">缺口數</th>
                  </tr>
                </thead>
                <tbody>
                  <tr
                    v-for="(s, idx) in stockShortages"
                    :key="`${s.platformOrderNo}-${s.internalSkuCode}-${idx}`"
                  >
                    <td class="mono-code font-weight-medium text-secondary">{{ s.platformOrderNo }}</td>
                    <td class="mono-code font-weight-bold text-error">{{ s.internalSkuCode }}</td>
                    <td class="text-right tabular-nums">{{ s.requiredQty }}</td>
                    <td class="text-right tabular-nums">{{ s.currentOnHand }}</td>
                    <td class="text-right tabular-nums font-weight-bold text-error">-{{ s.shortageQty }}</td>
                  </tr>
                </tbody>
              </v-table>
            </div>
          </v-card>

          <!-- State 5: HTTP 200 SUCCESS -->
          <v-card v-if="importState === 'SUCCESS' && importSummary" color="surface">
            <v-alert type="success" class="rounded-b-0">
              <div class="font-weight-bold">訂單報表匯入成功</div>
            </v-alert>

            <div class="pa-4">
              <v-row dense class="mb-4 tabular-nums">
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">處理訂單總數</div>
                    <div class="text-h6 font-weight-bold text-secondary">{{ importSummary.totalProcessedOrders }}</div>
                  </v-card>
                </v-col>
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">新增訂單</div>
                    <div class="text-h6 font-weight-bold text-success">{{ importSummary.createdOrders }}</div>
                  </v-card>
                </v-col>
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">狀態更新</div>
                    <div class="text-h6 font-weight-bold text-primary">{{ importSummary.updatedOrders }}</div>
                  </v-card>
                </v-col>
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">重複略過</div>
                    <div class="text-h6 font-weight-bold text-secondary">{{ importSummary.skippedOrders }}</div>
                  </v-card>
                </v-col>
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">忽略未付款</div>
                    <div class="text-h6 font-weight-bold text-medium-emphasis">{{ importSummary.ignoredUnpaidOrders }}</div>
                  </v-card>
                </v-col>
                <v-col cols="6" sm="4" md="2">
                  <v-card class="pa-3 text-center" color="background">
                    <div class="text-caption text-medium-emphasis">自動生成銷退單</div>
                    <div
                      class="text-h6 font-weight-bold"
                      :class="importSummary.salesReturnsCreated > 0 ? 'text-warning' : 'text-secondary'"
                    >
                      {{ importSummary.salesReturnsCreated }}
                    </div>
                  </v-card>
                </v-col>
              </v-row>

              <v-alert
                v-if="importSummary.manualReviewOrders && importSummary.manualReviewOrders.length > 0"
                type="warning"
                variant="tonal"
                class="mb-4"
                :title="`需人工核對退貨狀況（${importSummary.manualReviewOrders.length} 筆）`"
              >
                <div class="text-caption mb-2">
                  以下訂單已正常匯入，但狀態處於鑑賞期內或含退貨運費且退貨數量為 0，請人工核對是否需另行處理退貨：
                </div>
                <v-table density="compact" class="erp-border rounded bg-surface">
                  <thead>
                    <tr>
                      <th class="text-no-wrap">通路訂單編號</th>
                      <th>提醒原因</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="item in importSummary.manualReviewOrders" :key="item.platformOrderNo">
                      <td class="mono-code font-weight-bold text-secondary text-no-wrap">
                        {{ item.platformOrderNo }}
                      </td>
                      <td class="text-caption text-secondary">{{ item.reason }}</td>
                    </tr>
                  </tbody>
                </v-table>
              </v-alert>

              <div class="d-flex flex-wrap ga-2">
                <v-btn
                  v-if="importSummary.salesReturnsCreated > 0"
                  color="warning"
                  prepend-icon="mdi-package-variant-closed-check"
                  to="/sales/returns"
                >
                  立即前往銷貨退回驗收（{{ importSummary.salesReturnsCreated }} 筆待驗收）
                </v-btn>
                <v-btn
                  color="primary"
                  variant="tonal"
                  prepend-icon="mdi-format-list-bulleted-square"
                  to="/sales/orders"
                >
                  前往銷售訂單查詢
                </v-btn>
              </div>
            </div>
          </v-card>
        </div>
      </v-tabs-window-item>
    </v-tabs-window>

    <!-- Quick Bind Unbound Channel SKU Dialog -->
    <v-dialog v-model="bindDialogOpen" max-width="560" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          立即綁定通路商品編碼
        </v-card-title>
        <v-form @submit.prevent="submitQuickBind">
          <v-card-text class="pa-4">
            <v-card v-if="bindingTarget" class="pa-3 mb-4" color="background">
              <div class="text-caption text-medium-emphasis">通路商品編碼</div>
              <div class="mono-code font-weight-bold text-primary">{{ bindingTarget.shopeeItemModelCode }}</div>
              <div class="text-body-2 text-secondary mt-1">{{ bindingTarget.shopeeItemName || '—' }}</div>
              <div class="text-caption text-medium-emphasis">規格：{{ bindingTarget.shopeeModelName || '—' }}</div>
            </v-card>

            <CommonSkuSearchSelect
              v-model="bindSkuId"
              label="選擇對應之內部 SKU *"
              :error-messages="bindError"
            />
            <div class="d-flex justify-end mt-2">
              <v-btn
                href="/catalog/spus"
                target="_blank"
                rel="noopener"
                variant="text"
                color="primary"
                size="small"
                append-icon="mdi-open-in-new"
              >
                找不到商品？前往建立
              </v-btn>
            </div>
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="bindAction.loading.value" @click="bindDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="bindAction.loading.value"
              :disabled="bindAction.loading.value"
            >
              確認綁定
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>
  </v-card>
</template>

<script setup lang="ts">
import { ApiClientError } from '~/types/api'
import type { CreateShopeeSkuMappingRequest, ShopeeSkuMappingResponse } from '~/types/catalog'
import type {
  BatchImportValidationDetails,
  ExcelColumnMappingResponse,
  MissingExcelColumnDetail,
  ShopeeImportSummaryResponse,
  StockShortageErrorDetail,
  UnboundMappingErrorDetail,
  UnknownStatusErrorDetail,
  UpdateExcelColumnMappingsRequest,
} from '~/types/sales'
import { excelColumnMappingsSchema } from '~/schemas/sales'
import { apiRequest } from '~/utils/apiClient'

type ImportUiState =
  | 'IDLE'
  | 'MISSING_COLUMNS'
  | 'UNKNOWN_STATUS'
  | 'UNBOUND_SKU'
  | 'INSUFFICIENT_STOCK'
  | 'SUCCESS'

const FIELD_DESCRIPTIONS: Record<string, string> = {
  ORDER_NO: '通路訂單編號',
  ORDER_STATUS: '訂單狀態',
  ORDER_CREATED_AT: '訂單成立時間',
  COMPLETED_AT: '訂單完成時間（毛利認列日）',
  ITEM_ID: '通路商品 ID',
  MODEL_ID: '通路規格 ID',
  ITEM_NAME: '通路商品名稱',
  MODEL_NAME: '通路規格名稱',
  QTY_ORDERED: '訂購數量',
  QTY_RETURNED: '退貨數量',
  UNIT_PRICE: '商品成交單價',
  PRODUCT_TOTAL: '商品總價',
  BUYER_SHIPPING_FEE: '買家支付運費（代收轉付）',
  SELLER_VOUCHER: '賣家優惠券折抵',
  SELLER_COIN_CASHBACK: '賣家負擔平台回饋金',
  TRANSACTION_FEE: '成交手續費',
  SERVICE_FEE: '活動 / 金流服務費',
  PAYMENT_PROCESSING_FEE: '金流處理費',
  RETURN_SHIPPING_FEE: '退貨運費',
}

function getFieldDescription(key: string): string {
  return FIELD_DESCRIPTIONS[key] || key
}

const uiStore = useUiStore()
const activeTab = ref<'mappings' | 'import'>('import')

// Tab 1: Column Mappings
const mappingsLoading = ref(false)
const mappingRows = ref<ExcelColumnMappingResponse[]>([])
const mappingRowErrors = ref<Record<number, string>>({})
const mappingListError = ref<string | null>(null)
const saveMappingsAction = useAsyncAction()

async function fetchColumnMappings() {
  mappingsLoading.value = true
  mappingRowErrors.value = {}
  mappingListError.value = null
  try {
    mappingRows.value = await apiRequest<ExcelColumnMappingResponse[]>('/api/v1/shopee/column-mappings')
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入欄位標題對照設定失敗')
  }
  finally {
    mappingsLoading.value = false
  }
}

async function submitColumnMappings() {
  mappingRowErrors.value = {}
  mappingListError.value = null

  const parsed = excelColumnMappingsSchema.safeParse({
    mappings: mappingRows.value.map((r) => ({
      systemFieldKey: r.systemFieldKey,
      excelHeaderName: r.excelHeaderName ?? '',
      isRequired: r.isRequired,
    })),
  })

  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      if (issue.path[0] === 'mappings' && typeof issue.path[1] === 'number') {
        mappingRowErrors.value[issue.path[1]] = issue.message
      }
      else {
        mappingListError.value = issue.message
      }
    }
    return
  }

  const payload: UpdateExcelColumnMappingsRequest = {
    mappings: parsed.data.mappings
      .filter((m) => (m.excelHeaderName ?? '').trim().length > 0)
      .map((m) => ({
        systemFieldKey: m.systemFieldKey,
        excelHeaderName: (m.excelHeaderName ?? '').trim(),
      })),
  }

  const updated = await saveMappingsAction.execute(
    () => apiRequest<ExcelColumnMappingResponse[]>('/api/v1/shopee/column-mappings', {
      method: 'PUT',
      body: payload,
    }),
    { successMessage: '欄位標題對照設定已儲存' },
  )

  if (updated) {
    mappingRows.value = updated
  }
}

// Tab 2: Upload & Import
const selectedFiles = ref<File | File[] | null>(null)
const cachedFile = ref<File | null>(null)
const reportPassword = ref<string>('')
const showPassword = ref(false)
const passwordError = ref<string | null>(null)
const passwordFieldRef = ref<{ focus?: () => void } | null>(null)
const importAction = useAsyncAction()
const importState = ref<ImportUiState>('IDLE')

const missingColumns = ref<MissingExcelColumnDetail[]>([])
const unknownStatuses = ref<UnknownStatusErrorDetail[]>([])
const unboundMappings = ref<UnboundMappingErrorDetail[]>([])
const boundCodeSet = ref<Set<string>>(new Set())
const stockShortages = ref<StockShortageErrorDetail[]>([])
const importSummary = ref<ShopeeImportSummaryResponse | null>(null)

const allUnboundResolved = computed(() =>
  unboundMappings.value.length > 0
  && unboundMappings.value.every((u) => boundCodeSet.value.has(u.shopeeItemModelCode)),
)

function resetImportResult() {
  importState.value = 'IDLE'
  missingColumns.value = []
  unknownStatuses.value = []
  unboundMappings.value = []
  boundCodeSet.value = new Set()
  stockShortages.value = []
  importSummary.value = null
}

function handleFileChange(value: File | File[] | null) {
  resetImportResult()
  reportPassword.value = ''
  showPassword.value = false
  passwordError.value = null
  if (!value) {
    cachedFile.value = null
    return
  }
  const file = Array.isArray(value) ? (value[0] ?? null) : value
  cachedFile.value = file
}

function isMissingColumnsList(val: unknown): val is MissingExcelColumnDetail[] {
  return Array.isArray(val) && val.every((item) =>
    typeof item === 'object'
    && item !== null
    && typeof (item as Record<string, unknown>).systemFieldKey === 'string',
  )
}

function isBatchImportDetails(val: unknown): val is BatchImportValidationDetails {
  if (typeof val !== 'object' || val === null) return false
  const rec = val as Record<string, unknown>
  return typeof rec.phase === 'string'
}

async function executeImport() {
  if (!cachedFile.value) {
    uiStore.notifyError('請先選擇 .xlsx 訂單報表檔案')
    return
  }

  resetImportResult()
  passwordError.value = null

  const formData = new FormData()
  formData.append('file', cachedFile.value)
  if (reportPassword.value && reportPassword.value.trim().length > 0) {
    formData.append('password', reportPassword.value)
  }

  try {
    const summary = await importAction.execute(
      () => apiRequest<ShopeeImportSummaryResponse>('/api/v1/shopee/import', {
        method: 'POST',
        body: formData,
      }),
      {
        fullScreenOverlay: true,
        overlayMessage: '正在解析並匯入訂單報表，請勿關閉視窗...',
        successMessage: '訂單報表匯入完成',
        showErrorToast: false,
        rethrow: true,
      },
    )
    if (summary) {
      importSummary.value = summary
      importState.value = 'SUCCESS'
    }
  }
  catch (err: unknown) {
    if (err instanceof ApiClientError) {
      if (err.code === 'EXCEL_PASSWORD_REQUIRED' || err.code === 'EXCEL_PASSWORD_INCORRECT') {
        passwordError.value = err.message
        uiStore.notifyError(err.message)
        await nextTick()
        passwordFieldRef.value?.focus?.()
        return
      }

      if (err.code === 'MISSING_EXCEL_COLUMNS' || err.code === 'INCOMPLETE_COLUMN_MAPPINGS') {
        importState.value = 'MISSING_COLUMNS'
        if (isMissingColumnsList(err.details)) {
          missingColumns.value = err.details
        }
        else if (Array.isArray(err.details)) {
          missingColumns.value = err.details.map((key) => ({
            systemFieldKey: String(key),
            expectedHeaderName: '',
          }))
        }
        return
      }

      if (err.code === 'SHOPEE_IMPORT_VALIDATION_FAILED' && isBatchImportDetails(err.details)) {
        const details = err.details
        if (details.phase === 'PHASE_1_UNKNOWN_STATUS') {
          importState.value = 'UNKNOWN_STATUS'
          unknownStatuses.value = details.unknownOrderStatuses || []
          return
        }
        if (details.phase === 'PHASE_1_UNBOUND_SKU') {
          importState.value = 'UNBOUND_SKU'
          unboundMappings.value = details.unboundMappings || []
          boundCodeSet.value = new Set()
          return
        }
        if (details.phase === 'PHASE_2_INSUFFICIENT_STOCK') {
          importState.value = 'INSUFFICIENT_STOCK'
          stockShortages.value = details.stockShortages || []
          return
        }
      }

      uiStore.notifyError(err.message)
    }
    else {
      uiStore.notifyError(err instanceof Error ? err.message : '匯入失敗，請稍後再試')
    }
  }
}

// Quick Bind Dialog for Unbound SKU
const bindDialogOpen = ref(false)
const bindingTarget = ref<UnboundMappingErrorDetail | null>(null)
const bindSkuId = ref<number | null>(null)
const bindError = ref<string | undefined>(undefined)
const bindAction = useAsyncAction()

function openQuickBindDialog(item: UnboundMappingErrorDetail) {
  bindingTarget.value = item
  bindSkuId.value = null
  bindError.value = undefined
  bindDialogOpen.value = true
}

async function submitQuickBind() {
  if (!bindingTarget.value) return
  if (!bindSkuId.value) {
    bindError.value = '請選擇要對應的內部 SKU'
    return
  }
  bindError.value = undefined

  const payload: CreateShopeeSkuMappingRequest = {
    shopeeItemModelCode: bindingTarget.value.shopeeItemModelCode,
    shopeeItemName: bindingTarget.value.shopeeItemName,
    shopeeModelName: bindingTarget.value.shopeeModelName,
    skuId: bindSkuId.value,
  }

  const created = await bindAction.execute(
    () => apiRequest<ShopeeSkuMappingResponse>('/api/v1/mappings/shopee', {
      method: 'POST',
      body: payload,
    }),
    { successMessage: `已完成編碼 ${payload.shopeeItemModelCode} 綁定` },
  )

  if (created) {
    const nextSet = new Set(boundCodeSet.value)
    nextSet.add(bindingTarget.value.shopeeItemModelCode)
    boundCodeSet.value = nextSet
    bindDialogOpen.value = false
  }
}

onMounted(() => {
  void fetchColumnMappings()
})
</script>
