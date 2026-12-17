<template>
  <v-card class="pa-4" color="surface">
    <div class="d-flex align-center justify-space-between mb-3">
      <div>
        <h2 class="text-subtitle-1 font-weight-bold text-secondary">
          近 30 日熱銷 SKU Top 10（淨銷量）
        </h2>
        <div class="text-caption text-medium-emphasis">
          依已完成訂單淨銷量（訂購數 − 退貨數）排行
        </div>
      </div>
    </div>

    <div v-if="items.length === 0" class="d-flex align-center justify-center text-medium-emphasis" style="height: 300px;">
      尚無近 30 日熱銷排行資料
    </div>
    <v-chart v-else :option="chartOption" autoresize style="height: 300px; width: 100%;" />
  </v-card>
</template>

<script setup lang="ts">
import type { ComposeOption } from 'echarts/core'
import type { BarSeriesOption } from 'echarts/charts'
import type { GridComponentOption, TooltipComponentOption } from 'echarts/components'
import type { TopSellingSkuResponse } from '~/types/dashboard'

type TopSkuChartOption = ComposeOption<
  BarSeriesOption | GridComponentOption | TooltipComponentOption
>

const props = defineProps<{
  items: TopSellingSkuResponse[]
}>()

const chartOption = computed<TopSkuChartOption>(() => {
  const reversed = [...props.items].reverse()
  const labels = reversed.map((item) => item.internalSkuCode)
  const netValues = reversed.map((item) => item.netQuantity)

  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      borderWidth: 1,
      textStyle: { color: '#334155', fontSize: 12 },
      formatter: (params: unknown) => {
        const list = Array.isArray(params) ? params : [params]
        const first = list[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const item = reversed[idx]
        if (!item) return ''
        return [
          `<div style="font-weight:600;margin-bottom:4px;">${item.internalSkuCode}</div>`,
          `<div style="color:#64748B;margin-bottom:4px;">${item.spuName}（${item.color} / ${item.size}）</div>`,
          `<div>淨銷量：<strong>${item.netQuantity}</strong> 件</div>`,
          `<div>總訂購：${item.grossQuantity} 件 ／ 退貨：${item.returnedQuantity} 件</div>`,
        ].join('')
      },
    },
    grid: {
      top: 12,
      left: 12,
      right: 28,
      bottom: 8,
      containLabel: true,
    },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#F1F5F9' } },
      axisLabel: { color: '#64748B', fontSize: 11 },
    },
    yAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: '#CBD5E1' } },
      axisLabel: { color: '#334155', fontSize: 11 },
    },
    series: [
      {
        name: '淨銷量',
        type: 'bar',
        barMaxWidth: 18,
        itemStyle: { color: '#334155', borderRadius: [0, 3, 3, 0] },
        label: {
          show: true,
          position: 'right',
          color: '#334155',
          fontSize: 11,
        },
        data: netValues,
      },
    ],
  }
})
</script>
