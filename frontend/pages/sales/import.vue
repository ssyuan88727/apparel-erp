<template>
  <div>
    <div class="d-flex flex-wrap align-center justify-space-between ga-2 mb-4">
      <h1 class="text-h6 font-weight-bold text-secondary">訂單報表匯入</h1>
      <div class="d-flex align-center ga-2">
        <v-btn variant="outlined" color="secondary" prepend-icon="mdi-format-list-bulleted-square" to="/sales/orders">
          銷售訂單
        </v-btn>
        <v-btn variant="outlined" color="warning" prepend-icon="mdi-package-variant-closed-check" to="/sales/returns">
          銷退驗收
        </v-btn>
      </div>
    </div>

    <SalesOrderImportWizard />
  </div>
</template>

<script setup lang="ts">
</script>
