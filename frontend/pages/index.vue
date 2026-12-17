<template>
  <div>
    <div class="d-flex align-center justify-space-between mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">營運儀表板</h1>
      <v-tooltip text="重新整理" location="bottom">
        <template #activator="{ props: tooltipProps }">
          <v-btn
            v-bind="tooltipProps"
            icon="mdi-refresh"
            variant="text"
            color="secondary"
            size="small"
            :loading="loading"
            :disabled="loading"
            @click="loadSummary"
          />
        </template>
      </v-tooltip>
    </div>

    <v-alert v-if="error" type="error" class="mb-4">
      {{ error }}
    </v-alert>

    <!-- 4 Operational KPI Cards -->
    <v-row dense class="mb-4">
      <!-- 1. 待採購缺口 SKU 數 -->
      <v-col cols="12" sm="6" lg="3">
        <v-card
          class="pa-4 erp-clickable-card"
          color="surface"
          @click="navigateTo('/inventory?shortageOnly=true')"
        >
          <div class="d-flex align-center justify-space-between mb-2">
            <span class="text-body-2 font-weight-medium text-secondary">待採購缺口 SKU 數</span>
            <v-icon
              icon="mdi-alert-circle-outline"
              :color="(kpis?.shortageSkuCount ?? 0) > 0 ? 'error' : 'secondary'"
              size="20"
            />
          </div>
          <div
            class="text-h4 font-weight-bold tabular-nums mb-1"
            :class="(kpis?.shortageSkuCount ?? 0) > 0 ? 'text-error' : 'text-secondary'"
          >
            {{ formatNumber(kpis?.shortageSkuCount ?? 0) }}
            <span class="text-body-2 font-weight-regular text-medium-emphasis">SKU</span>
          </div>
          <div class="text-caption text-medium-emphasis d-flex align-center">
            點擊前往庫存缺口清單
            <v-icon icon="mdi-chevron-right" size="14" class="ml-1" />
          </div>
        </v-card>
      </v-col>

      <!-- 2. 待驗收銷退單數 -->
      <v-col cols="12" sm="6" lg="3">
        <v-card
          class="pa-4 erp-clickable-card"
          color="surface"
          @click="navigateTo('/sales/returns')"
        >
          <div class="d-flex align-center justify-space-between mb-2">
            <span class="text-body-2 font-weight-medium text-secondary">待驗收銷退單數</span>
            <v-icon
              icon="mdi-package-variant-remove"
              :color="(kpis?.pendingInspectionReturnCount ?? 0) > 0 ? 'warning' : 'secondary'"
              size="20"
            />
          </div>
          <div
            class="text-h4 font-weight-bold tabular-nums mb-1"
            :class="(kpis?.pendingInspectionReturnCount ?? 0) > 0 ? 'text-warning' : 'text-secondary'"
          >
            {{ formatNumber(kpis?.pendingInspectionReturnCount ?? 0) }}
            <span class="text-body-2 font-weight-regular text-medium-emphasis">筆</span>
          </div>
          <div class="text-caption text-medium-emphasis d-flex align-center">
            前往銷退驗收
            <v-icon icon="mdi-chevron-right" size="14" class="ml-1" />
          </div>
        </v-card>
      </v-col>

      <!-- 3. 待確認匯款 -->
      <v-col cols="12" sm="6" lg="3">
        <v-card
          class="pa-4 erp-clickable-card"
          color="surface"
          @click="navigateTo('/purchasing/orders')"
        >
          <div class="d-flex align-center justify-space-between mb-2">
            <span class="text-body-2 font-weight-medium text-secondary">待確認匯款</span>
            <v-icon
              icon="mdi-bank-transfer"
              :color="(kpis?.pendingTransferPaymentCount ?? 0) > 0 ? 'warning' : 'secondary'"
              size="20"
            />
          </div>
          <div
            class="text-h5 font-weight-bold tabular-nums mb-1"
            :class="(kpis?.pendingTransferPaymentCount ?? 0) > 0 ? 'text-warning' : 'text-secondary'"
          >
            {{ formatCurrency(kpis?.pendingTransferPaymentAmount ?? 0, 2) }}
          </div>
          <div class="text-caption text-medium-emphasis d-flex align-center justify-space-between">
            <span>共 {{ formatNumber(kpis?.pendingTransferPaymentCount ?? 0) }} 筆待廠商確認入帳</span>
            <v-icon icon="mdi-chevron-right" size="14" />
          </div>
        </v-card>
      </v-col>

      <!-- 4. 本月已完成訂單與毛利 -->
      <v-col cols="12" sm="6" lg="3">
        <v-card class="pa-4" color="surface">
          <div class="d-flex align-center justify-space-between mb-2">
            <span class="text-body-2 font-weight-medium text-secondary">本月已完成訂單</span>
            <v-icon icon="mdi-check-decagram-outline" color="success" size="20" />
          </div>
          <div class="text-h5 font-weight-bold tabular-nums text-success mb-1">
            {{ formatCurrency(kpis?.monthlyGrossProfit ?? 0, 2) }}
            <span class="text-caption font-weight-medium text-medium-emphasis ml-1">毛利</span>
          </div>
          <div class="text-caption text-medium-emphasis tabular-nums">
            {{ formatNumber(kpis?.monthlyCompletedOrderCount ?? 0) }} 筆 ／ 營收
            {{ formatCurrency(kpis?.monthlyRevenue ?? 0, 2) }}
          </div>
        </v-card>
      </v-col>
    </v-row>

    <!-- Charts Row -->
    <v-row dense>
      <v-col cols="12" lg="7">
        <DashboardSalesTrendChart :points="summary?.dailySalesTrend ?? []" />
      </v-col>
      <v-col cols="12" lg="5">
        <DashboardTopSkuBarChart :items="summary?.topSellingSkus ?? []" />
      </v-col>
    </v-row>
  </div>
</template>

<script setup lang="ts">
import type { DashboardSummaryResponse } from '~/types/dashboard'
import { apiRequest } from '~/utils/apiClient'
import { formatCurrency, formatNumber } from '~/utils/formatters'

const summary = ref<DashboardSummaryResponse | null>(null)
const { loading, error, execute } = useAsyncAction()

const kpis = computed(() => summary.value?.kpis ?? null)

async function loadSummary() {
  const data = await execute(
    () => apiRequest<DashboardSummaryResponse>('/api/v1/dashboard/summary'),
    { showErrorToast: false, errorMessage: '無法載入儀表板資料' },
  )
  if (data) {
    summary.value = data
  }
}

onMounted(() => {
  void loadSummary()
})
</script>
