export type OperatingExpenseType = 'PURCHASE_SHIPPING' | 'PACKAGING' | 'MISC'

export type CostVarianceType = 'PURCHASE_RETURN_VARIANCE' | 'PURCHASE_VOID_VARIANCE'

export type CostVarianceReferenceType = 'PURCHASE_RETURN' | 'PURCHASE_ORDER'

export interface OperatingExpenseResponse {
  id: number
  expenseNo: string
  expenseType: OperatingExpenseType
  purchaseOrderId: number | null
  poNo: string | null
  amount: number
  incurredAt: string
  note: string | null
  createdBy: number
  createdByName: string
  createdAt: string
}

export interface CreateOperatingExpenseRequest {
  expenseType: OperatingExpenseType
  purchaseOrderId: number | null
  amount: number
  incurredAt: string | null
  note: string | null
}

export interface CostVarianceResponse {
  id: number
  varianceType: CostVarianceType
  referenceType: CostVarianceReferenceType
  referenceId: number
  referenceNo: string | null
  varianceAmount: number
  occurredAt: string
  note: string | null
  createdBy: number
  createdByName: string
  createdAt: string
}
