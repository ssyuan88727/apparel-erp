<template>
  <v-app>
    <v-navigation-drawer
      v-model="drawer"
      :rail="rail"
      permanent
      width="244"
      rail-width="64"
      color="surface"
      border="e"
    >
      <div class="d-flex align-center px-3" style="height: 48px; border-bottom: 1px solid #E2E8F0;">
        <v-icon icon="mdi-hanger" color="primary" size="22" class="flex-shrink-0" />
        <span
          v-if="!rail"
          class="text-subtitle-2 font-weight-bold text-secondary ml-2 text-truncate"
        >
          服飾零售 ERP
        </span>
      </div>

      <v-list nav density="compact" class="pa-2 erp-nav-list">
        <!-- 1. 營運儀表板 -->
        <v-list-item
          to="/"
          prepend-icon="mdi-view-dashboard-outline"
          title="營運儀表板"
          color="primary"
          rounded="md"
          exact
        />

        <!-- 2. 商品與映射 -->
        <v-list-group value="catalog">
          <template #activator="{ props }">
            <v-list-item
              v-bind="props"
              prepend-icon="mdi-tshirt-crew-outline"
              title="商品與映射"
              color="primary"
              rounded="md"
            />
          </template>
          <v-list-item
            to="/catalog/spus"
            title="SPU / SKU 商品維護"
            prepend-icon="mdi-tag-multiple-outline"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/catalog/suppliers"
            title="廠商管理"
            prepend-icon="mdi-domain"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/catalog/supplier-mappings"
            title="廠商貨號映射"
            prepend-icon="mdi-link-variant"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/catalog/channel-mappings"
            title="通路商品映射"
            prepend-icon="mdi-storefront-outline"
            color="primary"
            rounded="md"
          />
        </v-list-group>

        <!-- 3. 庫存管理 -->
        <v-list-group value="inventory">
          <template #activator="{ props }">
            <v-list-item
              v-bind="props"
              prepend-icon="mdi-warehouse"
              title="庫存管理"
              color="primary"
              rounded="md"
            />
          </template>
          <v-list-item
            to="/inventory"
            title="即時庫存總覽"
            prepend-icon="mdi-package-variant-closed"
            color="primary"
            rounded="md"
            exact
          />
          <v-list-item
            to="/inventory/adjustments"
            title="盤點調整單"
            prepend-icon="mdi-clipboard-edit-outline"
            color="primary"
            rounded="md"
          />
        </v-list-group>

        <!-- 4. 採購與帳務 -->
        <v-list-group value="purchasing">
          <template #activator="{ props }">
            <v-list-item
              v-bind="props"
              prepend-icon="mdi-cart-arrow-down"
              title="採購與帳務"
              color="primary"
              rounded="md"
            />
          </template>
          <v-list-item
            to="/purchasing/orders"
            title="進貨單管理"
            prepend-icon="mdi-file-document-outline"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/purchasing/returns"
            title="廠商退貨"
            prepend-icon="mdi-keyboard-return"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/purchasing/credits"
            title="廠商儲值金帳本"
            prepend-icon="mdi-wallet-outline"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/purchasing/expenses"
            title="營業費用與價差"
            prepend-icon="mdi-cash-multiple"
            color="primary"
            rounded="md"
          />
        </v-list-group>

        <!-- 5. 銷售管理 -->
        <v-list-group value="sales">
          <template #activator="{ props }">
            <v-list-item
              v-bind="props"
              prepend-icon="mdi-receipt-text-outline"
              title="銷售管理"
              color="primary"
              rounded="md"
            />
          </template>
          <v-list-item
            to="/sales/import"
            title="訂單報表匯入"
            prepend-icon="mdi-file-excel-outline"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/sales/orders"
            title="銷售訂單查詢"
            prepend-icon="mdi-format-list-bulleted-square"
            color="primary"
            rounded="md"
          />
          <v-list-item
            to="/sales/returns"
            title="銷貨退回驗收"
            prepend-icon="mdi-package-variant-closed-check"
            color="primary"
            rounded="md"
          />
        </v-list-group>
      </v-list>
    </v-navigation-drawer>

    <v-app-bar height="48" flat color="surface" border="b">
      <v-tooltip :text="rail ? '展開側邊欄' : '收合側邊欄'" location="bottom">
        <template #activator="{ props: tooltipProps }">
          <v-btn
            v-bind="tooltipProps"
            :icon="rail ? 'mdi-menu-open' : 'mdi-menu'"
            variant="text"
            color="secondary"
            size="small"
            class="ml-1"
            @click="rail = !rail"
          />
        </template>
      </v-tooltip>

      <v-spacer />

      <div class="d-flex align-center ga-2 pr-3">
        <v-chip
          variant="tonal"
          color="secondary"
          prepend-icon="mdi-account-circle-outline"
          size="small"
        >
          {{ authStore.user?.displayName || authStore.user?.username || '操作員' }}
        </v-chip>
        <v-btn
          variant="outlined"
          color="secondary"
          size="small"
          prepend-icon="mdi-logout"
          @click="handleLogout"
        >
          登出
        </v-btn>
      </div>
    </v-app-bar>

    <v-main class="bg-background">
      <v-container fluid class="pa-4">
        <slot />
      </v-container>
    </v-main>
  </v-app>
</template>

<script setup lang="ts">
const drawer = ref(true)
const rail = ref(false)
const authStore = useAuthStore()

async function handleLogout() {
  await authStore.logout()
}
</script>
