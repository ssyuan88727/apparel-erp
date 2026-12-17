export type SalesOrderStatus = 'TO_SHIP' | 'SHIPPING' | 'COMPLETED' | 'CANCELLED'

export type SalesReturnStatus = 'PENDING_INSPECTION' | 'COMPLETED'

export type DefectiveDisposition = 'SCRAP' | 'PENDING_SUPPLIER_RETURN'

export interface ExcelColumnMappingResponse {
  id: number
  systemFieldKey: string
  excelHeaderName: string
  isRequired: boolean
  updatedAt: string
}

export interface ExcelColumnMappingItemRequest {
  systemFieldKey: string
  excelHeaderName: string
}

export interface UpdateExcelColumnMappingsRequest {
  mappings: ExcelColumnMappingItemRequest[]
}

export interface ManualReviewOrderReminder {
  platformOrderNo: string
  reason: string
}

export interface ShopeeImportSummaryResponse {
  totalProcessedOrders: number
  createdOrders: number
  updatedOrders: number
  skippedOrders: number
  ignoredUnpaidOrders: number
  salesReturnsCreated: number
  manualReviewOrders?: ManualReviewOrderReminder[]
}

export interface MissingExcelColumnDetail {
  systemFieldKey: string
  expectedHeaderName: string
}

export interface UnknownStatusErrorDetail {
  platformOrderNo: string
  rawStatus: string
}

export interface UnboundMappingErrorDetail {
  shopeeItemModelCode: string
  shopeeItemName: string | null
  shopeeModelName: string | null
}

export interface StockShortageErrorDetail {
  platformOrderNo: string
  internalSkuCode: string
  requiredQty: number
  currentOnHand: number
  shortageQty: number
}

export type BatchImportPhase =
  | 'PHASE_1_UNKNOWN_STATUS'
  | 'PHASE_1_UNBOUND_SKU'
  | 'PHASE_2_INSUFFICIENT_STOCK'

export interface BatchImportValidationDetails {
  phase: BatchImportPhase
  unknownOrderStatuses: UnknownStatusErrorDetail[]
  unboundMappings: UnboundMappingErrorDetail[]
  stockShortages: StockShortageErrorDetail[]
}

export interface SalesOrderSummaryResponse {
  id: number
  platformOrderNo: string
  status: SalesOrderStatus
  orderCreatedAt: string | null
  completedAt: string | null
  productTotalAmount: number
  buyerShippingFee: number
  sellerVoucher: number
  sellerCoinCashback: number
  transactionFee: number
  serviceFee: number
  paymentProcessingFee: number
  returnShippingFee: number
  totalCogs: number | null
  grossProfit: number | null
  itemCount: number
  totalQuantity: number
  totalReturnedQuantity: number
  createdAt: string
  updatedAt: string
}

export interface SalesOrderItemResponse {
  id: number
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  shopeeItemModelCode: string
  shopeeItemName: string | null
  quantity: number
  returnedQuantity: number
  unitPrice: number
  unitCostSnapshot: number | null
}

export interface SalesReturnItemResponse {
  id: number
  salesOrderItemId: number
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  shopeeItemModelCode: string
  shopeeItemName: string | null
  returnQty: number
  goodQty: number
  defectiveQty: number
  defectiveDisposition: DefectiveDisposition | null
  originalUnitCost: number
}

export interface SalesReturnResponse {
  id: number
  returnNo: string
  salesOrderId: number
  platformOrderNo: string
  status: SalesReturnStatus
  inspectedAt: string | null
  inspectedBy: number | null
  inspectedByName: string | null
  note: string | null
  totalReturnQty: number
  totalGoodQty: number
  totalDefectiveQty: number
  createdAt: string
  updatedAt: string
  items: SalesReturnItemResponse[]
}

export interface SalesOrderDetailResponse {
  id: number
  platformOrderNo: string
  status: SalesOrderStatus
  orderCreatedAt: string | null
  completedAt: string | null
  productTotalAmount: number
  buyerShippingFee: number
  sellerVoucher: number
  sellerCoinCashback: number
  transactionFee: number
  serviceFee: number
  paymentProcessingFee: number
  returnShippingFee: number
  totalCogs: number | null
  grossProfit: number | null
  itemCount: number
  totalQuantity: number
  totalReturnedQuantity: number
  createdAt: string
  updatedAt: string
  items: SalesOrderItemResponse[]
  salesReturns: SalesReturnResponse[]
}

export interface InspectSalesReturnItemRequest {
  itemId: number
  goodQty: number
  defectiveQty: number
  defectiveDisposition: DefectiveDisposition | null
}

export interface InspectSalesReturnRequest {
  items: InspectSalesReturnItemRequest[]
  note: string | null
}
