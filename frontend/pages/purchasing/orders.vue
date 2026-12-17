<template>
  <div>
    <!-- Page Header -->
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">進貨單管理</h1>
      <div class="d-flex align-center ga-2">
        <v-btn color="primary" prepend-icon="mdi-plus" @click="openCreateDialog">
          新增
        </v-btn>
      </div>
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
        <v-col cols="6" sm="6" md="2">
          <v-select
            v-model="statusFilter"
            label="狀態"
            :items="PURCHASE_ORDER_STATUS_FILTER_OPTIONS"
            item-title="title"
            item-value="value"
            @update:model-value="triggerSearch"
          />
        </v-col>
        <v-col cols="6" sm="6" md="2">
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

    <!-- Purchase Orders Data Table -->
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
        <template #item.poNo="{ item }">
          <button
            type="button"
            class="mono-code font-weight-bold text-primary text-decoration-underline bg-transparent border-0 pa-0 cursor-pointer text-no-wrap"
            @click="openDetailDialog(item.id)"
          >
            {{ item.poNo }}
          </button>
        </template>

        <template #item.supplierName="{ item }">
          <div class="text-no-wrap">
            <div class="text-body-2 font-weight-medium text-secondary">{{ item.supplierName }}</div>
            <div class="mono-code text-caption text-medium-emphasis">{{ item.supplierCode }}</div>
          </div>
        </template>

        <template #item.purchasedAt="{ item }">
          <span class="tabular-nums text-caption text-no-wrap">{{ formatDate(item.purchasedAt) }}</span>
        </template>

        <template #item.totalAmount="{ item }">
          <span class="tabular-nums font-weight-bold text-secondary text-no-wrap">
            {{ formatCurrency(item.totalAmount, 2) }}
          </span>
        </template>

        <template #item.financialSummary="{ item }">
          <div class="text-caption tabular-nums text-no-wrap">
            <div>
              <span class="text-medium-emphasis">已核銷：</span>
              <span class="text-success font-weight-medium">{{ formatCurrency(item.reconciledPaidAmount, 2) }}</span>
              <template v-if="item.pendingPaidAmount > 0">
                <span class="text-medium-emphasis ml-2">待確認：</span>
                <span class="text-warning font-weight-bold">{{ formatCurrency(item.pendingPaidAmount, 2) }}</span>
              </template>
            </div>
            <div>
              <span class="text-medium-emphasis">儲值折抵：</span>
              <span class="text-primary font-weight-medium">{{ formatCurrency(item.netCreditOffsetAmount, 2) }}</span>
              <span class="text-medium-emphasis ml-2">剩餘應付：</span>
              <span
                class="font-weight-bold"
                :class="item.remainingPayableAmount > 0 ? 'text-error' : 'text-secondary'"
              >
                {{ formatCurrency(item.remainingPayableAmount, 2) }}
              </span>
            </div>
          </div>
        </template>

        <template #item.paymentStatus="{ item }">
          <v-chip :color="getPurchaseOrderPaymentStatusMeta(item.paymentStatus).color" variant="tonal" size="x-small" class="text-no-wrap">
            {{ getPurchaseOrderPaymentStatusMeta(item.paymentStatus).label }}
          </v-chip>
        </template>

        <template #item.status="{ item }">
          <v-chip :color="getPurchaseOrderStatusMeta(item.status).color" variant="tonal" size="x-small" class="text-no-wrap">
            {{ getPurchaseOrderStatusMeta(item.status).label }}
          </v-chip>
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
                @click="openDetailDialog(item.id)"
              />
            </template>
          </v-tooltip>
        </template>
      </v-data-table-server>
    </v-card>

    <!-- Create Purchase Order Dialog -->
    <v-dialog v-model="createDialogOpen" max-width="1080" persistent scrollable>
      <v-card color="surface">
        <v-card-title class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <span class="text-subtitle-1 font-weight-bold text-secondary">
            新增進貨單（送出即過帳入庫）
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

        <v-form @submit.prevent="submitCreatePo">
          <v-card-text class="pa-4">
            <v-row dense class="mb-3">
              <v-col cols="12" md="4">
                <v-autocomplete
                  v-model="createForm.supplierId"
                  label="進貨廠商 *"
                  :items="supplierOptions"
                  item-title="label"
                  item-value="id"
                  :error-messages="createErrors.supplierId"
                />
              </v-col>
              <v-col cols="12" md="3">
                <v-text-field
                  v-model="createForm.purchasedDate"
                  label="進貨日期（台灣）*"
                  type="date"
                  :error-messages="createErrors.purchasedDate"
                />
              </v-col>
              <v-col cols="12" md="5">
                <v-text-field
                  v-model="createForm.note"
                  label="進貨單備註（選填）"
                  :error-messages="createErrors.note"
                />
              </v-col>
            </v-row>

            <div class="d-flex align-center justify-space-between mb-2">
              <div class="text-subtitle-2 font-weight-bold text-secondary">
                進貨明細（共 {{ createForm.items.length }} 筆）
              </div>
              <v-btn
                variant="tonal"
                color="primary"
                size="small"
                prepend-icon="mdi-plus"
                @click="addCreateRow"
              >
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
                      label="選擇內部 SKU（支援廠商貨號反查）*"
                      :error-messages="createRowErrors[index]?.skuId"
                      @select="(item) => handleCreateSkuSelect(index, item)"
                    />
                  </v-col>
                  <v-col cols="6" md="2">
                    <v-text-field
                      v-model="row.supplierSkuCode"
                      label="廠商貨號快照"
                      placeholder="自動帶入或手填"
                      :error-messages="createRowErrors[index]?.supplierSkuCode"
                    />
                  </v-col>
                  <v-col cols="6" md="1">
                    <v-text-field
                      v-model.number="row.quantity"
                      label="數量 *"
                      type="number"
                      min="1"
                      step="1"
                      :error-messages="createRowErrors[index]?.quantity"
                    />
                  </v-col>
                  <v-col cols="6" md="2">
                    <v-text-field
                      v-model="row.unitCost"
                      label="進貨單價 *"
                      type="number"
                      min="0"
                      step="0.01"
                      :error-messages="createRowErrors[index]?.unitCost"
                    />
                  </v-col>
                  <v-col cols="6" md="2" class="d-flex align-center justify-space-between pt-2">
                    <div class="text-right flex-grow-1 pr-2">
                      <div class="text-caption text-medium-emphasis">小計</div>
                      <div class="tabular-nums font-weight-bold text-secondary">
                        {{ formatCurrency(calcLineAmount(row.quantity, row.unitCost), 2) }}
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

            <div class="d-flex justify-end align-center ga-4 mt-4 pt-3" style="border-top: 1px solid #E2E8F0;">
              <div class="text-body-2 text-medium-emphasis">
                總件數：<strong class="tabular-nums text-secondary">{{ createTotalQty }}</strong> 件
              </div>
              <div class="text-subtitle-1 font-weight-bold text-secondary">
                預估單據總額：
                <span class="tabular-nums text-primary">{{ formatCurrency(createGrandTotal, 2) }}</span>
              </div>
            </div>
          </v-card-text>

          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn
              variant="outlined"
              color="secondary"
              :disabled="createAction.loading.value"
              @click="createDialogOpen = false"
            >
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

    <!-- PO Detail & Financial Operations Dialog -->
    <v-dialog v-model="detailDialogOpen" max-width="1100" scrollable>
      <v-card color="surface">
        <v-card-title class="d-flex align-center justify-space-between px-4 py-3" style="border-bottom: 1px solid #E2E8F0;">
          <div class="d-flex align-center ga-2">
            <span class="text-subtitle-1 font-weight-bold text-secondary">進貨單明細與帳務</span>
            <span v-if="selectedPo" class="mono-code text-primary font-weight-bold">{{ selectedPo.poNo }}</span>
            <v-chip
              v-if="selectedPo"
              :color="getPurchaseOrderStatusMeta(selectedPo.status).color"
              variant="tonal"
              size="x-small"
            >
              {{ getPurchaseOrderStatusMeta(selectedPo.status).label }}
            </v-chip>
          </div>
          <v-tooltip text="關閉" location="bottom">
            <template #activator="{ props: tooltipProps }">
              <v-btn v-bind="tooltipProps" icon="mdi-close" variant="text" size="small" @click="detailDialogOpen = false" />
            </template>
          </v-tooltip>
        </v-card-title>

        <v-card-text class="pa-4">
          <div v-if="detailLoading" class="d-flex justify-center py-8">
            <v-progress-circular indeterminate color="primary" />
          </div>

          <template v-else-if="selectedPo">
            <!-- Voided Banner -->
            <v-alert v-if="selectedPo.status === 'VOIDED'" type="warning" class="mb-4">
              <div class="font-weight-bold">此進貨單已於 {{ formatDateTime(selectedPo.voidedAt) }} 作廢</div>
              <div class="text-caption mt-1">
                作廢原因：{{ selectedPo.voidReason || '未填寫' }}
                <template v-if="selectedPo.voidVarianceAmount !== null">
                  ｜作廢成本價差：<strong class="tabular-nums">{{ formatCurrency(selectedPo.voidVarianceAmount, 2) }}</strong>
                </template>
              </div>
            </v-alert>

            <!-- Summary Cards -->
            <v-row dense class="mb-4">
              <v-col cols="12" md="4">
                <v-card class="pa-3 fill-height" color="background">
                  <div class="text-caption text-medium-emphasis mb-1">基本資訊</div>
                  <div class="text-body-2 font-weight-bold text-secondary">
                    {{ selectedPo.supplierName }}
                    <span class="mono-code text-caption text-medium-emphasis">({{ selectedPo.supplierCode }})</span>
                  </div>
                  <div class="text-caption text-medium-emphasis mt-1">
                    進貨日期：<span class="tabular-nums text-secondary">{{ formatDateTime(selectedPo.purchasedAt) }}</span>
                  </div>
                  <div class="text-caption text-medium-emphasis">
                    建立人員：{{ selectedPo.createdByName }}
                  </div>
                  <div v-if="selectedPo.note" class="text-caption text-medium-emphasis mt-1">
                    備註：{{ selectedPo.note }}
                  </div>
                </v-card>
              </v-col>

              <v-col cols="12" md="8">
                <v-card class="pa-3 fill-height" color="background">
                  <div class="d-flex align-center justify-space-between mb-2">
                    <span class="text-caption text-medium-emphasis">帳務結算總覽</span>
                    <v-chip :color="getPurchaseOrderPaymentStatusMeta(selectedPo.paymentStatus).color" variant="tonal" size="x-small">
                      {{ getPurchaseOrderPaymentStatusMeta(selectedPo.paymentStatus).label }}
                    </v-chip>
                  </div>
                  <v-row dense>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">單據總應付</div>
                      <div class="text-subtitle-1 font-weight-bold tabular-nums text-secondary">
                        {{ formatCurrency(selectedPo.totalAmount, 2) }}
                      </div>
                    </v-col>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">已核銷付款</div>
                      <div class="text-subtitle-1 font-weight-bold tabular-nums text-success">
                        {{ formatCurrency(selectedPo.reconciledPaidAmount, 2) }}
                      </div>
                    </v-col>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">待確認匯款</div>
                      <div class="text-subtitle-1 font-weight-bold tabular-nums text-warning">
                        {{ formatCurrency(selectedPo.pendingPaidAmount, 2) }}
                      </div>
                    </v-col>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">淨儲值金折抵</div>
                      <div class="text-subtitle-1 font-weight-bold tabular-nums text-primary">
                        {{ formatCurrency(selectedPo.netCreditOffsetAmount, 2) }}
                      </div>
                    </v-col>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">剩餘應付餘額</div>
                      <div
                        class="text-subtitle-1 font-weight-bold tabular-nums"
                        :class="selectedPo.remainingPayableAmount > 0 ? 'text-error' : 'text-secondary'"
                      >
                        {{ formatCurrency(selectedPo.remainingPayableAmount, 2) }}
                      </div>
                    </v-col>
                    <v-col cols="6" sm="4">
                      <div class="text-caption text-medium-emphasis">廠商目前儲值金餘額</div>
                      <div class="text-subtitle-1 font-weight-bold tabular-nums text-secondary">
                        {{ supplierCreditBalance !== null ? formatCurrency(supplierCreditBalance, 2) : '讀取中...' }}
                      </div>
                    </v-col>
                  </v-row>
                </v-card>
              </v-col>
            </v-row>

            <!-- Action Toolbar -->
            <div v-if="selectedPo.status === 'POSTED'" class="d-flex flex-wrap align-center ga-2 mb-4">
              <v-btn
                color="primary"
                size="small"
                prepend-icon="mdi-cash-plus"
                :disabled="selectedPo.remainingPayableAmount <= 0"
                @click="openPaymentDialog"
              >
                付款
              </v-btn>
              <v-btn
                color="primary"
                variant="tonal"
                size="small"
                prepend-icon="mdi-wallet-outline"
                :disabled="selectedPo.remainingPayableAmount <= 0"
                @click="openOffsetDialog"
              >
                折抵
              </v-btn>
              <v-btn
                color="warning"
                variant="tonal"
                size="small"
                prepend-icon="mdi-undo-variant"
                :disabled="selectedPo.netCreditOffsetAmount <= 0"
                @click="openReverseOffsetDialog"
              >
                沖正
              </v-btn>
              <v-spacer />
              <v-btn
                color="error"
                variant="outlined"
                size="small"
                prepend-icon="mdi-cancel"
                @click="openVoidPoDialog"
              >
                作廢
              </v-btn>
            </div>

            <!-- Items Section -->
            <div class="text-subtitle-2 font-weight-bold text-secondary mb-2">
              進貨商品明細（{{ selectedPo.items.length }} 項）
            </div>
            <v-table density="compact" class="erp-border rounded mb-4">
              <thead>
                <tr>
                  <th>內部 SKU</th>
                  <th>品名 / 規格</th>
                  <th>廠商貨號快照</th>
                  <th class="text-right">進貨數量</th>
                  <th class="text-right">進貨單位成本</th>
                  <th class="text-right">小計金額</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in selectedPo.items" :key="item.id">
                  <td class="mono-code font-weight-medium">{{ item.internalSkuCode }}</td>
                  <td>{{ item.spuName }}（{{ item.color }} / {{ item.size }}）</td>
                  <td class="mono-code text-caption text-medium-emphasis">{{ item.supplierSkuCode || '—' }}</td>
                  <td class="text-right tabular-nums font-weight-bold">{{ item.quantity }}</td>
                  <td class="text-right mono-code">{{ formatUnitCost(item.unitCost) }}</td>
                  <td class="text-right tabular-nums font-weight-bold">{{ formatCurrency(item.lineAmount, 2) }}</td>
                </tr>
              </tbody>
            </v-table>

            <!-- Payments Section -->
            <div class="text-subtitle-2 font-weight-bold text-secondary mb-2">
              付款與核銷紀錄（{{ selectedPo.payments.length }} 筆）
            </div>
            <v-table density="compact" class="erp-border rounded mb-4">
              <thead>
                <tr>
                  <th>付款單號</th>
                  <th>方式</th>
                  <th class="text-right">金額</th>
                  <th>狀態</th>
                  <th>付款 / 核銷時間</th>
                  <th>備註</th>
                  <th class="text-right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-if="selectedPo.payments.length === 0">
                  <td colspan="7" class="text-center text-caption text-medium-emphasis py-3">
                    尚無付款紀錄
                  </td>
                </tr>
                <tr v-for="pay in selectedPo.payments" :key="pay.id">
                  <td class="mono-code font-weight-medium text-no-wrap">{{ pay.paymentNo }}</td>
                  <td class="text-no-wrap">
                    <v-chip size="x-small" variant="outlined" color="secondary">
                      {{ getPaymentMethodMeta(pay.paymentMethod).label }}
                    </v-chip>
                  </td>
                  <td class="text-right tabular-nums font-weight-bold text-no-wrap">{{ formatCurrency(pay.amount, 2) }}</td>
                  <td class="text-no-wrap">
                    <v-chip :color="getPurchasePaymentStatusMeta(pay.status).color" variant="tonal" size="x-small">
                      {{ getPurchasePaymentStatusMeta(pay.status).label }}
                    </v-chip>
                  </td>
                  <td class="tabular-nums text-caption text-no-wrap">
                    <div>付：{{ formatDateTime(pay.paidAt) }}</div>
                    <div v-if="pay.reconciledAt" class="text-success">核：{{ formatDateTime(pay.reconciledAt) }}</div>
                    <div v-if="pay.voidedAt" class="text-error">廢：{{ formatDateTime(pay.voidedAt) }}</div>
                  </td>
                  <td class="text-caption text-medium-emphasis">{{ pay.note || '—' }}</td>
                  <td class="text-right">
                    <div class="d-flex justify-end ga-1">
                      <v-btn
                        v-if="pay.status === 'PENDING_CONFIRMATION'"
                        color="success"
                        variant="tonal"
                        size="small"
                        :loading="reconcileAction.loading.value"
                        :disabled="reconcileAction.loading.value || voidPaymentAction.loading.value"
                        @click="handleReconcilePayment(pay.id)"
                      >
                        核銷
                      </v-btn>
                      <v-btn
                        v-if="pay.status !== 'VOIDED'"
                        color="error"
                        variant="text"
                        size="small"
                        :loading="voidPaymentAction.loading.value"
                        :disabled="reconcileAction.loading.value || voidPaymentAction.loading.value"
                        @click="handleVoidPayment(pay.id, pay.paymentNo)"
                      >
                        作廢
                      </v-btn>
                    </div>
                  </td>
                </tr>
              </tbody>
            </v-table>

            <!-- Credit Offsets Section -->
            <div class="text-subtitle-2 font-weight-bold text-secondary mb-2">
              關聯儲值金折抵 / 沖正分錄（{{ selectedPo.creditOffsets.length }} 筆）
            </div>
            <v-table density="compact" class="erp-border rounded">
              <thead>
                <tr>
                  <th>時間</th>
                  <th>分錄類型</th>
                  <th class="text-right">變動金額</th>
                  <th class="text-right">分錄後餘額</th>
                  <th>備註</th>
                  <th>操作人</th>
                </tr>
              </thead>
              <tbody>
                <tr v-if="selectedPo.creditOffsets.length === 0">
                  <td colspan="6" class="text-center text-caption text-medium-emphasis py-3">
                    尚無儲值金折抵或沖正紀錄
                  </td>
                </tr>
                <tr v-for="entry in selectedPo.creditOffsets" :key="entry.id">
                  <td class="tabular-nums text-caption text-no-wrap">{{ formatDateTime(entry.createdAt) }}</td>
                  <td class="text-no-wrap">
                    <v-chip
                      :color="getSupplierCreditEntryTypeMeta(entry.entryType).color"
                      variant="tonal"
                      size="x-small"
                    >
                      {{ getSupplierCreditEntryTypeMeta(entry.entryType).label }}
                    </v-chip>
                  </td>
                  <td
                    class="text-right tabular-nums font-weight-bold text-no-wrap"
                    :class="entry.amount >= 0 ? 'text-success' : 'text-error'"
                  >
                    {{ entry.amount >= 0 ? '+' : '' }}{{ formatCurrency(entry.amount, 2) }}
                  </td>
                  <td class="text-right tabular-nums text-no-wrap">{{ formatCurrency(entry.balanceAfter, 2) }}</td>
                  <td class="text-caption text-medium-emphasis">{{ entry.note || '—' }}</td>
                  <td class="text-caption text-no-wrap">{{ entry.createdByName }}</td>
                </tr>
              </tbody>
            </v-table>
          </template>
        </v-card-text>
      </v-card>
    </v-dialog>

    <!-- Add Payment Dialog -->
    <v-dialog v-model="paymentDialogOpen" max-width="480" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          新增付款紀錄
        </v-card-title>
        <v-form @submit.prevent="submitPayment">
          <v-card-text class="pa-4">
            <v-select
              v-model="paymentForm.paymentMethod"
              label="付款方式 *"
              :items="PAYMENT_METHOD_OPTIONS"
              item-title="title"
              item-value="value"
              class="mb-2"
              :error-messages="paymentErrors.paymentMethod"
            />
            <v-text-field
              v-model="paymentForm.amount"
              label="付款金額 *"
              type="number"
              min="0.01"
              step="0.01"
              class="mb-2"
              :hint="`本單剩餘應付：${formatCurrency(selectedPo?.remainingPayableAmount, 2)}`"
              persistent-hint
              :error-messages="paymentErrors.amount"
            />
            <v-text-field
              v-model="paymentForm.paidDate"
              label="付款日期（台灣）*"
              type="date"
              class="mb-2"
              :error-messages="paymentErrors.paidDate"
            />
            <v-text-field
              v-model="paymentForm.note"
              label="備註（選填，如匯款末五碼）"
              :error-messages="paymentErrors.note"
            />
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="paymentAction.loading.value" @click="paymentDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="paymentAction.loading.value"
              :disabled="paymentAction.loading.value"
            >
              送出付款
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Credit Offset Dialog -->
    <v-dialog v-model="offsetDialogOpen" max-width="460" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          使用廠商儲值金折抵
        </v-card-title>
        <v-form @submit.prevent="submitCreditOffset">
          <v-card-text class="pa-4">
            <div class="text-caption text-medium-emphasis mb-3">
              廠商目前可用儲值金：
              <strong class="tabular-nums text-primary">{{ formatCurrency(supplierCreditBalance, 2) }}</strong>
              ｜本單剩餘應付：
              <strong class="tabular-nums text-error">{{ formatCurrency(selectedPo?.remainingPayableAmount, 2) }}</strong>
            </div>
            <v-text-field
              v-model="offsetForm.amount"
              label="折抵金額 *"
              type="number"
              min="0.01"
              step="0.01"
              class="mb-2"
              :error-messages="offsetErrors.amount"
            />
            <v-text-field
              v-model="offsetForm.note"
              label="備註（選填）"
              :error-messages="offsetErrors.note"
            />
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="offsetAction.loading.value" @click="offsetDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="primary"
              :loading="offsetAction.loading.value"
              :disabled="offsetAction.loading.value"
            >
              確認折抵
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Reverse Credit Offset Dialog -->
    <v-dialog v-model="reverseOffsetDialogOpen" max-width="460" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-secondary" style="border-bottom: 1px solid #E2E8F0;">
          儲值金折抵沖正
        </v-card-title>
        <v-form @submit.prevent="submitReverseOffset">
          <v-card-text class="pa-4">
            <div class="text-caption text-medium-emphasis mb-3">
              目前淨折抵金額：
              <strong class="tabular-nums text-primary">{{ formatCurrency(selectedPo?.netCreditOffsetAmount, 2) }}</strong>
              （金額留空代表全額沖正並還原至廠商儲值金餘額）
            </div>
            <v-text-field
              v-model="reverseOffsetForm.amount"
              label="沖正金額（留空則全額沖正）"
              type="number"
              min="0.01"
              step="0.01"
              clearable
              class="mb-2"
              :error-messages="reverseOffsetErrors.amount"
            />
            <v-text-field
              v-model="reverseOffsetForm.note"
              label="沖正備註（選填）"
              :error-messages="reverseOffsetErrors.note"
            />
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="reverseOffsetAction.loading.value" @click="reverseOffsetDialogOpen = false">
              取消
            </v-btn>
            <v-btn
              type="submit"
              color="warning"
              :loading="reverseOffsetAction.loading.value"
              :disabled="reverseOffsetAction.loading.value"
            >
              確認沖正
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <!-- Void PO Dialog (with Double Guardrail Details Display) -->
    <v-dialog v-model="voidDialogOpen" max-width="640" persistent>
      <v-card color="surface">
        <v-card-title class="px-4 py-3 text-subtitle-1 font-weight-bold text-error" style="border-bottom: 1px solid #E2E8F0;">
          作廢進貨單 — {{ selectedPo?.poNo }}
        </v-card-title>
        <v-form @submit.prevent="submitVoidPo">
          <v-card-text class="pa-4">
            <v-alert type="warning" class="mb-3">
              作廢後將扣減本單進貨庫存；若仍有有效付款、未沖正折抵或庫存不足將無法作廢。
            </v-alert>

            <v-text-field
              v-model="voidForm.voidReason"
              label="作廢原因（選填）"
              placeholder="例如：重複開單、單價輸入錯誤"
              :error-messages="voidErrors.voidReason"
            />

            <!-- Guardrail 1 Error: Active Financials -->
            <v-alert
              v-if="voidFinancialBlock"
              type="error"
              class="mt-3"
              title="遭金流防呆攔截：尚有未解除之付款或儲值金折抵"
            >
              <div class="text-body-2 mt-1">
                <div>有效付款筆數（待確認 / 已核銷）：<strong class="tabular-nums">{{ voidFinancialBlock.activePaymentCount }} 筆</strong></div>
                <div>未沖正儲值金折抵金額：<strong class="tabular-nums">{{ formatCurrency(voidFinancialBlock.netCreditOffsetAmount, 2) }}</strong></div>
              </div>
              <div class="text-caption mt-2">
                請先關閉此視窗，於進貨單明細中「作廢所有有效付款」並「沖正儲值金折抵」後再執行作廢。
              </div>
            </v-alert>

            <!-- Guardrail 2 Error: Insufficient Stock -->
            <v-alert
              v-if="voidStockShortages.length > 0"
              type="error"
              class="mt-3"
              title="遭庫存防呆攔截：以下 SKU 現有庫存不足，禁止穿底扣減"
            >
              <v-table density="compact" class="erp-border rounded bg-surface mt-2">
                <thead>
                  <tr>
                    <th>內部 SKU</th>
                    <th class="text-right">進貨需扣減數</th>
                    <th class="text-right">目前實際庫存</th>
                    <th class="text-right">不足數</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="s in voidStockShortages" :key="s.skuId">
                    <td class="mono-code font-weight-bold text-secondary">{{ s.internalSkuCode }}</td>
                    <td class="text-right tabular-nums">{{ s.requiredQty }}</td>
                    <td class="text-right tabular-nums text-error font-weight-bold">{{ s.currentOnHand }}</td>
                    <td class="text-right tabular-nums text-error font-weight-bold">{{ s.requiredQty - s.currentOnHand }}</td>
                  </tr>
                </tbody>
              </v-table>
              <div class="d-flex align-center justify-space-between mt-2">
                <span class="text-caption">因部分商品已售出或出庫，請改走「廠商退貨單」流程。</span>
                <v-btn size="small" variant="flat" color="primary" to="/purchasing/returns">
                  前往廠商退貨
                </v-btn>
              </div>
            </v-alert>
          </v-card-text>
          <v-card-actions class="px-4 py-3" style="border-top: 1px solid #E2E8F0;">
            <v-spacer />
            <v-btn variant="outlined" color="secondary" :disabled="voidPoAction.loading.value" @click="voidDialogOpen = false">
              關閉
            </v-btn>
            <v-btn
              type="submit"
              color="error"
              prepend-icon="mdi-cancel"
              :loading="voidPoAction.loading.value"
              :disabled="voidPoAction.loading.value"
            >
              確認作廢
            </v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup lang="ts">
