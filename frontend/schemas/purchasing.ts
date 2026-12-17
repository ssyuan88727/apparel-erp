import { z } from 'zod'

const purchaseOrderItemSchema = z.object({
  skuId: z
    .number({ required_error: '請選擇 SKU', invalid_type_error: '請選擇 SKU' })
    .positive('請選擇有效 SKU'),
  supplierSkuCode: z.string().trim().max(100, '廠商貨號不可超過 100 字元').nullable().optional(),
  quantity: z
    .coerce
    .number({ invalid_type_error: '進貨數量須為正整數' })
    .int('進貨數量須為整數')
    .min(1, '進貨數量必須大於 0'),
  unitCost: z
    .coerce
    .number({ invalid_type_error: '進貨單價須為數字' })
    .min(0, '進貨單價不可為負數'),
})

export const createPurchaseOrderSchema = z
  .object({
    supplierId: z
      .number({ required_error: '請選擇廠商', invalid_type_error: '請選擇廠商' })
      .positive('請選擇有效廠商'),
    purchasedDate: z.string().trim().min(1, '請選擇進貨日期'),
    note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
    items: z.array(purchaseOrderItemSchema).min(1, '至少須新增一筆進貨明細'),
  })
  .superRefine((data, ctx) => {
    const seenSkuIds = new Set<number>()
    data.items.forEach((item, index) => {
      if (seenSkuIds.has(item.skuId)) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'skuId'],
          message: '同一張進貨單不可重複選擇相同 SKU',
        })
      }
      seenSkuIds.add(item.skuId)
    })
  })

export const voidPurchaseOrderSchema = z.object({
  voidReason: z.string().trim().max(500, '作廢原因不可超過 500 字元').nullable().optional(),
})

export const createPurchasePaymentSchema = z.object({
  paymentMethod: z.enum(['CASH', 'BANK_TRANSFER'], {
    required_error: '請選擇付款方式',
  }),
  amount: z
    .coerce
    .number({ invalid_type_error: '付款金額須為數字' })
    .min(0.01, '付款金額必須大於 0'),
  paidDate: z.string().trim().min(1, '請選擇付款日期'),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})

export const creditOffsetSchema = z.object({
  amount: z
    .coerce
    .number({ invalid_type_error: '折抵金額須為數字' })
    .min(0.01, '折抵金額必須大於 0'),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})

export const reverseCreditOffsetSchema = z.object({
  amount: z
    .union([z.number(), z.string(), z.null(), z.undefined()])
    .transform((val) => {
      if (val === '' || val === null || val === undefined) return null
      const parsed = typeof val === 'number' ? val : Number(val)
      return Number.isNaN(parsed) ? Number.NaN : parsed
    })
    .refine((val) => val === null || (!Number.isNaN(val) && val >= 0.01), {
      message: '沖正金額須大於 0（留空代表全額沖正）',
    }),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})

const purchaseReturnItemSchema = z.object({
  skuId: z
    .number({ required_error: '請選擇 SKU', invalid_type_error: '請選擇 SKU' })
    .positive('請選擇有效 SKU'),
  quantity: z
    .coerce
    .number({ invalid_type_error: '退貨數量須為正整數' })
    .int('退貨數量須為整數')
    .min(1, '退貨數量必須大於 0'),
  refundAmount: z
    .coerce
    .number({ invalid_type_error: '退還儲值金須為數字' })
    .min(0, '退還儲值金不可為負數'),
})

export const createPurchaseReturnSchema = z
  .object({
    supplierId: z
      .number({ required_error: '請選擇廠商', invalid_type_error: '請選擇廠商' })
      .positive('請選擇有效廠商'),
    returnedDate: z.string().trim().min(1, '請選擇退貨日期'),
    note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
    items: z.array(purchaseReturnItemSchema).min(1, '至少須新增一筆退貨明細'),
  })
  .superRefine((data, ctx) => {
    const seenSkuIds = new Set<number>()
    data.items.forEach((item, index) => {
      if (seenSkuIds.has(item.skuId)) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'skuId'],
          message: '同一張退貨單不可重複選擇相同 SKU',
        })
      }
      seenSkuIds.add(item.skuId)
    })
  })

export const manualSupplierCreditSchema = z.object({
  entryType: z.enum(['OPENING_BALANCE', 'WITHDRAWAL_WRITEOFF'], {
    required_error: '請選擇分錄類型',
  }),
  amount: z
    .coerce
    .number({ invalid_type_error: '金額須為數字' })
    .min(0.01, '金額必須大於 0'),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})
