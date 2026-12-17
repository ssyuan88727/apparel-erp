export type AdjustmentReasonType = 'SURPLUS' | 'DEFICIT' | 'SCRAP'

export interface InventoryOverviewItem {
  skuId: number
  spuId: number
  spuCode: string
  spuName: string
  internalSkuCode: string
  color: string
  size: string
  imageUrl: string | null
  skuActive: boolean
  onHand: number
  reserved: number
  available: number
  avgUnitCost: number
  updatedAt: string
}

export interface InventoryLedgerItem {
  id: number
  skuId: number
  changeType: string
  referenceType: string
  referenceId: number
  onHandBefore: number
  onHandDelta: number
  onHandAfter: number
  reservedBefore: number
  reservedDelta: number
  reservedAfter: number
  avgUnitCostBefore: number
  transactionUnitCost: number
  avgUnitCostAfter: number
  note: string | null
  createdBy: number
  createdByName: string | null
  createdAt: string
}

export interface InventoryAdjustmentItemResponse {
  id: number
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  quantity: number
  unitCostSnapshot: number
  note: string | null
}

export interface InventoryAdjustmentResponse {
  id: number
  adjustmentNo: string
  reasonType: AdjustmentReasonType
  status: string
  adjustedAt: string
  note: string | null
  createdBy: number
  createdAt: string
  items: InventoryAdjustmentItemResponse[]
}

export interface CreateInventoryAdjustmentItemRequest {
  skuId: number
  quantity: number
  unitCost: number | null
  note: string | null
}

export interface CreateInventoryAdjustmentRequest {
  reasonType: AdjustmentReasonType
  adjustedAt: string | null
  note: string | null
  items: CreateInventoryAdjustmentItemRequest[]
}