import {
  PAYMENT_METHOD_OPTIONS,
  PURCHASE_ORDER_STATUS_FILTER_OPTIONS,
  getPaymentMethodMeta,
  getPurchaseOrderPaymentStatusMeta,
  getPurchaseOrderStatusMeta,
  getPurchasePaymentStatusMeta,
  getSupplierCreditEntryTypeMeta,
} from '~/constants/options'
import { ApiClientError, type PageResponse } from '~/types/api'
import type { SkuLookupItem } from '~/types/catalog'
import type {
  CreatePurchaseOrderRequest,
  CreatePurchasePaymentRequest,
  PaymentMethod,
  PurchaseOrderCreditOffsetRequest,
  PurchaseOrderDetailResponse,
  PurchaseOrderStatus,
  PurchaseOrderSummaryResponse,
  PurchaseVoidActiveFinancialsDetail,
  PurchaseVoidStockShortageDetail,
  ReversePurchaseOrderCreditOffsetRequest,
  SupplierCreditLedgerPageResponse,
  VoidPurchaseOrderRequest,
} from '~/types/purchasing'
import {
  createPurchaseOrderSchema,
  createPurchasePaymentSchema,
  creditOffsetSchema,
  reverseCreditOffsetSchema,
  voidPurchaseOrderSchema,
} from '~/schemas/purchasing'
import { apiRequest, extractErrorMessage } from '~/utils/apiClient'
import {
  formatCurrency,
  formatDate,
  formatDateTime,
  formatUnitCost,
  getTodayTaipeiDate,
  toTaipeiOffsetDateTime,
} from '~/utils/formatters'

