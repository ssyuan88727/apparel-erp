import { z } from 'zod'

const optionalNullablePrice = z
  .union([z.number(), z.string(), z.null(), z.undefined()])
  .transform((val) => {
    if (val === '' || val === null || val === undefined) return null
    const parsed = typeof val === 'number' ? val : Number(val)
    return Number.isNaN(parsed) ? Number.NaN : parsed
  })
  .refine((val) => val === null || (!Number.isNaN(val) && val >= 0), {
    message: '金額須為大於或等於 0 的數字',
  })

export const skuMatrixItemSchema = z.object({
  internalSkuCode: z
    .string()
    .trim()
    .min(1, '內部 SKU 編碼不可為空')
    .max(64, '內部 SKU 編碼不可超過 64 字元'),
  color: z.string().trim().min(1, '顏色不可為空').max(50, '顏色不可超過 50 字元'),
  size: z.string().trim().min(1, '尺碼不可為空').max(50, '尺碼不可超過 50 字元'),
  defaultRetailPrice: optionalNullablePrice,
  imageUrl: z.string().max(500).nullable().optional(),
})

export const spuBatchMatrixSchema = z.object({
  spuCode: z
    .string()
    .trim()
    .min(1, '請輸入 SPU 款號')
    .max(64, 'SPU 款號不可超過 64 字元'),
  name: z
    .string()
    .trim()
    .min(1, '請輸入商品品名')
    .max(200, '商品品名不可超過 200 字元'),
  category: z.string().trim().max(100, '分類不可超過 100 字元').nullable().optional(),
  description: z.string().trim().max(1000, '描述不可超過 1000 字元').nullable().optional(),
  imageUrl: z.string().max(500).nullable().optional(),
  skus: z
    .array(skuMatrixItemSchema)
    .min(1, '至少須建立一筆 SKU 規格')
    .superRefine((rows, ctx) => {
      const seenCodes = new Map<string, number>()
      const seenSpecs = new Map<string, number>()
      rows.forEach((row, index) => {
        const codeKey = (row.internalSkuCode ?? '').trim().toUpperCase()
        if (codeKey) {
          if (seenCodes.has(codeKey)) {
            ctx.addIssue({
              code: z.ZodIssueCode.custom,
              path: [index, 'internalSkuCode'],
              message: `重複的內部 SKU 編碼：${row.internalSkuCode}`,
            })
          }
          else {
            seenCodes.set(codeKey, index)
          }
        }
        const specKey = `${(row.color ?? '').trim().toUpperCase()}__${(row.size ?? '').trim().toUpperCase()}`
        if (seenSpecs.has(specKey)) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: [index, 'size'],
            message: `重複的顏色/尺碼組合：${row.color} / ${row.size}`,
          })
        }
        else {
          seenSpecs.set(specKey, index)
        }
      })
    }),
})

export const spuEditSchema = z.object({
  name: z.string().trim().min(1, '請輸入商品品名').max(200, '商品品名不可超過 200 字元'),
  category: z.string().trim().max(100, '分類不可超過 100 字元').nullable().optional(),
  description: z.string().trim().max(1000, '描述不可超過 1000 字元').nullable().optional(),
  imageUrl: z.string().max(500).nullable().optional(),
  isActive: z.boolean(),
})

export const addSingleSkuSchema = z.object({
  internalSkuCode: z.string().trim().min(1, '請輸入內部 SKU 編碼').max(64, '不可超過 64 字元'),
  color: z.string().trim().min(1, '請輸入顏色').max(50, '不可超過 50 字元'),
  size: z.string().trim().min(1, '請輸入尺碼').max(50, '不可超過 50 字元'),
  defaultRetailPrice: optionalNullablePrice,
  imageUrl: z.string().max(500).nullable().optional(),
})

export const supplierCreateSchema = z.object({
  supplierCode: z.string().trim().min(1, '請輸入廠商代碼').max(64, '廠商代碼不可超過 64 字元'),
  name: z.string().trim().min(1, '請輸入廠商名稱').max(200, '廠商名稱不可超過 200 字元'),
  contactName: z.string().trim().max(100, '聯絡人不可超過 100 字元').nullable().optional(),
  phone: z.string().trim().max(50, '電話不可超過 50 字元').nullable().optional(),
  bankAccount: z.string().trim().max(200, '銀行帳號不可超過 200 字元').nullable().optional(),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})

export const supplierEditSchema = z.object({
  name: z.string().trim().min(1, '請輸入廠商名稱').max(200, '廠商名稱不可超過 200 字元'),
  contactName: z.string().trim().max(100, '聯絡人不可超過 100 字元').nullable().optional(),
  phone: z.string().trim().max(50, '電話不可超過 50 字元').nullable().optional(),
  bankAccount: z.string().trim().max(200, '銀行帳號不可超過 200 字元').nullable().optional(),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
  isActive: z.boolean(),
})

export const supplierSkuMappingCreateSchema = z.object({
  supplierId: z.number({ required_error: '請選擇廠商', invalid_type_error: '請選擇廠商' }).positive('請選擇廠商'),
  skuId: z.number({ required_error: '請選擇內部 SKU', invalid_type_error: '請選擇內部 SKU' }).positive('請選擇內部 SKU'),
  supplierSkuCode: z.string().trim().min(1, '請輸入廠商貨號').max(100, '廠商貨號不可超過 100 字元'),
  referencePurchasePrice: optionalNullablePrice,
})

export const supplierSkuMappingEditSchema = z.object({
  referencePurchasePrice: optionalNullablePrice,
  isActive: z.boolean(),
})

export const shopeeMappingCreateSchema = z.object({
  shopeeItemModelCode: z
    .string()
    .trim()
    .min(1, '請輸入通路商品規格碼')
    .max(128, '不可超過 128 字元'),
  shopeeItemName: z.string().trim().max(500, '不可超過 500 字元').nullable().optional(),
  shopeeModelName: z.string().trim().max(200, '不可超過 200 字元').nullable().optional(),
  skuId: z.number({ required_error: '請選擇內部 SKU', invalid_type_error: '請選擇內部 SKU' }).positive('請選擇內部 SKU'),
})

export const shopeeMappingEditSchema = z.object({
  shopeeItemName: z.string().trim().max(500, '不可超過 500 字元').nullable().optional(),
  shopeeModelName: z.string().trim().max(200, '不可超過 200 字元').nullable().optional(),
  skuId: z.number({ required_error: '請選擇內部 SKU', invalid_type_error: '請選擇內部 SKU' }).positive('請選擇內部 SKU'),
  isActive: z.boolean(),
})
