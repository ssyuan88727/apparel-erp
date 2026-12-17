import type { CostVarianceType, OperatingExpenseType } from '~/types/finance'
import type { AdjustmentReasonType } from '~/types/inventory'
import type {
  ManualCreditEntryType,
  PaymentMethod,
  PurchaseOrderPaymentStatus,
  PurchaseOrderStatus,
  PurchasePaymentStatus,
  SupplierCreditEntryType,
} from '~/types/purchasing'
import type {
  DefectiveDisposition,
  SalesOrderStatus,
  SalesReturnStatus,
} from '~/types/sales'

export interface SelectOption<T> {
  readonly title: string
  readonly value: T
}

export interface EnumMeta {
  readonly label: string
  readonly color: string
}

export const TABLE_ITEMS_PER_PAGE_OPTIONS = [10, 20, 50, 100] as const

// ============================================================================
// 1. 啟用狀態（全站主檔共用）
// ============================================================================
export type ActiveStatusFilterValue = boolean | null

export const ACTIVE_STATUS_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '啟用', value: true },
  { title: '停用', value: false },
] as const satisfies readonly SelectOption<ActiveStatusFilterValue>[]

export function getActiveStatusMeta(isActive: boolean): EnumMeta {
  return isActive
    ? { label: '啟用', color: 'success' }
    : { label: '停用', color: 'secondary' }
}

// ============================================================================
// 2. 進貨單狀態
// ============================================================================
export const PURCHASE_ORDER_STATUS_META: Record<PurchaseOrderStatus, EnumMeta> = {
  POSTED: { label: '已過帳', color: 'success' },
  VOIDED: { label: '已作廢', color: 'secondary' },
} as const

export const PURCHASE_ORDER_STATUS_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '已過帳', value: 'POSTED' },
  { title: '已作廢', value: 'VOIDED' },
] as const satisfies readonly SelectOption<PurchaseOrderStatus | null>[]

export function getPurchaseOrderStatusMeta(status: PurchaseOrderStatus): EnumMeta {
  return PURCHASE_ORDER_STATUS_META[status]
}

// ============================================================================
// 3. 進貨單付款狀態 / 付款方式 / 付款紀錄狀態
// ============================================================================
export const PURCHASE_ORDER_PAYMENT_STATUS_META: Record<PurchaseOrderPaymentStatus, EnumMeta> = {
  PAID: { label: '已結清', color: 'success' },
  PENDING_CONFIRMATION: { label: '待確認', color: 'warning' },
  PARTIAL: { label: '部分付款', color: 'primary' },
  UNPAID: { label: '未付款', color: 'error' },
  VOIDED: { label: '已作廢', color: 'secondary' },
} as const

export function getPurchaseOrderPaymentStatusMeta(status: PurchaseOrderPaymentStatus): EnumMeta {
  return PURCHASE_ORDER_PAYMENT_STATUS_META[status]
}

export const PAYMENT_METHOD_META: Record<PaymentMethod, EnumMeta> = {
  CASH: { label: '現金', color: 'secondary' },
  BANK_TRANSFER: { label: '匯款', color: 'secondary' },
} as const

export const PAYMENT_METHOD_OPTIONS = [
  { title: '現金（立即核銷）', value: 'CASH' },
  { title: '匯款（待確認入帳）', value: 'BANK_TRANSFER' },
] as const satisfies readonly SelectOption<PaymentMethod>[]

export function getPaymentMethodMeta(method: PaymentMethod): EnumMeta {
  return PAYMENT_METHOD_META[method]
}

export const PURCHASE_PAYMENT_STATUS_META: Record<PurchasePaymentStatus, EnumMeta> = {
  RECONCILED: { label: '已核銷', color: 'success' },
  PENDING_CONFIRMATION: { label: '待確認', color: 'warning' },
  VOIDED: { label: '已作廢', color: 'secondary' },
} as const

export function getPurchasePaymentStatusMeta(status: PurchasePaymentStatus): EnumMeta {
  return PURCHASE_PAYMENT_STATUS_META[status]
}

