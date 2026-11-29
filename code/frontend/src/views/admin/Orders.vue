<script setup lang="ts">
import { ref, onMounted } from 'vue';
import OrdersTable from '../../components/OrdersTable.vue';
import { adminApi, orderApi } from '../../api/services';
import { showError } from '../../api/client';
import { money } from '../../utils/format';
import { ClipboardList, CircleCheck, Wallet, RotateCcw } from 'lucide-vue-next';
import type { OrderSummary } from '../../api/types';
const stats = ref<Record<string, number>>();
const summary = ref<OrderSummary>();
const distribution = [
  { key: 'pendingPayment', label: '待付款', color: '#e9a459' },
  { key: 'inProgress', label: '进行中', color: '#6e9fc9' },
  { key: 'completed', label: '已完成', color: '#4e947a' },
  { key: 'cancelled', label: '已取消', color: '#b1bbc6' },
] as const;
onMounted(async () => {
  try {
    [stats.value, summary.value] = await Promise.all([adminApi.overview(), orderApi.summary()]);
  } catch (e) {
    showError(e);
  }
});
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>全局订单</h1>
      <p>订单进度、资金状态与操作记录统一追踪。</p>
    </div>
  </div>
  <div v-if="stats" class="metrics overview-metrics">
    <div class="metric-ink">
      <div class="metric-label"><ClipboardList :size="19" /><span>订单总数</span></div>
      <strong>{{ stats.orderCount }}</strong>
    </div>
    <div class="metric-green">
      <div class="metric-label"><CircleCheck :size="19" /><span>已完成</span></div>
      <strong>{{ stats.completedOrderCount }}</strong>
    </div>
    <div class="metric-orange">
      <div class="metric-label"><Wallet :size="19" /><span>营业额</span></div>
      <strong class="price metric-amount">{{ money(stats.turnoverAmount ?? 0) }}</strong>
    </div>
    <div class="metric-red">
      <div class="metric-label"><RotateCcw :size="19" /><span>成功退款</span></div>
      <strong class="price price-refund metric-amount">{{ money(stats.refundAmount ?? 0) }}</strong>
    </div>
  </div>
  <section v-if="summary" class="surface order-distribution">
    <div class="section-heading">
      <h2>订单状态分布</h2>
      <span>全部 {{ summary.total }} 单</span>
    </div>
    <div class="distribution-bar" aria-label="订单状态分布">
      <span
        v-for="item in distribution"
        :key="item.key"
        :style="{ flex: summary[item.key] || 0, background: item.color }"
        :title="item.label + ' ' + summary[item.key] + ' 单'"
      ></span>
    </div>
    <div class="distribution-legend">
      <span v-for="item in distribution" :key="item.key"
        ><i :style="{ background: item.color }"></i>{{ item.label
        }}<strong>{{ summary[item.key] }}</strong></span
      >
    </div>
  </section>
  <OrdersTable />
</template>
