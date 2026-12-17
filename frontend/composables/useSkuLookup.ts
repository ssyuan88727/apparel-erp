import { useDebounceFn } from '@vueuse/core'
import type { SkuLookupItem } from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'

export interface UseSkuLookupOptions {
  supplierId?: Ref<number | null | undefined>
  limit?: number
  debounceMs?: number
}

export function useSkuLookup(options: UseSkuLookupOptions = {}) {
  const items = ref<SkuLookupItem[]>([])
  const loading = ref(false)
  const lastQuery = ref('')

  async function fetchNow(keyword?: string | null) {
    const normalized = (keyword ?? '').trim()
    lastQuery.value = normalized
    loading.value = true
    try {
      const result = await apiRequest<SkuLookupItem[]>('/api/v1/skus/lookup', {
        query: {
          q: normalized || undefined,
          supplierId: options.supplierId?.value ?? undefined,
          limit: options.limit ?? 30,
        },
      })
      items.value = result
    }
    catch {
      items.value = []
    }
    finally {
      loading.value = false
    }
  }

  const search = useDebounceFn((keyword?: string | null) => {
    void fetchNow(keyword)
  }, options.debounceMs ?? 300)

  if (options.supplierId) {
    watch(options.supplierId, () => {
      void fetchNow(lastQuery.value)
    })
  }

  return {
    items,
    loading,
    search,
    fetchNow,
  }
}