// ============================================================================
// 4. 廠商儲值金異動類型
// ============================================================================
export const SUPPLIER_CREDIT_ENTRY_TYPE_META: Record<SupplierCreditEntryType, EnumMeta> = {
  PURCHASE_RETURN: { label: '廠商退貨', color: 'success' },
  PURCHASE_OFFSET: { label: '進貨折抵', color: 'primary' },
  VOID_REVERSAL: { label: '折抵沖正', color: 'warning' },
  OPENING_BALANCE: { label: '期初儲值', color: 'success' },
  WITHDRAWAL_WRITEOFF: { label: '提領沖銷', color: 'error' },
} as const

export const SUPPLIER_CREDIT_ENTRY_TYPE_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '廠商退貨 (+)', value: 'PURCHASE_RETURN' },
  { title: '進貨折抵 (-)', value: 'PURCHASE_OFFSET' },
  { title: '折抵沖正 (+)', value: 'VOID_REVERSAL' },
  { title: '期初儲值 (+)', value: 'OPENING_BALANCE' },
  { title: '提領沖銷 (-)', value: 'WITHDRAWAL_WRITEOFF' },
] as const satisfies readonly SelectOption<SupplierCreditEntryType | null>[]

export const MANUAL_CREDIT_ENTRY_TYPE_OPTIONS = [
  { title: '期初儲值 (+)', value: 'OPENING_BALANCE' },
  { title: '提領沖銷 (-)', value: 'WITHDRAWAL_WRITEOFF' },
] as const satisfies readonly SelectOption<ManualCreditEntryType>[]

export function getSupplierCreditEntryTypeMeta(type: SupplierCreditEntryType): EnumMeta {
  return SUPPLIER_CREDIT_ENTRY_TYPE_META[type]
}

// ============================================================================
// 5. 營業費用類型與成本價差類型
// ============================================================================
export const OPERATING_EXPENSE_TYPE_META: Record<OperatingExpenseType, EnumMeta> = {
  PURCHASE_SHIPPING: { label: '進貨運費', color: 'primary' },
  PACKAGING: { label: '包材耗材', color: 'secondary' },
  MISC: { label: '其他雜費', color: 'warning' },
} as const

export const OPERATING_EXPENSE_TYPE_OPTIONS = [
  { title: '進貨運費', value: 'PURCHASE_SHIPPING' },
  { title: '包材耗材', value: 'PACKAGING' },
  { title: '其他雜費', value: 'MISC' },
] as const satisfies readonly SelectOption<OperatingExpenseType>[]

export const OPERATING_EXPENSE_TYPE_FILTER_OPTIONS = [
  { title: '全部', value: null },
  ...OPERATING_EXPENSE_TYPE_OPTIONS,
] as const satisfies readonly SelectOption<OperatingExpenseType | null>[]

export function getOperatingExpenseTypeMeta(type: OperatingExpenseType): EnumMeta {
  return OPERATING_EXPENSE_TYPE_META[type]
}

export const COST_VARIANCE_TYPE_META: Record<CostVarianceType, EnumMeta> = {
  PURCHASE_RETURN_VARIANCE: { label: '退貨價差', color: 'primary' },
  PURCHASE_VOID_VARIANCE: { label: '作廢價差', color: 'warning' },
} as const

export const COST_VARIANCE_TYPE_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '退貨價差', value: 'PURCHASE_RETURN_VARIANCE' },
  { title: '作廢價差', value: 'PURCHASE_VOID_VARIANCE' },
] as const satisfies readonly SelectOption<CostVarianceType | null>[]

export function getCostVarianceTypeMeta(type: CostVarianceType): EnumMeta {
  return COST_VARIANCE_TYPE_META[type]
}

// ============================================================================
// 6. 盤點調整類型與庫存異動流水類型
// ============================================================================
export const ADJUSTMENT_REASON_TYPE_META: Record<AdjustmentReasonType, EnumMeta> = {
  SURPLUS: { label: '盤盈 / 期初', color: 'success' },
  DEFICIT: { label: '盤虧', color: 'warning' },
  SCRAP: { label: '報廢', color: 'error' },
} as const

export const ADJUSTMENT_REASON_TYPE_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '盤盈 / 期初', value: 'SURPLUS' },
  { title: '盤虧', value: 'DEFICIT' },
  { title: '報廢', value: 'SCRAP' },
] as const satisfies readonly SelectOption<AdjustmentReasonType | null>[]

