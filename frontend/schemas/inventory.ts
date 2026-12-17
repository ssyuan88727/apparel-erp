import { z } from 'zod'

const adjustmentItemSchema = z.object({
  skuId: z
    .number({ required_error: '請選擇 SKU', invalid_type_error: '請選擇 SKU' })
    .positive('請選擇有效 SKU'),
  quantity: z
    .coerce
    .number({ invalid_type_error: '數量須為正整數' })
    .int('數量須為整數')
    .min(1, '調整數量必須大於 0'),
  unitCost: z
    .union([z.number(), z.string(), z.null(), z.undefined()])
    .transform((val) => {
      if (val === '' || val === null || val === undefined) return null
      const parsed = typeof val === 'number' ? val : Number(val)
      return Number.isNaN(parsed) ? Number.NaN : parsed
    })
    .refine((val) => val === null || (!Number.isNaN(val) && val >= 0), {
      message: '單位成本不可為負數',
    }),
  currentOnHand: z.number().int().min(0).default(0),
  note: z.string().trim().max(300, '明細備註不可超過 300 字元').nullable().optional(),
})

export const inventoryAdjustmentSchema = z
  .object({
    reasonType: z.enum(['SURPLUS', 'DEFICIT', 'SCRAP'], {
      required_error: '請選擇調整類型',
    }),
    adjustedDate: z.string().trim().min(1, '請選擇調整日期'),
    note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
    items: z.array(adjustmentItemSchema).min(1, '至少須新增一筆調整明細'),
  })
  .superRefine((data, ctx) => {
    const seenSkuIds = new Set<number>()
    data.items.forEach((item, index) => {
      if (seenSkuIds.has(item.skuId)) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'skuId'],
          message: '同一張調整單不可重複選擇相同 SKU',
        })
      }
      seenSkuIds.add(item.skuId)

      if (data.reasonType === 'SURPLUS' && item.currentOnHand === 0 && item.unitCost === null) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'unitCost'],
          message: '盤盈且目前實際庫存為 0 時，必須填入單位成本',
        })
      }

      if ((data.reasonType === 'DEFICIT' || data.reasonType === 'SCRAP') && item.quantity > item.currentOnHand) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'quantity'],
          message: `調整數量 (${item.quantity}) 不可超過目前實際庫存 (${item.currentOnHand})`,
        })
      }
    })
  })

export type InventoryAdjustmentFormValues = z.infer<typeof inventoryAdjustmentSchema>
