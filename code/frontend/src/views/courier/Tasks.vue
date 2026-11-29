<script setup lang="ts">
import { nextTick, ref } from 'vue';
import { deliveryApi } from '../../api/services';
import type { Task } from '../../api/types';
import { showError } from '../../api/client';
import { money } from '../../utils/format';
import { usePolling } from '../../composables/usePolling';
import { ElMessage, ElMessageBox } from 'element-plus';
import CancellationReasonDialog from '../../components/CancellationReasonDialog.vue';
const reasonDialog = ref<InstanceType<typeof CancellationReasonDialog>>();
import StatusBadge from '../../components/StatusBadge.vue';
import EmptyState from '../../components/EmptyState.vue';
import { MapPin, Store, Phone } from 'lucide-vue-next';
const status = ref('ASSIGNED'),
  tasks = ref<Task[]>([]),
  total = ref(0),
  page = ref(1),
  busy = ref<number>();
const firstEntrance = ref(true);
async function load() {
  const r = await deliveryApi.tasks({
    status: status.value,
    limit: 20,
    offset: (page.value - 1) * 20,
  });
  tasks.value = r.items;
  await nextTick();
  firstEntrance.value = false;
  total.value = r.total;
}
usePolling(load, 5000);
async function refresh() {
  try {
    await load();
  } catch (e) {
    showError(e);
  }
}
async function action(t: Task, action: string) {
  busy.value = t.id;
  try {
    let data: unknown;
    if (action === 'fail') {
      data = await reasonDialog.value!.open('COURIER');
      if (!data) return;
    } else {
      try {
        await ElMessageBox.confirm(
          action === 'pickup' ? '确认已经取到本单餐品？' : '确认已经将餐品送达收货人？',
          action === 'pickup' ? '确认取餐' : '确认送达',
          { confirmButtonText: '确认', cancelButtonText: '返回' },
        );
      } catch {
        return;
      }
    }
    await deliveryApi.action(t.id, action, data);
    ElMessage.success(
      action === 'pickup'
        ? '已取餐，开始配送'
        : action === 'deliver'
          ? '已确认送达'
          : '配送失败已记录，订单已取消并发起退款',
    );
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = undefined;
  }
}
</script>
<template>
  <CancellationReasonDialog ref="reasonDialog" />
  <div class="page-heading courier-route-heading">
    <div>
      <p class="courier-kicker">吃了吗 · 配送工作空间</p>
      <h1>我的配送任务</h1>
      <p>核对餐品与地址，安全送达。</p>
    </div>
    <el-button @click="refresh">刷新</el-button>
  </div>
  <div class="category-tabs">
    <button
      v-for="s in [
        { id: 'ASSIGNED', name: '待取餐' },
        { id: 'DELIVERING', name: '配送中' },
        { id: 'COMPLETED', name: '已完成' },
        { id: 'FAILED', name: '失败记录' },
      ]"
      :key="s.id"
      :class="{ active: status === s.id }"
      @click="
        status = s.id;
        page = 1;
        refresh();
      "
    >
      {{ s.name }}
    </button>
  </div>
  <div class="task-grid">
    <article
      v-for="(t, index) in tasks"
      v-first-enter="firstEntrance ? index : false"
      :key="t.id"
      class="surface task-card"
      :class="`task-${t.status.toLowerCase()}`"
    >
      <div class="row-between">
        <StatusBadge :status="t.status" /><strong class="price task-price">{{
          money(t.amountDue)
        }}</strong>
      </div>
      <p class="order-number">{{ t.orderNo }}</p>
      <div class="task-address">
        <Store />
        <div>
          <small>取餐</small>
          <h2>{{ t.shopName }}</h2>
          <p>{{ t.shopAddress }}</p>
          <span class="contact-phone"><Phone :size="14" />{{ t.shopPhone }}</span>
        </div>
      </div>
      <div class="route-connector" aria-hidden="true">
        <span><i v-if="t.status === 'DELIVERING'" class="route-runner"></i></span><b>↓</b>
      </div>
      <div class="task-address destination">
        <MapPin />
        <div>
          <small>送达</small>
          <h2>{{ t.receiverName }}</h2>
          <p>{{ t.deliveryAddress }}</p>
          <span class="contact-phone"><Phone :size="14" />{{ t.receiverPhone }}</span>
        </div>
      </div>
      <p v-if="t.failReason" class="refund-note">失败原因：{{ t.failReason }}</p>
      <el-button
        v-if="t.status === 'ASSIGNED'"
        type="primary"
        size="large"
        class="full-width"
        :loading="busy === t.id"
        @click="action(t, 'pickup')"
        >确认取餐</el-button
      ><template v-if="t.status === 'DELIVERING'"
        ><el-button
          type="primary"
          size="large"
          class="full-width"
          :loading="busy === t.id"
          @click="action(t, 'deliver')"
          >确认送达</el-button
        ><button class="text-button failure-link" :disabled="!!busy" @click="action(t, 'fail')">
          报告配送失败
        </button></template
      >
    </article>
  </div>
  <EmptyState
    v-if="!tasks.length"
    text="这一程，先歇歇脚"
    :description="
      status === 'ASSIGNED'
        ? '新任务派来后会出现在这里，稍后刷新看看。'
        : '可以切换其他任务分类看看。'
    "
  /><el-pagination
    v-if="total > 20"
    v-model:current-page="page"
    :page-size="20"
    :total="total"
    layout="prev,pager,next"
    @current-change="refresh"
  />
</template>
