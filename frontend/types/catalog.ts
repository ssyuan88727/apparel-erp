export interface UploadImageResponse {
  imageUrl: string
}

export interface SkuResponse {
  id: number
  spuId: number
  internalSkuCode: string
  color: string
  size: string
  defaultRetailPrice: number | null
  imageUrl: string | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

export interface SpuResponse {
  id: number
  spuCode: string
  name: string
  category: string | null
  description: string | null
  imageUrl: string | null
  isActive: boolean
  createdAt: string
  updatedAt: string
  skus: SkuResponse[]
}

export interface CreateSkuItemRequest {
  internalSkuCode: string
  color: string
  size: string
  defaultRetailPrice: number | null
  imageUrl: string | null
}

export interface SpuBatchMatrixRequest {
  spuCode: string
  name: string
  category: string | null
  description: string | null
  imageUrl: string | null
  skus: CreateSkuItemRequest[]
}

export interface UpdateSpuRequest {
  name: string
  category: string | null
  description: string | null
  imageUrl: string | null
  isActive: boolean
}

export interface AddSkusToSpuRequest {
  skus: CreateSkuItemRequest[]
}

export interface UpdateStatusRequest {
  isActive: boolean
}

export interface UpdateSkuImageRequest {
  imageUrl: string | null
}

export interface SkuLookupItem {
  skuId: number
  spuId: number
  spuCode: string
  spuName: string
  internalSkuCode: string
  color: string
  size: string
  defaultRetailPrice: number | null
  imageUrl: string | null
  isActive: boolean
  supplierId: number | null
  supplierCode: string | null
  supplierName: string | null
  supplierSkuCode: string | null
  referencePurchasePrice: number | null
}

export interface SupplierResponse {
  id: number
  supplierCode: string
  name: string
  contactName: string | null
  phone: string | null
  bankAccount: string | null
  note: string | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

export interface CreateSupplierRequest {
  supplierCode: string
  name: string
  contactName: string | null
  phone: string | null
  bankAccount: string | null
  note: string | null
}

export interface UpdateSupplierRequest {
  name: string
  contactName: string | null
  phone: string | null
  bankAccount: string | null
  note: string | null
  isActive: boolean
}

export interface SupplierSkuMappingResponse {
  id: number
  supplierId: number
  supplierCode: string
  supplierName: string
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  supplierSkuCode: string
  referencePurchasePrice: number | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

export interface CreateSupplierSkuMappingRequest {
  supplierId: number
  skuId: number
  supplierSkuCode: string
  referencePurchasePrice: number | null
}

export interface PatchSupplierSkuMappingRequest {
  referencePurchasePrice?: number | null
  isActive?: boolean
}

export interface ShopeeSkuMappingResponse {
  id: number
  shopeeItemModelCode: string
  shopeeItemName: string | null
  shopeeModelName: string | null
  skuId: number
  internalSkuCode: string
  spuName: string
  color: string
  size: string
  isActive: boolean
  createdAt: string
  updatedAt: string
}

export interface CreateShopeeSkuMappingRequest {
  shopeeItemModelCode: string
  shopeeItemName: string | null
  shopeeModelName: string | null
  skuId: number
}

export interface PatchShopeeSkuMappingRequest {
  shopeeItemName?: string | null
  shopeeModelName?: string | null
  skuId?: number
  isActive?: boolean
}
