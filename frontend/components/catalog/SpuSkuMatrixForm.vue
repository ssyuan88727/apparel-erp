<template>
  <v-form @submit.prevent="onSubmit">
    <!-- 1. SPU 基本資訊 -->
    <v-card class="pa-4 mb-4" color="surface">
      <h3 class="text-subtitle-1 font-weight-bold text-secondary mb-3">
        1. 款式基本資訊（SPU）
      </h3>
      <v-row dense>
        <v-col cols="12" md="4">
          <v-text-field
            v-model="spuCode"
            label="SPU 款號 *"
            placeholder="例如：TEE-2026-01"
            :error-messages="errors.spuCode"
          />
        </v-col>
        <v-col cols="12" md="5">
          <v-text-field
            v-model="name"
            label="商品品名 *"
            placeholder="例如：重磅純棉素面短袖上衣"
            :error-messages="errors.name"
          />
        </v-col>
        <v-col cols="12" md="3">
          <v-text-field
            v-model="category"
            label="商品分類"
            placeholder="例如：上衣"
            :error-messages="errors.category"
          />
        </v-col>
        <v-col cols="12" md="6">
          <v-textarea
            v-model="description"
            label="款式描述"
            rows="2"
            auto-grow
            :error-messages="errors.description"
          />
        </v-col>
        <v-col cols="12" md="6">
          <CommonProductImageUploader
            v-model="spuImageUrl"
            label="SPU 主圖（選填）"
          />
        </v-col>
      </v-row>
    </v-card>

    <!-- 2. 規格矩陣產生器 -->
    <v-card class="pa-4 mb-4" color="surface">
      <h3 class="text-subtitle-1 font-weight-bold text-secondary mb-3">
        2. 規格矩陣產生器（顏色 × 尺碼）
      </h3>
      <v-row dense align="center">
        <v-col cols="12" md="5">
          <v-combobox
            v-model="colors"
            label="顏色標籤（輸入後按 Enter 新增）*"
            placeholder="例如：黑、白、燕麥色"
            chips
            closable-chips
            multiple
            clearable
          />
        </v-col>
        <v-col cols="12" md="4">
          <v-combobox
            v-model="sizes"
            label="尺碼標籤（輸入後按 Enter 新增）*"
            placeholder="例如：S、M、L、XL、F"
            chips
            closable-chips
            multiple
            clearable
          />
        </v-col>
        <v-col cols="12" md="3">
          <div class="d-flex align-center ga-2">
            <v-text-field
              v-model="batchRetailPrice"
              label="批次預設售價"
              type="number"
              min="0"
              step="1"
              prefix="NT$"
            />
            <v-btn
              variant="outlined"
              color="primary"
              :disabled="matrixRows.length === 0"
              @click="applyBatchPrice"
            >
              套用全部
            </v-btn>
          </div>
        </v-col>
      </v-row>
    </v-card>

    <!-- 3. SKU 展開預覽表 -->
    <v-card class="pa-4 mb-4" color="surface">
      <div class="d-flex align-center justify-space-between mb-3">
        <h3 class="text-subtitle-1 font-weight-bold text-secondary tabular-nums">
          3. SKU 展開預覽表（共 {{ matrixRows.length }} 筆）
        </h3>
        <span class="text-caption text-medium-emphasis">
          可手動微調各列內部 SKU 編碼與預設售價；增刪標籤時保留已編輯內容
        </span>
      </div>

      <v-alert v-if="skuArrayError" type="error" class="mb-3">
        {{ skuArrayError }}
      </v-alert>

      <div v-if="matrixRows.length === 0" class="text-center py-6 text-medium-emphasis text-body-2">
        請於上方輸入至少一個「顏色」與一個「尺碼」以自動展開 SKU 矩陣
      </div>

      <v-table v-else density="compact">
        <thead>
          <tr>
            <th style="width: 110px;">顏色</th>
            <th style="width: 90px;">尺碼</th>
            <th>內部 SKU 編碼 *</th>
            <th style="width: 180px;">預設售價（NT$）</th>
            <th style="width: 64px;" class="text-center">移除</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in matrixRows" :key="row.specKey">
            <td class="font-weight-medium">{{ row.color }}</td>
            <td>
              <v-chip size="x-small" variant="tonal" color="secondary">{{ row.size }}</v-chip>
            </td>
            <td class="py-1">
              <v-text-field
                v-model="row.internalSkuCode"
                class="mono-code"
                :error-messages="getRowError(index, 'internalSkuCode')"
                @update:model-value="row.codeManuallyEdited = true"
              />
            </td>
            <td class="py-1">
              <v-text-field
                v-model="row.defaultRetailPrice"
                type="number"
                min="0"
                step="1"
                class="tabular-nums"
                :error-messages="getRowError(index, 'defaultRetailPrice')"
              />
            </td>
            <td class="text-center">
              <v-tooltip text="移除列" location="top">
                <template #activator="{ props: tooltipProps }">
                  <v-btn
                    v-bind="tooltipProps"
                    icon="mdi-close"
                    variant="text"
                    size="small"
                    color="secondary"
                    @click="removeRow(index)"
                  />
                </template>
              </v-tooltip>
            </td>
          </tr>
        </tbody>
      </v-table>
    </v-card>

    <div class="d-flex justify-end ga-2">
      <v-btn variant="outlined" color="secondary" :disabled="loading" @click="emit('cancel')">
        取消
      </v-btn>
      <v-btn
        type="submit"
        color="primary"
        prepend-icon="mdi-check"
        :loading="loading"
        :disabled="loading || matrixRows.length === 0"
      >
        儲存（{{ matrixRows.length }} 筆 SKU）
      </v-btn>
    </div>
  </v-form>
