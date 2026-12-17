import { defineStore } from 'pinia'
import type { LoginRequest, LoginResponse, UserInfo } from '~/types/auth'
import { apiRequest } from '~/utils/apiClient'

const TOKEN_STORAGE_KEY = 'apparel_erp_access_token'
const USER_STORAGE_KEY = 'apparel_erp_user_info'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(null)
  const user = ref<UserInfo | null>(null)
  const initialized = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value))

  function hydrate() {
    if (initialized.value || !import.meta.client) return
    token.value = localStorage.getItem(TOKEN_STORAGE_KEY)
    const rawUser = localStorage.getItem(USER_STORAGE_KEY)
    if (rawUser) {
      try {
        user.value = JSON.parse(rawUser) as UserInfo
      }
      catch {
        user.value = null
        localStorage.removeItem(USER_STORAGE_KEY)
      }
    }
    initialized.value = true
  }

  function setSession(accessToken: string, userInfo: UserInfo) {
    token.value = accessToken
    user.value = userInfo
    initialized.value = true
    if (import.meta.client) {
      localStorage.setItem(TOKEN_STORAGE_KEY, accessToken)
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(userInfo))
    }
  }

  function clearSession() {
    token.value = null
    user.value = null
    if (import.meta.client) {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
      localStorage.removeItem(USER_STORAGE_KEY)
    }
  }

  async function login(payload: LoginRequest): Promise<LoginResponse> {
    const response = await apiRequest<LoginResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: payload,
      skipAuth: true,
    })
    setSession(response.accessToken, response.user)
    return response
  }

  async function fetchMe(): Promise<UserInfo> {
    const me = await apiRequest<UserInfo>('/api/v1/auth/me')
    user.value = me
    if (import.meta.client) {
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(me))
    }
    return me
  }

  async function logout() {
    clearSession()
    const masterCache = useMasterCacheStore()
    masterCache.invalidate()
    const router = useRouter()
    await router.replace('/login')
  }

  return {
    token,
    user,
    initialized,
    isAuthenticated,
    hydrate,
    setSession,
    clearSession,
    login,
    fetchMe,
    logout,
  }
})
