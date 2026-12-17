import { z } from 'zod'

const excelColumnMappingRowSchema = z.object({
  systemFieldKey: z.string().trim().min(1).max(64),
  excelHeaderName: z.string().trim().max(200, '欄位標題不可超過 200 字元'),
  isRequired: z.boolean(),
})

export const excelColumnMappingsSchema = z
  .object({
    mappings: z.array(excelColumnMappingRowSchema).min(1, '欄位對照清單不可為空'),
  })
  .superRefine((data, ctx) => {
    const seenHeaders = new Map<string, number>()
    let requiredCount = 0

    data.mappings.forEach((row, index) => {
      const header = (row.excelHeaderName ?? '').trim()
      if (row.isRequired) {
        requiredCount += 1
        if (!header) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['mappings', index, 'excelHeaderName'],
            message: '此必填欄位之報表標題不可為空',
          })
          return
        }
      }

      if (header) {
        const normalized = header.toLowerCase()
        if (seenHeaders.has(normalized)) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['mappings', index, 'excelHeaderName'],
            message: `欄位標題「${header}」重複，請確認各系統欄位對應唯一標題`,
          })
        }
        else {
          seenHeaders.set(normalized, index)
        }
      }
    })

    if (requiredCount < 18) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['mappings'],
        message: '必填欄位對照不足 18 項，請重新載入預設對照表',
      })
    }
  })

const inspectSalesReturnItemSchema = z
  .object({
    itemId: z.number().positive(),
    returnQty: z.number().int().min(1),
    goodQty: z
      .coerce
      .number({ invalid_type_error: '良品數須為整數' })
      .int('良品數須為整數')
      .min(0, '良品數不可小於 0'),
    defectiveQty: z
      .coerce
      .number({ invalid_type_error: '瑕疵數須為整數' })
      .int('瑕疵數須為整數')
      .min(0, '瑕疵數不可小於 0'),
    defectiveDisposition: z.enum(['SCRAP', 'PENDING_SUPPLIER_RETURN']).nullable().optional(),
  })
  .superRefine((item, ctx) => {
    if (item.goodQty + item.defectiveQty !== item.returnQty) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['goodQty'],
        message: `良品數 (${item.goodQty}) + 瑕疵數 (${item.defectiveQty}) 必須等於退回數 (${item.returnQty})`,
      })
    }
    if (item.defectiveQty > 0 && !item.defectiveDisposition) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['defectiveDisposition'],
        message: '瑕疵數大於 0 時，必須選擇瑕疵品處置方式',
      })
    }
  })

export const inspectSalesReturnSchema = z.object({
  items: z.array(inspectSalesReturnItemSchema).min(1, '驗收明細不可為空'),
  note: z.string().trim().max(500, '驗收備註不可超過 500 字元').nullable().optional(),
})