</template>

<script setup lang="ts">
import { useForm } from 'vee-validate'
import { toTypedSchema } from '@vee-validate/zod'
import { spuBatchMatrixSchema } from '~/schemas/catalog'
import type { SpuBatchMatrixRequest, SpuResponse } from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'

interface MatrixRow {
  specKey: string
  color: string
  size: string
  internalSkuCode: string
  defaultRetailPrice: string
  codeManuallyEdited: boolean
}

const emit = defineEmits<{
  (e: 'created', spu: SpuResponse): void
  (e: 'cancel'): void
}>()

const colors = ref<string[]>([])
const sizes = ref<string[]>([])
const batchRetailPrice = ref<string>('')
const matrixRows = ref<MatrixRow[]>([])
const removedSpecKeys = ref<Set<string>>(new Set())

const { loading, execute } = useAsyncAction()

const { defineField, errors, handleSubmit, setFieldValue } = useForm({
  validationSchema: toTypedSchema(spuBatchMatrixSchema),
  initialValues: {
    spuCode: '',
    name: '',
    category: '',
    description: '',
    imageUrl: null as string | null,
    skus: [] as Array<{
      internalSkuCode: string
      color: string
      size: string
      defaultRetailPrice: number | string | null
      imageUrl: string | null
    }>,
  },
})

const [spuCode] = defineField('spuCode')
const [name] = defineField('name')
const [category] = defineField('category')
const [description] = defineField('description')
const [spuImageUrl] = defineField('imageUrl')

function buildDefaultSkuCode(
  code?: string | null,
  color?: string | null,
  size?: string | null,
): string {
  const prefix = (code ?? '').trim() || 'SKU'
  return `${prefix}-${(color ?? '').trim()}-${(size ?? '').trim()}`
}

function normalizeTags(tags: string[] | null | undefined): string[] {
  if (!Array.isArray(tags)) return []
  const seen = new Set<string>()
  const result: string[] = []
  for (const raw of tags) {
    const trimmed = String(raw ?? '').trim()
    if (trimmed && !seen.has(trimmed)) {
      seen.add(trimmed)
      result.push(trimmed)
    }
  }
  return result
}