export const ADJUSTMENT_REASON_TYPE_OPTIONS = [
  { title: '盤盈 / 期初（+）', value: 'SURPLUS' },
  { title: '盤虧（-）', value: 'DEFICIT' },
  { title: '報廢（-）', value: 'SCRAP' },
] as const satisfies readonly SelectOption<AdjustmentReasonType>[]

export function getAdjustmentReasonMeta(type: AdjustmentReasonType): EnumMeta {
  return ADJUSTMENT_REASON_TYPE_META[type]
}

export const INVENTORY_CHANGE_TYPE_META: Record<string, EnumMeta> = {
  PURCHASE_IN: { label: '進貨入庫', color: 'success' },
  PURCHASE_VOID_OUT: { label: '進貨作廢', color: 'error' },
  PURCHASE_RETURN_OUT: { label: '廠商退貨', color: 'primary' },
  ADJUSTMENT_SURPLUS: { label: '盤盈調整', color: 'success' },
  ADJUSTMENT_DEFICIT: { label: '盤虧調整', color: 'error' },
  ADJUSTMENT_SCRAP: { label: '報廢調整', color: 'error' },
  SALES_RESERVE: { label: '訂單鎖定', color: 'warning' },
  SALES_UNRESERVE: { label: '訂單解鎖', color: 'warning' },
  SALES_SHIP_OUT: { label: '銷售出庫', color: 'primary' },
  SALES_RETURN_GOOD_IN: { label: '銷退回沖', color: 'success' },
} as const

export function getInventoryChangeTypeMeta(type: string): EnumMeta {
  return INVENTORY_CHANGE_TYPE_META[type] ?? { label: type, color: 'primary' }
}

// ============================================================================
// 7. 銷售訂單狀態、銷退驗收狀態與瑕疵品處置方式
// ============================================================================
export const SALES_ORDER_STATUS_META: Record<SalesOrderStatus, EnumMeta> = {
  TO_SHIP: { label: '待出貨', color: 'warning' },
  SHIPPING: { label: '運送中', color: 'primary' },
  COMPLETED: { label: '已完成', color: 'success' },
  CANCELLED: { label: '不成立', color: 'secondary' },
} as const

export const SALES_ORDER_STATUS_FILTER_OPTIONS = [
  { title: '全部', value: null },
  { title: '待出貨', value: 'TO_SHIP' },
  { title: '運送中', value: 'SHIPPING' },
  { title: '已完成', value: 'COMPLETED' },
  { title: '不成立', value: 'CANCELLED' },
] as const satisfies readonly SelectOption<SalesOrderStatus | null>[]

export function getSalesOrderStatusMeta(status: SalesOrderStatus): EnumMeta {
  return SALES_ORDER_STATUS_META[status]
}

export const SALES_RETURN_STATUS_META: Record<SalesReturnStatus, EnumMeta> = {
  PENDING_INSPECTION: { label: '待驗收', color: 'warning' },
  COMPLETED: { label: '已結案', color: 'success' },
} as const

export const SALES_RETURN_STATUS_FILTER_OPTIONS = [
  { title: '待驗收', value: 'PENDING_INSPECTION' },
  { title: '已結案', value: 'COMPLETED' },
  { title: '全部', value: null },
] as const satisfies readonly SelectOption<SalesReturnStatus | null>[]

export function getSalesReturnStatusMeta(status: SalesReturnStatus): EnumMeta {
  return SALES_RETURN_STATUS_META[status]
}

export const DEFECTIVE_DISPOSITION_META: Record<DefectiveDisposition, EnumMeta> = {
  SCRAP: { label: '報廢', color: 'error' },
  PENDING_SUPPLIER_RETURN: { label: '待退廠商', color: 'warning' },
} as const

export const DEFECTIVE_DISPOSITION_OPTIONS = [
  { title: '報廢', value: 'SCRAP' },
  { title: '待退廠商', value: 'PENDING_SUPPLIER_RETURN' },
] as const satisfies readonly SelectOption<DefectiveDisposition>[]

export function getDefectiveDispositionMeta(disposition: DefectiveDisposition): EnumMeta {
  return DEFECTIVE_DISPOSITION_META[disposition]
}
