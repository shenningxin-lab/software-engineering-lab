<script setup lang="ts">
import { ref } from 'vue';
import { orderApi, deliveryApi } from '../../api/services';
import type { Order, User } from '../../api/types';
import { showError } from '../../api/client';
import { money, date } from '../../utils/format';
import { usePolling } from '../../composables/usePolling';
import { ElMessage } from 'element-plus';
import EmptyState from '../../components/EmptyState.vue';
import StatusBadge from '../../components/StatusBadge.vue';
import { Truck } from 'lucide-vue-next';
const pendingCount = ref<number>(),
  page = ref(1),
  total = ref(0);
const orders = ref<Order[]>([]),
  couriers = ref<User[]>([]),
  selected = ref<Record<string, number>>({}),
  keys = new Map<string, string>(),
  busy = ref(''),
  assigned = ref(new Set<string>());
let loadVersion = 0;
async function load() {
  const version = ++loadVersion;
  const [o, c, summary] = await Promise.all([
    orderApi.list({ status: 'PENDING_DELIVERY', limit: 20, offset: (page.value - 1) * 20 }),
    deliveryApi.couriers(),
    orderApi.summary(),
  ]);
  if (version !== loadVersion) return;
  orders.value = o.items;
  total.value = o.total;
  pendingCount.value = summary.pendingDispatch;
  if (page.value > 1 && !o.items.length) {
    page.value = Math.max(1, Math.ceil(o.total / 20));
    await load();
    return;
  }
  couriers.value = c;
}
usePolling(load, 5000);
async function dispatch(o: Order) {
  const courierId = selected.value[o.orderNo];
  if (!courierId) {
    ElMessage.warning('请选择配送员');
    return;
  }
  busy.value = o.orderNo;
  const signature = o.orderNo + ':' + courierId;
  let key = keys.get(signature);
  if (!key) {
    key = crypto.randomUUID();
    keys.set(signature, key);
  }
  try {
    await orderApi.action(o.orderNo, 'dispatch', { courierId }, key);
    assigned.value.add(o.orderNo);
    ElMessage.success('已指派配送员，等待取餐');
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = '';
  }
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
      <h1>安排配送</h1>
      <p>选择已启用的配送员，任务创建后等待取餐。</p>
    </div>
    <el-button @click="refresh">刷新</el-button>
  </div>
  <div class="dispatch-summary">
    <Truck :size="20" /><span
      >待派单 <strong>{{ pendingCount ?? '—' }}</strong> 单</span
    ><small>制作完成，等待安排骑手</small>
  </div>
  <div class="dispatch-list">
    <article v-for="o in orders" :key="o.orderNo" class="surface dispatch-card">
      <div class="dispatch-info">
        <h2>
          {{ o.address.receiverName }} <span class="price">{{ money(o.amountDue) }}</span>
        </h2>
        <p>{{ o.address.detail }}</p>
        <small class="muted">{{ o.orderNo }}<br />{{ date(o.createTime) }}</small>
      </div>
      <div class="dispatch-controls">
        <template v-if="!o.deliveryTaskId && !assigned.has(o.orderNo)"
          ><el-select v-model="selected[o.orderNo]" placeholder="选择配送员" aria-label="选择配送员"
            ><el-option
              v-for="c in couriers"
              :key="c.id"
              :label="c.username"
              :value="c.id" /></el-select
          ><el-button type="primary" :loading="busy === o.orderNo" @click="dispatch(o)"
            >确认派单</el-button
          ></template
        >
        <div v-else class="dispatch-assigned">
          <StatusBadge status="ASSIGNED" /><small>已派单，等待取餐</small>
        </div>
      </div>
    </article>
    <EmptyState
      v-if="!orders.length"
      text="热饭还在厨房里"
      description="订单制作完成后，就可以在这里安排骑手。"
    />
  </div>
  <el-pagination
    v-if="total > 20"
    v-model:current-page="page"
    :page-size="20"
    :total="total"
    layout="total,prev,pager,next"
    @current-change="refresh"
  />
  <p class="fine-print">同一订单只创建一个配送任务，已派单订单再次派单会提示状态冲突。</p>
</template>
