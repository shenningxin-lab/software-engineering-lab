<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Stats } from '../api/types';
import { money } from '../utils/format';
import EmptyState from './EmptyState.vue';
const props = defineProps<{ stats: Stats }>();
const metric = ref('amount');
const selected = ref<string>();
const max = computed(() =>
  Math.max(
    1,
    ...props.stats.breakdown.map((row) =>
      metric.value === 'amount' ? row.amount : row.orderCount,
    ),
  ),
);
const chartWidth = computed(() => Math.max(props.stats.breakdown.length * 72, 300) + 'px');
</script>
<template>
  <section class="surface revenue-chart" aria-label="营业趋势">
    <div class="row-between">
      <div>
        <h2>营业趋势</h2>
        <p class="muted">{{ stats.startTime }} 至 {{ stats.endTime }} · 仅显示有完成订单的周期</p>
      </div>
      <el-radio-group v-model="metric" size="small" aria-label="图表指标"
        ><el-radio-button value="amount">营业额</el-radio-button
        ><el-radio-button value="count">订单量</el-radio-button></el-radio-group
      >
    </div>
    <div v-if="stats.breakdown.length" class="chart-scroll">
      <div class="chart-bars" :style="{ minWidth: chartWidth }">
        <button
          v-for="row in stats.breakdown"
          :key="row.period"
          type="button"
          class="chart-bar"
          :style="{
            height:
              Math.max(1, ((metric === 'amount' ? row.amount : row.orderCount) / max) * 90) + '%',
          }"
          :aria-label="
            row.period + ' 营业额 ' + money(row.amount) + ' 完成 ' + row.orderCount + ' 单'
          "
          :title="row.period + ' · ' + money(row.amount) + ' · ' + row.orderCount + ' 单'"
          @focus="selected = row.period"
          @blur="selected = undefined"
          @mouseenter="selected = row.period"
          @mouseleave="selected = undefined"
        >
          <span :class="{ 'chart-value-selected': selected === row.period }">{{
            metric === 'amount' ? money(row.amount) : row.orderCount
          }}</span>
        </button>
      </div>
      <div class="chart-labels" :style="{ minWidth: chartWidth }">
        <span v-for="row in stats.breakdown" :key="row.period">{{ row.period }}</span>
      </div>
    </div>
    <EmptyState v-else text="这段时间还没有完成订单" description="选择更长的时间范围再看看。" />
  </section>
</template>