interface CreatePoRow {
  key: number
  skuId: number | null
  selectedSku: SkuLookupItem | null
  supplierSkuCode: string
  quantity: number
  unitCost: string | number
}

const masterCache = useMasterCacheStore()
const uiStore = useUiStore()

const supplierOptions = computed(() =>
  masterCache.activeSuppliers.map((s) => ({
    id: s.id,
    label: `${s.supplierCode} — ${s.name}`,
  })),
)

// Filters & Table state
const supplierFilter = ref<number | null>(null)
const statusFilter = ref<PurchaseOrderStatus | null>(null)
const keyword = ref<string | null>('')
const startDate = ref<string | null>('')
const endDate = ref<string | null>('')

const page = ref(1)
const itemsPerPage = ref(20)
const totalElements = ref(0)
const items = ref<PurchaseOrderSummaryResponse[]>([])
const tableLoading = ref(false)

const headers = [
  { title: '進貨單號', key: 'poNo', sortable: false },
  { title: '廠商', key: 'supplierName', sortable: false },
  { title: '進貨日期', key: 'purchasedAt', sortable: false },
  { title: '單據總額', key: 'totalAmount', sortable: false, align: 'end' as const },
  { title: '付款 / 折抵 / 應付', key: 'financialSummary', sortable: false },
  { title: '付款狀態', key: 'paymentStatus', sortable: false },
  { title: '單據狀態', key: 'status', sortable: false },
  { title: '操作', key: 'actions', sortable: false, align: 'end' as const, width: 64 },
]

