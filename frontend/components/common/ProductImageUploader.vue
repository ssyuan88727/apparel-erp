<template>
  <div class="d-flex align-start ga-3">
    <div
      class="erp-border rounded d-flex align-center justify-center bg-grey-lighten-4 flex-shrink-0 overflow-hidden"
      :style="{ width: `${previewSize}px`, height: `${previewSize}px` }"
    >
      <v-img
        v-if="modelValue"
        :src="modelValue"
        :width="previewSize"
        :height="previewSize"
        cover
      >
        <template #error>
          <div class="d-flex align-center justify-center fill-height w-100">
            <v-icon icon="mdi-image-broken-variant" color="grey" size="24" />
          </div>
        </template>
      </v-img>
      <v-icon v-else icon="mdi-image-outline" color="grey" size="24" />
    </div>

    <div class="flex-grow-1">
      <v-file-input
        v-model="selectedFile"
        :label="label"
        accept="image/jpeg,image/png,image/webp"
        prepend-icon=""
        prepend-inner-icon="mdi-camera-outline"
        :loading="loading"
        :disabled="disabled || loading"
        :error-messages="localError"
        clearable
        hint="支援 JPG、PNG、WebP，檔案上限 5MB"
        persistent-hint
        @update:model-value="handleFileChange"
      />
      <div v-if="modelValue" class="d-flex align-center mt-1">
        <v-btn
          variant="text"
          color="error"
          size="small"
          prepend-icon="mdi-close-circle-outline"
          :disabled="disabled || loading"
          @click="clearImage"
        >
          清除圖片
        </v-btn>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { UploadImageResponse } from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'

const MAX_SIZE_BYTES = 5 * 1024 * 1024
const ALLOWED_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])

const props = withDefaults(
  defineProps<{
    modelValue?: string | null
    label?: string
    disabled?: boolean
    previewSize?: number
  }>(),
  {
    modelValue: null,
    label: '上傳商品圖片',
    disabled: false,
    previewSize: 72,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | null): void
}>()

const selectedFile = ref<File | File[] | null>(null)
const localError = ref<string | null>(null)
const { loading, execute } = useAsyncAction()

async function handleFileChange(value: File | File[] | null) {
  localError.value = null
  const file = Array.isArray(value) ? value[0] : value
  if (!file) return

  if (!ALLOWED_TYPES.has(file.type)) {
    localError.value = '僅支援 JPG、PNG 或 WebP 格式圖片'
    selectedFile.value = null
    return
  }

  if (file.size > MAX_SIZE_BYTES) {
    localError.value = '圖片檔案不可超過 5MB'
    selectedFile.value = null
    return
  }

  const formData = new FormData()
  formData.append('file', file)

  const result = await execute(
    () =>
      apiRequest<UploadImageResponse>('/api/v1/uploads/product-image', {
        method: 'POST',
        body: formData,
      }),
    {
      successMessage: '商品圖片上傳成功',
      errorMessage: '圖片上傳失敗，請確認檔案格式與大小',
    },
  )

  if (result) {
    emit('update:modelValue', result.imageUrl)
  }
  selectedFile.value = null
}

function clearImage() {
  localError.value = null
  selectedFile.value = null
  emit('update:modelValue', null)
}
</script>
