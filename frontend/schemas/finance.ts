import { z } from 'zod'

export const createOperatingExpenseSchema = z.object({
  expenseType: z.enum(['PURCHASE_SHIPPING', 'PACKAGING', 'MISC'], {
    required_error: '請選擇費用類型',
  }),
  purchaseOrderId: z
    .union([z.number(), z.string(), z.null(), z.undefined()])
    .transform((val) => {
      if (val === '' || val === null || val === undefined) return null
      const parsed = typeof val === 'number' ? val : Number(val)
      return Number.isNaN(parsed) ? Number.NaN : parsed
    })
    .refine((val) => val === null || (!Number.isNaN(val) && Number.isInteger(val) && val > 0), {
      message: '關聯進貨單 ID 須為正整數',
    }),
  amount: z
    .coerce
    .number({ invalid_type_error: '費用金額須為數字' })
    .min(0.01, '費用金額必須大於 0'),
  incurredDate: z.string().trim().min(1, '請選擇發生日期'),
  note: z.string().trim().max(500, '備註不可超過 500 字元').nullable().optional(),
})
