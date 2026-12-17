<template>
  <NuxtLayout>
    <NuxtPage />
  </NuxtLayout>

  <v-snackbar
    v-model="uiStore.snackbarVisible"
    :color="uiStore.snackbarColor"
    location="top right"
    :timeout="3500"
  >
    {{ uiStore.snackbarMessage }}
    <template #actions>
      <v-btn variant="text" size="small" @click="uiStore.snackbarVisible = false">
        關閉
      </v-btn>
    </template>
  </v-snackbar>

  <v-overlay
    :model-value="uiStore.isBlocking"
    persistent
    class="align-center justify-center"
    scrim="#0F172A"
  >
    <v-card class="pa-6 text-center" width="280" color="surface">
      <v-progress-circular indeterminate color="primary" size="40" width="4" class="mb-3" />
      <div class="text-body-2 font-weight-medium text-secondary">
        {{ uiStore.blockingMessage }}
      </div>
    </v-card>
  </v-overlay>
</template>

<script setup lang="ts">
const uiStore = useUiStore()
</script>
