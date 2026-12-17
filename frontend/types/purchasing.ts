export type PurchaseOrderStatus = 'POSTED' | 'VOIDED'

export type PurchaseOrderPaymentStatus =
  | 'UNPAID'
  | 'PARTIAL'
  | 'PENDING_CONFIRMATION'
  | 'PAID'
  | 'VOIDED'

export type PaymentMethod = 'CASH' | 'BANK_TRANSFER'

export type PurchasePaymentStatus = 'PENDING_CONFIRMATION' | 'RECONCILED' | 'VOIDED'

export type SupplierCreditEntryType =
  | 'PURCHASE_RETURN'
  | 'PURCHASE_OFFSET'
  | 'VOID_REVERSAL'
  | 'WITHDRAWAL_WRITEOFF'
  | 'OPENING_BALANCE'

export type ManualCreditEntryType = 'OPENING_BALANCE' | 'WITHDRAWAL_WRITEOFF'

export interface PurchaseOrderSummaryResponse {
  id: number
  poNo: string
  supplierId: number
  supplierCode: string
  supplierName: string
  status: PurchaseOrderStatus
  totalAmount: number
  reconciledPaidAmount: number
  pendingPaidAmount: number
  activePaidAmount: number
  netCreditOffsetAmount: number
  remainingPayableAmount: number
  paymentStatus: PurchaseOrderPaymentStatus
  purchasedAt: string
  note: string | null
  voidedAt: string | null
  voidReason: string | null
  createdBy: number
  createdByName: string
  createdAt: string
  updatedAt: string
}

export interface PurchaseOrderItemResponse {
  id: number
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  supplierSkuCode: string | null
  quantity: number
  unitCost: number
  lineAmount: number
}

export interface PurchasePaymentResponse {
  id: number
  paymentNo: string
  purchaseOrderId: number
  poNo: string
  supplierId: number
  supplierName: string
  paymentMethod: PaymentMethod
  amount: number
  status: PurchasePaymentStatus
  paidAt: string
  reconciledAt: string | null
  voidedAt: string | null
  note: string | null
  createdBy: number
  createdByName: string
  createdAt: string
  updatedAt: string
}

export interface SupplierCreditLedgerItemResponse {
  id: number
  supplierId: number
  entryType: SupplierCreditEntryType
  referenceType: string | null
  referenceId: number | null
  referenceNo: string | null
  amount: number
  balanceAfter: number
  note: string | null
  createdBy: number
  createdByName: string
  createdAt: string
}

export interface PurchaseOrderDetailResponse {
  id: number
  poNo: string
  supplierId: number
  supplierCode: string
  supplierName: string
  status: PurchaseOrderStatus
  totalAmount: number
  reconciledPaidAmount: number
  pendingPaidAmount: number
  activePaidAmount: number
  netCreditOffsetAmount: number
  remainingPayableAmount: number
  paymentStatus: PurchaseOrderPaymentStatus
  voidVarianceAmount: number | null
  purchasedAt: string
  note: string | null
  voidedAt: string | null
  voidReason: string | null
  createdBy: number
  createdByName: string
  createdAt: string
  updatedAt: string
  items: PurchaseOrderItemResponse[]
  payments: PurchasePaymentResponse[]
  creditOffsets: SupplierCreditLedgerItemResponse[]
}

export interface CreatePurchaseOrderItemRequest {
  skuId: number
  supplierSkuCode: string | null
  quantity: number
  unitCost: number
}

export interface CreatePurchaseOrderRequest {
  supplierId: number
  purchasedAt: string | null
  note: string | null
  items: CreatePurchaseOrderItemRequest[]
}

export interface VoidPurchaseOrderRequest {
  voidReason: string | null
}

export interface PurchaseVoidActiveFinancialsDetail {
  activePaymentCount: number
  netCreditOffsetAmount: number
}

export interface PurchaseVoidStockShortageDetail {
  skuId: number
  internalSkuCode: string
  requiredQty: number
  currentOnHand: number
}

export interface CreatePurchasePaymentRequest {
  paymentMethod: PaymentMethod
  amount: number
  paidAt: string | null
  note: string | null
}

export interface ReconcilePurchasePaymentRequest {
  reconciledAt: string | null
}

export interface PurchaseOrderCreditOffsetRequest {
  amount: number
  note: string | null
}

export interface ReversePurchaseOrderCreditOffsetRequest {
  amount: number | null
  note: string | null
}

export interface PurchaseReturnItemResponse {
  id: number
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  quantity: number
  unitCostSnapshot: number
  refundAmount: number
}

export interface PurchaseReturnResponse {
  id: number
  returnNo: string
  supplierId: number
  supplierCode: string
  supplierName: string
  status: string
  creditRefundAmount: number
  deductedInventoryCost: number
  varianceAmount: number
  returnedAt: string
  note: string | null
  createdBy: number
  createdByName: string
  createdAt: string
  items: PurchaseReturnItemResponse[]
}

export interface CreatePurchaseReturnItemRequest {
  skuId: number
  quantity: number
  refundAmount: number
}

export interface CreatePurchaseReturnRequest {
  supplierId: number
  returnedAt: string | null
  note: string | null
  items: CreatePurchaseReturnItemRequest[]
}

export interface SupplierCreditLedgerPageResponse {
  supplierId: number
  supplierCode: string
  supplierName: string
  currentBalance: number
  ledger: import('./api').PageResponse<SupplierCreditLedgerItemResponse>
}

export interface ManualSupplierCreditRequest {
  entryType: ManualCreditEntryType
  amount: number
  note: string | null
}
