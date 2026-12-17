export interface DashboardKpiResponse {
  shortageSkuCount: number
  pendingInspectionReturnCount: number
  pendingTransferPaymentCount: number
  pendingTransferPaymentAmount: number
  monthlyCompletedOrderCount: number
  monthlyRevenue: number
  monthlyGrossProfit: number
}

export interface DailySalesTrendPoint {
  date: string
  orderCount: number
  revenue: number
  grossProfit: number
}

export interface TopSellingSkuResponse {
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  grossQuantity: number
  returnedQuantity: number
  netQuantity: number
}

export interface DashboardSummaryResponse {
  kpis: DashboardKpiResponse
  dailySalesTrend: DailySalesTrendPoint[]
  topSellingSkus: TopSellingSkuResponse[]
}