async function fetchPurchaseOrders() {
  tableLoading.value = true
  try {
    const res = await apiRequest<PageResponse<PurchaseOrderSummaryResponse>>('/api/v1/purchase-orders', {
      query: {
        supplierId: supplierFilter.value ?? undefined,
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
    uiStore.notifyError(err instanceof Error ? err.message : '載入進貨單失敗')
  }
  finally {
    tableLoading.value = false
  }
}

function onTableOptionsUpdate(options: { page: number; itemsPerPage: number }) {
  page.value = options.page
  itemsPerPage.value = options.itemsPerPage
  void fetchPurchaseOrders()
}

function triggerSearch() {
  page.value = 1
  void fetchPurchaseOrders()
}

function resetFilters() {
  supplierFilter.value = null
  statusFilter.value = null
  keyword.value = ''
  startDate.value = ''
  endDate.value = ''
  triggerSearch()
}

// Create PO Dialog
const createDialogOpen = ref(false)
const createAction = useAsyncAction()
let rowKeySeq = 1

const createForm = reactive<{
  supplierId: number | null
  purchasedDate: string
  note: string
  items: CreatePoRow[]
}>({
  supplierId: null,
  purchasedDate: getTodayTaipeiDate(),
  note: '',
  items: [],
})

const createErrors = reactive<{
  supplierId?: string
  purchasedDate?: string
  note?: string
  items?: string
}>({})

const createRowErrors = ref<Record<number, {
  skuId?: string
  supplierSkuCode?: string
  quantity?: string
  unitCost?: string
}>>({})

function openCreateDialog() {
  createForm.supplierId = supplierFilter.value ?? null
  createForm.purchasedDate = getTodayTaipeiDate()
  createForm.note = ''
  createForm.items = [
    { key: rowKeySeq++, skuId: null, selectedSku: null, supplierSkuCode: '', quantity: 1, unitCost: 0 },
  ]
  createErrors.supplierId = undefined
  createErrors.purchasedDate = undefined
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
    supplierSkuCode: '',
    quantity: 1,
    unitCost: 0,
  })
}

function removeCreateRow(index: number) {
  if (createForm.items.length <= 1) return
  createForm.items.splice(index, 1)
}

function handleCreateSkuSelect(index: number, sku: SkuLookupItem | null) {
  const row = createForm.items[index]
  if (!row) return
  row.selectedSku = sku
  if (sku) {
    if (sku.supplierSkuCode) {
      row.supplierSkuCode = sku.supplierSkuCode
    }
    if (sku.referencePurchasePrice !== null && sku.referencePurchasePrice !== undefined) {
      row.unitCost = sku.referencePurchasePrice
    }
  }
}

function calcLineAmount(qty: number, unitCost: string | number): number {
  const q = Number(qty) || 0
  const c = Number(unitCost) || 0
  return Math.round(q * c * 100) / 100
}

const createTotalQty = computed(() =>
  createForm.items.reduce((sum, r) => sum + (Number(r.quantity) || 0), 0),
)

const createGrandTotal = computed(() =>
  createForm.items.reduce((sum, r) => sum + calcLineAmount(r.quantity, r.unitCost), 0),
)

async function submitCreatePo() {
  createErrors.supplierId = undefined
  createErrors.purchasedDate = undefined
  createErrors.note = undefined
  createErrors.items = undefined
  createRowErrors.value = {}

  const parsed = createPurchaseOrderSchema.safeParse({
    supplierId: createForm.supplierId,
    purchasedDate: createForm.purchasedDate,
    note: createForm.note || null,
    items: createForm.items.map((r) => ({
      skuId: r.skuId,
      supplierSkuCode: r.supplierSkuCode || null,
      quantity: r.quantity,
      unitCost: r.unitCost,
    })),
  })

  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      if (issue.path[0] === 'supplierId') createErrors.supplierId = issue.message
      else if (issue.path[0] === 'purchasedDate') createErrors.purchasedDate = issue.message
      else if (issue.path[0] === 'note') createErrors.note = issue.message
      else if (issue.path[0] === 'items' && typeof issue.path[1] === 'number') {
        const idx = issue.path[1]
        const field = String(issue.path[2] || 'skuId') as 'skuId' | 'supplierSkuCode' | 'quantity' | 'unitCost'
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

  const payload: CreatePurchaseOrderRequest = {
    supplierId: parsed.data.supplierId,
    purchasedAt: toTaipeiOffsetDateTime(parsed.data.purchasedDate),
    note: parsed.data.note || null,
    items: parsed.data.items.map((item) => ({
      skuId: item.skuId,
      supplierSkuCode: item.supplierSkuCode || null,
      quantity: item.quantity,
      unitCost: item.unitCost,
    })),
  }

  const created = await createAction.execute(
    () => apiRequest<PurchaseOrderDetailResponse>('/api/v1/purchase-orders', {
      method: 'POST',
      body: payload,
    }),
    {
      fullScreenOverlay: true,
      overlayMessage: '進貨單過帳與重算平均成本中，請勿重複點擊...',
      successMessage: '進貨單已建立並過帳入庫',
    },
  )

  if (created) {
    createDialogOpen.value = false
    await fetchPurchaseOrders()
  }
}

// PO Detail Dialog
const detailDialogOpen = ref(false)
const detailLoading = ref(false)
const selectedPo = ref<PurchaseOrderDetailResponse | null>(null)
const supplierCreditBalance = ref<number | null>(null)

async function loadPoDetail(poId: number) {
  detailLoading.value = true
  try {
    const detail = await apiRequest<PurchaseOrderDetailResponse>(`/api/v1/purchase-orders/${poId}`)
    selectedPo.value = detail
    supplierCreditBalance.value = null
    try {
      const creditPage = await apiRequest<SupplierCreditLedgerPageResponse>(
        `/api/v1/suppliers/${detail.supplierId}/credit-ledger`,
        { query: { page: 1, size: 1 } },
      )
      supplierCreditBalance.value = creditPage.currentBalance
    }
    catch {
      supplierCreditBalance.value = 0
    }
  }
  catch (err) {
    uiStore.notifyError(err instanceof Error ? err.message : '載入進貨單明細失敗')
  }
  finally {
    detailLoading.value = false
  }
}

function openDetailDialog(poId: number) {
  detailDialogOpen.value = true
  void loadPoDetail(poId)
}

async function refreshDetailAndList() {
  if (selectedPo.value) {
    await Promise.all([loadPoDetail(selectedPo.value.id), fetchPurchaseOrders()])
  }
}

// Payment Actions
const paymentDialogOpen = ref(false)
const paymentAction = useAsyncAction()
const reconcileAction = useAsyncAction()
const voidPaymentAction = useAsyncAction()

const paymentForm = reactive<{
  paymentMethod: PaymentMethod
  amount: string | number
  paidDate: string
  note: string
}>({
  paymentMethod: 'BANK_TRANSFER',
  amount: '',
  paidDate: getTodayTaipeiDate(),
  note: '',
})

const paymentErrors = reactive<{
  paymentMethod?: string
  amount?: string
  paidDate?: string
  note?: string
}>({})

function openPaymentDialog() {
  if (!selectedPo.value) return
  paymentForm.paymentMethod = 'BANK_TRANSFER'
  paymentForm.amount = selectedPo.value.remainingPayableAmount
  paymentForm.paidDate = getTodayTaipeiDate()
  paymentForm.note = ''
  paymentErrors.paymentMethod = undefined
  paymentErrors.amount = undefined
  paymentErrors.paidDate = undefined
  paymentErrors.note = undefined
  paymentDialogOpen.value = true
}

async function submitPayment() {
  if (!selectedPo.value) return
  paymentErrors.paymentMethod = undefined
  paymentErrors.amount = undefined
  paymentErrors.paidDate = undefined
  paymentErrors.note = undefined

  const parsed = createPurchasePaymentSchema.safeParse({
    paymentMethod: paymentForm.paymentMethod,
    amount: paymentForm.amount,
    paidDate: paymentForm.paidDate,
    note: paymentForm.note || null,
  })

  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      const field = issue.path[0] as keyof typeof paymentErrors
      paymentErrors[field] = issue.message
    }
    return
  }

  const payload: CreatePurchasePaymentRequest = {
    paymentMethod: parsed.data.paymentMethod,
    amount: parsed.data.amount,
    paidAt: toTaipeiOffsetDateTime(parsed.data.paidDate),
    note: parsed.data.note || null,
  }

  const res = await paymentAction.execute(
    () => apiRequest(`/api/v1/purchase-orders/${selectedPo.value!.id}/payments`, {
      method: 'POST',
      body: payload,
    }),
    {
      successMessage: payload.paymentMethod === 'CASH'
        ? '現金付款已建立並立即核銷'
        : '匯款付款已建立（待確認入帳）',
    },
  )

  if (res) {
    paymentDialogOpen.value = false
    await refreshDetailAndList()
  }
}

