import { FetchError } from 'ofetch'
import { ApiClientError, type ApiResponse, type ErrorResponse } from '~/types/api'

export interface ApiRequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  query?: Record<string, string | number | boolean | null | undefined>
  body?: Record<string, unknown> | FormData | unknown
  headers?: Record<string, string>
  skipAuth?: boolean
}

function resolveApiBaseUrl(): string {
  const config = useRuntimeConfig()
  const configured = (config.public.apiBase || '').trim().replace(/\/$/, '')

  if (import.meta.dev) {
    return ''
  }

  if (!configured || /^https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?(\/|$)/i.test(configured)) {
    return ''
  }

  return configured
}

function cleanQuery(
  query?: Record<string, string | number | boolean | null | undefined>,
): Record<string, string | number | boolean> | undefined {
  if (!query) return undefined
  const result: Record<string, string | number | boolean> = {}
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== '') {
      result[key] = value
    }
  }
  return Object.keys(result).length > 0 ? result : undefined
}

export function normalizePlatformMessage(message: string): string {
  return message.replace(/蝦皮/g, '通路')
}

function isErrorResponse(value: unknown): value is ErrorResponse {
  if (typeof value !== 'object' || value === null) return false
  const record = value as Record<string, unknown>
  return (
    record.success === false
    && typeof record.error === 'object'
    && record.error !== null
    && typeof (record.error as Record<string, unknown>).message === 'string'
  )
}

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const authStore = useAuthStore()
  const router = import.meta.client ? useRouter() : null
  const headers: Record<string, string> = {
    ...(options.headers || {}),
  }

  if (!options.skipAuth && authStore.token) {
    headers.Authorization = `Bearer ${authStore.token}`
  }

  const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData
  if (!isFormData && options.body !== undefined && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json'
  }

  const baseURL = resolveApiBaseUrl()

  try {
    const response = await $fetch<ApiResponse<T>>(path, {
      baseURL,
      method: options.method || 'GET',
      query: cleanQuery(options.query),
      body: options.body as BodyInit | Record<string, unknown> | undefined,
      headers,
    })

    if (response && response.success === false && isErrorResponse(response)) {
      throw new ApiClientError(
        normalizePlatformMessage(response.error.message),
        400,
        response.error.code,
        response.error.details,
      )
    }

    return response.data
  }
  catch (err: unknown) {
    if (err instanceof ApiClientError) {
      throw err
    }

    if (err instanceof FetchError) {
      const status = err.response?.status ?? err.statusCode ?? 500
      const payload: unknown = err.data

      if (status === 401 && !options.skipAuth) {
        authStore.clearSession()
        if (import.meta.client) {
          if (router) {
            if (router.currentRoute.value.path !== '/login') {
              await router.replace('/login')
            }
          }
          else {
            await navigateTo('/login', { replace: true })
          }
        }
      }

      if (isErrorResponse(payload)) {
        throw new ApiClientError(
          normalizePlatformMessage(payload.error.message),
          status,
          payload.error.code,
          payload.error.details,
        )
      }

      const fallbackMessage = status === 401
        ? '登入已逾期或無效，請重新登入'
        : status === 403
          ? '權限不足，無法執行此操作'
          : status >= 500
            ? '伺服器發生錯誤，請稍後再試'
            : normalizePlatformMessage(err.message || '請求失敗')

      throw new ApiClientError(fallbackMessage, status, `HTTP_${status}`, payload)
    }

    const message = err instanceof Error ? normalizePlatformMessage(err.message) : '網路連線異常，請稍後再試'
    throw new ApiClientError(message, 0, 'NETWORK_ERROR', null)
  }
}

export function extractErrorMessage(err: unknown, fallback = '操作失敗，請稍後再試'): string {
  if (err instanceof ApiClientError) {
    return normalizePlatformMessage(err.message)
  }
  if (err instanceof Error && err.message) {
    return normalizePlatformMessage(err.message)
  }
  return normalizePlatformMessage(fallback)
}
