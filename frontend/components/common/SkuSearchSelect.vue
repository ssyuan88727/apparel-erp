<template>
  <v-autocomplete
    :model-value="modelValue"
    :items="mergedItems"
    :loading="loading"
    :label="label"
    :placeholder="placeholder"
    :error-messages="errorMessages"
    :disabled="disabled"
    :clearable="clearable"
    item-value="skuId"
    :item-title="formatItemTitle"
    no-filter
    @update:search="handleSearch"
    @update:model-value="handleSelect"
    @focus="handleFocus"
  >
    <template #item="{ props: itemProps, item }">
      <v-list-item v-bind="itemProps" :title="undefined" :subtitle="undefined" class="py-1">
        <template #prepend>
          <div
            class="erp-border rounded d-flex align-center justify-center bg-grey-lighten-4 mr-3 overflow-hidden flex-shrink-0"
            style="width: 40px; height: 40px;"
          >
            <v-img
              v-if="item.raw.imageUrl"
              :src="item.raw.imageUrl"
              width="40"
              height="40"
              cover
            >
              <template #error>
                <div class="d-flex align-center justify-center fill-height w-100">
                  <v-icon icon="mdi-image-outline" size="18" color="grey" />
                </div>
              </template>
            </v-img>
            <v-icon v-else icon="mdi-image-outline" size="18" color="grey" />
          </div>
        </template>

        <div class="d-flex align-center justify-space-between ga-2">
          <span class="mono-code font-weight-bold text-body-2 text-secondary">
            {{ item.raw.internalSkuCode }}
          </span>
          <v-chip
            v-if="item.raw.supplierSkuCode"
            size="x-small"
            variant="tonal"
            color="primary"
            class="mono-code"
          >
            廠商貨號：{{ item.raw.supplierSkuCode }}
          </v-chip>
        </div>

        <div class="d-flex align-center justify-space-between ga-2 text-caption text-medium-emphasis mt-1">
          <span class="text-truncate">
            {{ item.raw.spuName }}（{{ item.raw.color }} / {{ item.raw.size }}）
          </span>
          <span
            v-if="item.raw.referencePurchasePrice !== null"
            class="tabular-nums font-weight-medium text-secondary flex-shrink-0"
          >
            參考進價 {{ formatCurrency(item.raw.referencePurchasePrice, 2) }}
          </span>
        </div>
      </v-list-item>
    </template>

    <template #no-data>
      <v-list-item>
        <v-list-item-title class="text-caption text-medium-emphasis">
          {{ loading ? '搜尋中...' : '查無符合的 SKU，請輸入內部貨號、品名或廠商貨號' }}
        </v-list-item-title>
      </v-list-item>
    </template>
  </v-autocomplete>
</template>

<script setup lang="ts">
import type { SkuLookupItem } from '~/types/catalog'
import { formatCurrency } from '~/utils/formatters'

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    supplierId?: number | null
    label?: string
    placeholder?: string
    errorMessages?: string | string[]
    disabled?: boolean
    clearable?: boolean
    initialItem?: SkuLookupItem | null
  }>(),
  {
    modelValue: null,
    supplierId: null,
    label: '搜尋內部 SKU（支援廠商貨號 / 品名）',
    placeholder: '輸入內部 SKU、廠商貨號或商品名稱...',
    errorMessages: undefined,
    disabled: false,
    clearable: true,
    initialItem: null,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: number | null): void
  (e: 'select', item: SkuLookupItem | null): void
}>()

const supplierIdRef = toRef(props, 'supplierId')
const { items, loading, search, fetchNow } = useSkuLookup({
  supplierId: supplierIdRef,
  limit: 30,
  debounceMs: 300,
})

const selectedCache = ref<SkuLookupItem | null>(props.initialItem)
const hasLoadedOnce = ref(false)

watch(
  () => props.initialItem,
  (val) => {
    if (val) {
      selectedCache.value = val
    }
  },
)

const mergedItems = computed<SkuLookupItem[]>(() => {
  const list = [...items.value]
  if (selectedCache.value && !list.some((item) => item.skuId === selectedCache.value?.skuId)) {
    list.unshift(selectedCache.value)
  }
  return list
})

function formatItemTitle(item: SkuLookupItem): string {
  return `${item.internalSkuCode} — ${item.spuName} (${item.color}/${item.size})`
}

function handleFocus() {
  if (!hasLoadedOnce.value) {
    hasLoadedOnce.value = true
    void fetchNow('')
  }
}

function handleSearch(keyword?: string | null) {
  hasLoadedOnce.value = true
  search(keyword ?? '')
}

function handleSelect(val: SkuLookupItem | number | null) {
  if (!val) {
    selectedCache.value = null
    emit('update:modelValue', null)
    emit('select', null)
    return
  }
  if (typeof val === 'number') {
    const found = mergedItems.value.find((item) => item.skuId === val) || null
    selectedCache.value = found
    emit('update:modelValue', val)
    emit('select', found)
    return
  }
  selectedCache.value = val
  emit('update:modelValue', val.skuId)
  emit('select', val)
}
</script>