async function handleReconcilePayment(paymentId: number) {
  const res = await reconcileAction.execute(
    () => apiRequest(`/api/v1/purchase-payments/${paymentId}/reconcile`, {
      method: 'POST',
      body: { reconciledAt: null },
    }),
    { successMessage: '匯款已確認入帳並完成核銷' },
  )
  if (res) {
    await refreshDetailAndList()
  }
}

async function handleVoidPayment(paymentId: number, paymentNo: string) {
  if (!window.confirm(`確定要作廢付款紀錄 ${paymentNo} 嗎？作廢後無法復原。`)) {
    return
  }
  const res = await voidPaymentAction.execute(
    () => apiRequest(`/api/v1/purchase-payments/${paymentId}/void`, { method: 'POST' }),
    { successMessage: `付款紀錄 ${paymentNo} 已作廢` },
  )
  if (res) {
    await refreshDetailAndList()
  }
}

// Credit Offset & Reverse
const offsetDialogOpen = ref(false)
const offsetAction = useAsyncAction()
const offsetForm = reactive<{ amount: string | number; note: string }>({ amount: '', note: '' })
const offsetErrors = reactive<{ amount?: string; note?: string }>({})

function openOffsetDialog() {
  if (!selectedPo.value) return
  const maxSuggested = Math.min(
    selectedPo.value.remainingPayableAmount,
    supplierCreditBalance.value ?? selectedPo.value.remainingPayableAmount,
  )
  offsetForm.amount = maxSuggested > 0 ? maxSuggested : ''
  offsetForm.note = ''
  offsetErrors.amount = undefined
  offsetErrors.note = undefined
  offsetDialogOpen.value = true
}

