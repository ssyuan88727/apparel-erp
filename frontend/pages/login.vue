<template>
  <v-card width="400" class="pa-6" color="surface">
    <div class="d-flex align-center ga-2 mb-1">
      <v-icon icon="mdi-hanger" color="primary" size="28" />
      <h1 class="text-h6 font-weight-bold text-secondary">
        服飾零售進銷存 ERP
      </h1>
    </div>
    <p class="text-body-2 text-medium-emphasis mb-5">
      請輸入操作員帳號密碼以登入營運後台
    </p>

    <v-alert v-if="error" type="error" class="mb-4" closable @click:close="error = null">
      {{ error }}
    </v-alert>

    <v-form @submit.prevent="onSubmit">
      <v-text-field
        v-model="username"
        label="操作員帳號"
        prepend-inner-icon="mdi-account-outline"
        :error-messages="errors.username"
        autocomplete="username"
        class="mb-3"
      />

      <v-text-field
        v-model="password"
        label="密碼"
        prepend-inner-icon="mdi-lock-outline"
        :type="showPassword ? 'text' : 'password'"
        :append-inner-icon="showPassword ? 'mdi-eye-off-outline' : 'mdi-eye-outline'"
        :error-messages="errors.password"
        autocomplete="current-password"
        class="mb-4"
        @click:append-inner="showPassword = !showPassword"
      />

      <v-btn
        type="submit"
        color="primary"
        block
        size="large"
        :loading="loading"
        :disabled="loading"
      >
        登入系統
      </v-btn>
    </v-form>
  </v-card>
</template>

<script setup lang="ts">
import { useForm } from 'vee-validate'
import { toTypedSchema } from '@vee-validate/zod'
import { loginSchema } from '~/schemas/auth'

definePageMeta({
  layout: 'auth',
})

const authStore = useAuthStore()
const router = useRouter()
const showPassword = ref(false)
const { loading, error, execute } = useAsyncAction()

const { defineField, errors, handleSubmit } = useForm({
  validationSchema: toTypedSchema(loginSchema),
  initialValues: {
    username: '',
    password: '',
  },
})

const [username] = defineField('username')
const [password] = defineField('password')

const onSubmit = handleSubmit(async (values) => {
  const result = await execute(
    () => authStore.login({
      username: values.username,
      password: values.password,
    }),
    {
      showErrorToast: false,
      errorMessage: '帳號或密碼錯誤，請重新確認',
    },
  )
  if (result) {
    await router.replace('/')
  }
})
</script>
