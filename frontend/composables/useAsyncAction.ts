import { extractErrorMessage } from '~/utils/apiClient'

export interface AsyncActionOptions {
  fullScreenOverlay?: boolean
  overlayMessage?: string
  successMessage?: string
  errorMessage?: string
  showErrorToast?: boolean
  rethrow?: boolean
}

export function useAsyncAction() {
  const loading = ref(false)
  const error = ref<string | null>(null)
  const uiStore = useUiStore()

  async function execute<T>(
    action: () => Promise<T>,
    options: AsyncActionOptions = {},
  ): Promise<T | undefined> {
    if (loading.value) {
      return undefined
    }

    loading.value = true
    error.value = null

    if (options.fullScreenOverlay) {
      uiStore.startBlocking(options.overlayMessage)
    }

    try {
      const result = await action()
      if (options.successMessage) {
        uiStore.notifySuccess(options.successMessage)
      }
      return result
    }
    catch (err: unknown) {
      const message = extractErrorMessage(err, options.errorMessage || '操作失敗，請稍後再試')
      error.value = message
      if (options.showErrorToast !== false) {
        uiStore.notifyError(message)
      }
      if (options.rethrow) {
        throw err
      }
      return undefined
    }
    finally {
      loading.value = false
      if (options.fullScreenOverlay) {
        uiStore.stopBlocking()
      }
    }
  }

  return {
    loading,
    error,
    execute,
  }
}
