import { defineStore } from 'pinia'
import type { PageResponse } from '~/types/api'
import type { SupplierResponse } from '~/types/catalog'
import { apiRequest } from '~/utils/apiClient'

export const useMasterCacheStore = defineStore('masterCache', () => {
  const activeSuppliers = ref<SupplierResponse[]>([])
  const loaded = ref(false)
  const loading = ref(false)

  async function fetchActiveSuppliers(force = false): Promise<SupplierResponse[]> {
    if (loaded.value && !force) {
      return activeSuppliers.value
    }
    if (loading.value) {
      return activeSuppliers.value
    }
    loading.value = true
    try {
      const page = await apiRequest<PageResponse<SupplierResponse>>('/api/v1/suppliers', {
        query: {
          isActive: true,
          page: 1,
          size: 100,
        },
      })
      activeSuppliers.value = page.items
      loaded.value = true
      return activeSuppliers.value
    }
    finally {
      loading.value = false
    }
  }

  function invalidate() {
    activeSuppliers.value = []
    loaded.value = false
  }

  return {
    activeSuppliers,
    loaded,
    loading,
    fetchActiveSuppliers,
    invalidate,
  }
})
