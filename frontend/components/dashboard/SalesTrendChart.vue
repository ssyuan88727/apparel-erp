<template>
  <v-card class="pa-4" color="surface">
    <div class="d-flex align-center justify-space-between mb-3">
      <div>
        <h2 class="text-subtitle-1 font-weight-bold text-secondary">
          近 30 日營收與毛利趨勢
        </h2>
        <div class="text-caption text-medium-emphasis">
          統計口徑：已完成訂單（依台灣歸屬日期）
        </div>
      </div>
    </div>

    <div v-if="points.length === 0" class="d-flex align-center justify-center text-medium-emphasis" style="height: 300px;">
      尚無近 30 日已完成訂單資料
    </div>
    <v-chart v-else :option="chartOption" autoresize style="height: 300px; width: 100%;" />
  </v-card>
</template>

<script setup lang="ts">
import type { ComposeOption } from 'echarts/core'
import type { LineSeriesOption, BarSeriesOption } from 'echarts/charts'
import type { GridComponentOption, TooltipComponentOption, LegendComponentOption } from 'echarts/components'
import type { DailySalesTrendPoint } from '~/types/dashboard'
import { formatCurrency } from '~/utils/formatters'

type TrendChartOption = ComposeOption<
  LineSeriesOption | BarSeriesOption | GridComponentOption | TooltipComponentOption | LegendComponentOption
>

const props = defineProps<{
  points: DailySalesTrendPoint[]
}>()

const chartOption = computed<TrendChartOption>(() => {
  const dates = props.points.map((p) => p.date.slice(5))
  const revenues = props.points.map((p) => p.revenue)
  const profits = props.points.map((p) => p.grossProfit)

  return {
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#FFFFFF',
      borderColor: '#E2E8F0',
      borderWidth: 1,
      textStyle: { color: '#334155', fontSize: 12 },
      formatter: (params: unknown) => {
        const list = Array.isArray(params) ? params : [params]
        const first = list[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const point = props.points[idx]
        if (!point) return ''
        return [
          `<div style="font-weight:600;margin-bottom:4px;">${point.date}（${point.orderCount} 筆）</div>`,
          `<div>營收：<strong>${formatCurrency(point.revenue)}</strong></div>`,
          `<div>毛利：<strong>${formatCurrency(point.grossProfit)}</strong></div>`,
        ].join('')
      },
    },
    legend: {
      top: 0,
      right: 0,
      textStyle: { color: '#334155', fontSize: 12 },
    },
    grid: {
      top: 36,
      left: 16,
      right: 16,
      bottom: 8,
      containLabel: true,
    },
    xAxis: {
      type: 'category',
      data: dates,
      axisLine: { lineStyle: { color: '#CBD5E1' } },
      axisLabel: { color: '#64748B', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#F1F5F9' } },
      axisLabel: {
        color: '#64748B',
        fontSize: 11,
        formatter: (val: number) => `NT$ ${val.toLocaleString('zh-TW')}`,
      },
    },
    series: [
      {
        name: '商品營收',
        type: 'bar',
        barMaxWidth: 16,
        itemStyle: { color: '#2563EB', borderRadius: [3, 3, 0, 0] },
        data: revenues,
      },
      {
        name: '單據毛利',
        type: 'line',
        smooth: false,
        symbolSize: 5,
        itemStyle: { color: '#16A34A' },
        lineStyle: { width: 2, color: '#16A34A' },
        data: profits,
      },
    ],
  }
})
</script>
