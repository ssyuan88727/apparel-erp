import { defineStore } from 'pinia'
import { normalizePlatformMessage } from '~/utils/apiClient'

export type ToastColor = 'success' | 'error' | 'warning' | 'info'

export const useUiStore = defineStore('ui', () => {
  const snackbarVisible = ref(false)
  const snackbarMessage = ref('')
  const snackbarColor = ref<ToastColor>('info')

  const blockingCount = ref(0)
  const blockingMessage = ref('處理中，請稍候...')

  const isBlocking = computed(() => blockingCount.value > 0)

  function showToast(message: string, color: ToastColor = 'info') {
    snackbarMessage.value = normalizePlatformMessage(message)
    snackbarColor.value = color
    snackbarVisible.value = true
  }

  function notifySuccess(message: string) {
    showToast(message, 'success')
  }

  function notifyError(message: string) {
    showToast(message, 'error')
  }

  function notifyWarning(message: string) {
    showToast(message, 'warning')
  }

  function startBlocking(message = '資料處理中，請勿關閉視窗...') {
    blockingMessage.value = message
    blockingCount.value += 1
  }

  function stopBlocking() {
    blockingCount.value = Math.max(0, blockingCount.value - 1)
  }

  return {
    snackbarVisible,
    snackbarMessage,
    snackbarColor,
    blockingMessage,
    isBlocking,
    showToast,
    notifySuccess,
    notifyError,
    notifyWarning,
    startBlocking,
    stopBlocking,
  }
})
