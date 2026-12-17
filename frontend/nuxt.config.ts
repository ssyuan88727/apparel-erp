const env = (globalThis as { process?: { env?: Record<string, string | undefined> } }).process?.env
const apiBase = env?.NUXT_PUBLIC_API_BASE || ''
const devApiProxyTarget = env?.NUXT_DEV_API_PROXY || 'http://127.0.0.1:8080'

export default defineNuxtConfig({
  ssr: false,
  devtools: { enabled: false },
  compatibilityDate: '2025-03-01',

  app: {
    head: {
      title: '服飾零售進銷存 ERP',
      htmlAttrs: {
        lang: 'zh-Hant',
      },
      meta: [
        { charset: 'utf-8' },
        { name: 'viewport', content: 'width=device-width, initial-scale=1' },
      ],
    },
  },

  css: [
    '@mdi/font/css/materialdesignicons.min.css',
    '~/assets/styles/main.css',
  ],

  modules: [
    'vuetify-nuxt-module',
    '@pinia/nuxt',
  ],

  runtimeConfig: {
    public: {
      apiBase,
    },
  },

  vite: {
    server: {
      proxy: {
        '/api': {
          target: devApiProxyTarget,
          changeOrigin: true,
        },
        '/uploads': {
          target: devApiProxyTarget,
          changeOrigin: true,
        },
      },
    },
  },

  vuetify: {
    moduleOptions: {
      disableVuetifyStyles: false,
    },
    vuetifyOptions: {
      locale: {
        locale: 'zhHant',
        fallback: 'en',
      },
      localeMessages: ['zhHant'],
      icons: {
        defaultSet: 'mdi',
      },
      theme: {
        defaultTheme: 'apparelLight',
        themes: {
          apparelLight: {
            dark: false,
            colors: {
              primary: '#2563EB',
              secondary: '#334155',
              background: '#F8FAFC',
              surface: '#FFFFFF',
              'surface-bright': '#FFFFFF',
              'surface-light': '#F1F5F9',
              'surface-variant': '#E2E8F0',
              'on-surface-variant': '#334155',
              'on-background': '#0F172A',
              'on-surface': '#0F172A',
              'on-primary': '#FFFFFF',
              'on-secondary': '#FFFFFF',
              'on-error': '#FFFFFF',
              'on-warning': '#FFFFFF',
              'on-success': '#FFFFFF',
              'on-info': '#FFFFFF',
              error: '#DC2626',
              warning: '#D97706',
              success: '#16A34A',
              info: '#2563EB',
            },
            variables: {
              'border-color': '#64748B',
              'border-opacity': 0.28,
              'high-emphasis-opacity': 0.95,
              'medium-emphasis-opacity': 0.72,
              'disabled-opacity': 0.48,
              'idle-opacity': 0.06,
              'hover-opacity': 0.08,
              'focus-opacity': 0.14,
              'activated-opacity': 0.12,
              'pressed-opacity': 0.16,
            },
          },
        },
      },
      defaults: {
        global: {
          density: 'compact',
        },
        VCard: {
          variant: 'flat',
          border: true,
          elevation: 0,
          rounded: 'lg',
        },
        VBtn: {
          density: 'default',
          variant: 'flat',
          rounded: 'md',
        },
        VTextField: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VTextarea: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VSelect: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VAutocomplete: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VCombobox: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VFileInput: {
          density: 'compact',
          variant: 'outlined',
          color: 'primary',
          bgColor: '#FFFFFF',
          hideDetails: 'auto',
        },
        VDataTableServer: {
          density: 'compact',
          hover: true,
        },
        VDataTable: {
          density: 'compact',
          hover: true,
        },
        VTable: {
          density: 'compact',
        },
        VChip: {
          density: 'default',
          size: 'small',
        },
        VSwitch: {
          density: 'compact',
          color: 'primary',
          hideDetails: 'auto',
        },
        VCheckbox: {
          density: 'compact',
          color: 'primary',
          hideDetails: 'auto',
        },
        VAlert: {
          density: 'compact',
          variant: 'tonal',
        },
      },
    },
  },
})