async function submitCreditOffset() {
  if (!selectedPo.value) return
  offsetErrors.amount = undefined
  offsetErrors.note = undefined

  const parsed = creditOffsetSchema.safeParse({
    amount: offsetForm.amount,
    note: offsetForm.note || null,
  })
  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      const field = issue.path[0] as keyof typeof offsetErrors
      offsetErrors[field] = issue.message
    }
    return
  }

  const payload: PurchaseOrderCreditOffsetRequest = {
    amount: parsed.data.amount,
    note: parsed.data.note || null,
  }

  const res = await offsetAction.execute(
    () => apiRequest(`/api/v1/purchase-orders/${selectedPo.value!.id}/credit-offset`, {
      method: 'POST',
      body: payload,
    }),
    { successMessage: '已使用廠商儲值金折抵本張進貨單' },
  )
  if (res) {
    offsetDialogOpen.value = false
    await refreshDetailAndList()
  }
}

const reverseOffsetDialogOpen = ref(false)
const reverseOffsetAction = useAsyncAction()
const reverseOffsetForm = reactive<{ amount: string | number | null; note: string }>({ amount: null, note: '' })
const reverseOffsetErrors = reactive<{ amount?: string; note?: string }>({})

function openReverseOffsetDialog() {
  reverseOffsetForm.amount = null
  reverseOffsetForm.note = ''
  reverseOffsetErrors.amount = undefined
  reverseOffsetErrors.note = undefined
  reverseOffsetDialogOpen.value = true
}

