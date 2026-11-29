<script setup lang="ts">
import { ref } from 'vue';
import { useAuth } from '../../stores/auth';
import { adminApi } from '../../api/services';
import type { Stats } from '../../api/types';
import { showError } from '../../api/client';
import { money } from '../../utils/format';
import { usePolling } from '../../composables/usePolling';
import RevenueChart from '../../components/RevenueChart.vue';
const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }),
  start = ref(today),
  end = ref(today),
  granularity = ref('DAY'),
  stats = ref<Stats>(),
  loading = ref(false);
let loadVersion = 0;
async function load() {
  const version = ++loadVersion;
  loading.value = true;
  try {
    const result = await adminApi.turnover(useAuth().user!.shopId!, {
      startTime: start.value,
      endTime: end.value,
      granularity: granularity.value,
    });
    if (version === loadVersion) stats.value = result;
  } finally {
    if (version === loadVersion) loading.value = false;
  }
}
usePolling(load, 30000);
function setRange(kind: string) {
  const endDate = new Date(today + 'T00:00:00Z');
  const startDate = new Date(endDate);
  if (kind === 'last7') startDate.setUTCDate(startDate.getUTCDate() - 6);
  else if (kind === 'month') startDate.setUTCDate(1);
  start.value = startDate.toISOString().slice(0, 10);
  end.value = today;
  void refresh();
}
async function refresh() {
  try {
    await load();
  } catch (e) {
    showError(e);
  }
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>营业统计</h1>
      <p>按完成时间统计营业额，成功退款单独列出。</p>
    </div>
  </div>
  <form class="toolbar statistics-toolbar" @submit.prevent="refresh">
    <div class="quick-ranges">
      <button
        type="button"
        :class="{ active: start === today && end === today }"
        @click="setRange('today')"
      >
        今天</button
      ><button type="button" @click="setRange('last7')">近7天</button
      ><button type="button" @click="setRange('month')">本月</button>
    </div>
    <el-date-picker
      v-model="start"
      type="date"
      value-format="YYYY-MM-DD"
      placeholder="开始日期"
    /><span>至</span
    ><el-date-picker
      v-model="end"
      type="date"
      value-format="YYYY-MM-DD"
      placeholder="结束日期"
    /><el-select v-model="granularity"
      ><el-option label="按日" value="DAY" /><el-option label="按月" value="MONTH" /></el-select
    ><el-button type="primary" native-type="submit">查询</el-button>
  </form>
  <div v-if="stats" class="statistics-results" v-loading="loading">
    <div class="metrics">
      <div>
        <span>营业额</span><strong class="price">{{ money(stats.totalAmount) }}</strong>
      </div>
      <div>
        <span>完成订单</span><strong>{{ stats.orderCount }}</strong>
      </div>
      <div>
        <span>成功退款</span
        ><strong class="price price-refund">{{ money(stats.refundAmount) }}</strong>
      </div>
      <div>
        <span>退款订单</span><strong>{{ stats.refundCount }}</strong>
      </div>
    </div>
    <RevenueChart :stats="stats" />
    <section class="surface">
      <h2>营业额明细</h2>
      <el-table :data="stats.breakdown"
        ><el-table-column prop="period" label="周期" /><el-table-column
          prop="orderCount"
          label="完成订单"
          align="right"
        /><el-table-column label="营业额" align="right"
          ><template #default="{ row }"
            ><span class="price">{{ money(row.amount) }}</span></template
          ></el-table-column
        ></el-table
      >
    </section>
  </div>
</template>