function rebuildMatrix() {
  const cleanColors = normalizeTags(colors.value)
  const cleanSizes = normalizeTags(sizes.value)
  const existingMap = new Map<string, MatrixRow>()
  for (const row of matrixRows.value) {
    existingMap.set(row.specKey, row)
  }

  const nextRows: MatrixRow[] = []
  const activeKeys = new Set<string>()

  for (const color of cleanColors) {
    for (const size of cleanSizes) {
      const specKey = `${color}::${size}`
      activeKeys.add(specKey)
      if (removedSpecKeys.value.has(specKey)) {
        continue
      }
      const existing = existingMap.get(specKey)
      if (existing) {
        if (!existing.codeManuallyEdited) {
          existing.internalSkuCode = buildDefaultSkuCode(spuCode.value || '', color, size)
        }
        nextRows.push(existing)
      }
      else {
        nextRows.push({
          specKey,
          color,
          size,
          internalSkuCode: buildDefaultSkuCode(spuCode.value || '', color, size),
          defaultRetailPrice: batchRetailPrice.value,
          codeManuallyEdited: false,
        })
      }
    }
  }

  // Clear removedSpecKeys that are no longer in current cartesian combinations
  for (const key of Array.from(removedSpecKeys.value)) {
    if (!activeKeys.has(key)) {
      removedSpecKeys.value.delete(key)
    }
  }

  matrixRows.value = nextRows
}

watch([colors, sizes], () => {
  rebuildMatrix()
}, { deep: true })

watch(spuCode, (newCode) => {
  for (const row of matrixRows.value) {
    if (!row.codeManuallyEdited) {
      row.internalSkuCode = buildDefaultSkuCode(newCode || '', row.color, row.size)
    }
  }
})

watch(
  matrixRows,
  (rows) => {
    setFieldValue(
      'skus',
      rows.map((row) => ({
        internalSkuCode: row.internalSkuCode,
        color: row.color,
        size: row.size,
        defaultRetailPrice: row.defaultRetailPrice === '' ? null : Number(row.defaultRetailPrice),
        imageUrl: null,
      })),
      false,
    )
  },
  { deep: true },
)

function applyBatchPrice() {
  for (const row of matrixRows.value) {
    row.defaultRetailPrice = batchRetailPrice.value
  }
}

function removeRow(index: number) {
  const row = matrixRows.value[index]
  if (row) {
    removedSpecKeys.value.add(row.specKey)
    matrixRows.value.splice(index, 1)
  }
}

const skuArrayError = computed(() => {
  const errRecord = errors.value as Record<string, string | undefined>
  return errRecord.skus || null
})

function getRowError(index: number, field: string): string | undefined {
  const errRecord = errors.value as Record<string, string | undefined>
  return errRecord[`skus[${index}].${field}`]
}

const onSubmit = handleSubmit(async (values) => {
  const payload: SpuBatchMatrixRequest = {
    spuCode: (values.spuCode ?? '').trim(),
    name: (values.name ?? '').trim(),
    category: values.category?.trim() || null,
    description: values.description?.trim() || null,
    imageUrl: values.imageUrl || null,
    skus: values.skus.map((sku) => ({
      internalSkuCode: (sku.internalSkuCode ?? '').trim(),
      color: (sku.color ?? '').trim(),
      size: (sku.size ?? '').trim(),
      defaultRetailPrice: sku.defaultRetailPrice ?? null,
      imageUrl: sku.imageUrl || null,
    })),
  }

  const created = await execute(
    () =>
      apiRequest<SpuResponse>('/api/v1/spus/batch-matrix', {
        method: 'POST',
        body: payload,
      }),
    {
      successMessage: `已成功建立款式 ${payload.spuCode} 與 ${payload.skus.length} 筆 SKU`,
    },
  )

  if (created) {
    emit('created', created)
  }
})
</script>