async function submitReverseOffset() {
  if (!selectedPo.value) return
  reverseOffsetErrors.amount = undefined
  reverseOffsetErrors.note = undefined

  const parsed = reverseCreditOffsetSchema.safeParse({
    amount: reverseOffsetForm.amount,
    note: reverseOffsetForm.note || null,
  })
  if (!parsed.success) {
    for (const issue of parsed.error.issues) {
      const field = issue.path[0] as keyof typeof reverseOffsetErrors
      reverseOffsetErrors[field] = issue.message
    }
    return
  }

  const payload: ReversePurchaseOrderCreditOffsetRequest = {
    amount: parsed.data.amount,
    note: parsed.data.note || null,
  }

  const res = await reverseOffsetAction.execute(
    () => apiRequest(`/api/v1/purchase-orders/${selectedPo.value!.id}/credit-offset/reverse`, {
      method: 'POST',
      body: payload,
    }),
    { successMessage: '已完成儲值金折抵沖正並還原廠商餘額' },
  )
  if (res) {
    reverseOffsetDialogOpen.value = false
    await refreshDetailAndList()
  }
}

// Void PO Dialog (High-risk write -> fullScreenOverlay: true)
const voidDialogOpen = ref(false)
const voidPoAction = useAsyncAction()
const voidForm = reactive<{ voidReason: string }>({ voidReason: '' })
const voidErrors = reactive<{ voidReason?: string }>({})
const voidFinancialBlock = ref<PurchaseVoidActiveFinancialsDetail | null>(null)
const voidStockShortages = ref<PurchaseVoidStockShortageDetail[]>([])

function openVoidPoDialog() {
  voidForm.voidReason = ''
  voidErrors.voidReason = undefined
  voidFinancialBlock.value = null
  voidStockShortages.value = []
  voidDialogOpen.value = true
}

function isFinancialBlockDetail(val: unknown): val is PurchaseVoidActiveFinancialsDetail {
  if (typeof val !== 'object' || val === null) return false
  const rec = val as Record<string, unknown>
  return typeof rec.activePaymentCount === 'number' && typeof rec.netCreditOffsetAmount === 'number'
}

function isStockShortageList(val: unknown): val is PurchaseVoidStockShortageDetail[] {
  return Array.isArray(val) && val.every((item) =>
    typeof item === 'object'
    && item !== null
    && typeof (item as Record<string, unknown>).internalSkuCode === 'string',
  )
}

async function submitVoidPo() {
  if (!selectedPo.value) return
  voidErrors.voidReason = undefined
  voidFinancialBlock.value = null
  voidStockShortages.value = []

  const parsed = voidPurchaseOrderSchema.safeParse({
    voidReason: voidForm.voidReason || null,
  })
  if (!parsed.success) {
    voidErrors.voidReason = parsed.error.issues[0]?.message
    return
  }

  const payload: VoidPurchaseOrderRequest = {
    voidReason: parsed.data.voidReason || null,
  }

  try {
    await voidPoAction.execute(
      () => apiRequest<PurchaseOrderDetailResponse>(`/api/v1/purchase-orders/${selectedPo.value!.id}/void`, {
        method: 'POST',
        body: payload,
      }),
      {
        fullScreenOverlay: true,
        overlayMessage: '進貨單作廢與庫存回沖處理中，請勿重複點擊...',
        successMessage: `進貨單 ${selectedPo.value.poNo} 已作廢`,
        showErrorToast: false,
        rethrow: true,
      },
    )
    voidDialogOpen.value = false
    await refreshDetailAndList()
  }
  catch (err: unknown) {
    if (err instanceof ApiClientError) {
      if (err.code === 'PURCHASE_VOID_HAS_ACTIVE_FINANCIALS' && isFinancialBlockDetail(err.details)) {
        voidFinancialBlock.value = err.details
        return
      }
      if (err.code === 'PURCHASE_VOID_INSUFFICIENT_STOCK' && isStockShortageList(err.details)) {
        voidStockShortages.value = err.details
        return
      }
    }
    uiStore.notifyError(extractErrorMessage(err, '作廢進貨單失敗'))
  }
}

onMounted(() => {
  void masterCache.fetchActiveSuppliers()
})
</script>
