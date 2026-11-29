<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { orderApi, shopApi } from '../../api/services';
import type { Order, Shop } from '../../api/types';
import { usePolling } from '../../composables/usePolling';
import { showError } from '../../api/client';
import { money, date, labels } from '../../utils/format';
import { ElMessage } from 'element-plus';
import CancellationReasonDialog from '../../components/CancellationReasonDialog.vue';
const reasonDialog = ref<InstanceType<typeof CancellationReasonDialog>>();
import OrderDetail from '../../components/OrderDetail.vue';
import EmptyState from '../../components/EmptyState.vue';
import ShopHero from '../../components/ShopHero.vue';
import { useAuth } from '../../stores/auth';
const shop = ref<Shop>();
const auth = useAuth();
onMounted(async () => {
  if (!auth.user?.shopId) return;
  try {
    shop.value = await shopApi.get(auth.user.shopId);
  } catch (e) {
    showError(e);
  }
});
const columns = ['PENDING_ACCEPT', 'COOKING', 'PENDING_DELIVERY'],
  rows = ref<Record<string, Order[]>>({}),
  loading = ref(false),
  busy = ref(false),
  selected = ref<Order>(),
  dialog = ref(false);
async function load() {
  loading.value = true;
  try {
    const all = await Promise.all(columns.map((status) => orderApi.list({ status, limit: 100 })));
    rows.value = Object.fromEntries(columns.map((s, i) => [s, all[i]?.items ?? []]));
  } finally {
    loading.value = false;
  }
}
usePolling(load, 5000);
async function refresh() {
  try {
    await load();
  } catch (e) {
    showError(e);
  }
}
async function detail(o: Order) {
  try {
    selected.value = await orderApi.get(o.orderNo);
    dialog.value = true;
  } catch (e) {
    showError(e);
  }
}
async function action(o: Order, action: string) {
  busy.value = true;
  try {
    let data: unknown;
    if (action === 'cancel') {
      data = await reasonDialog.value!.open('MERCHANT');
      if (!data) return;
    }
    await orderApi.action(o.orderNo, action, data);
    ElMessage.success(
      action === 'accept'
        ? '已接单，可以开始制作'
        : action === 'complete-cooking'
          ? '制作完成，请安排配送'
          : '订单已取消',
    );
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <CancellationReasonDialog ref="reasonDialog" />
  <ShopHero :shop="shop" heading="接单工作台" description="先接单，再制作。把每一餐热乎送出。">
    <el-button @click="refresh">刷新订单</el-button>
  </ShopHero>
  <div class="workbench" v-loading="loading">
    <section v-for="state in columns" :key="state" class="work-column">
      <header>
        <span :class="['column-dot', state.toLowerCase()]"></span>
        <h2>{{ labels[state] }}</h2>
        <span>{{ rows[state]?.length ?? 0 }}</span>
      </header>
      <article v-for="order in rows[state]" :key="order.orderNo" class="ticket">
        <div class="row-between">
          <strong>{{ order.address.receiverName }}</strong><span class="price">{{
            money(order.amountDue)
          }}</span>
        </div>
        <button class="order-link" @click="detail(order)">{{ order.orderNo }}</button>
        <p class="ticket-items">
          {{
            order.items
              .slice(0, 3)
              .map((item) => item.dishName + ' × ' + item.quantity)
              .join(' / ')
          }}
        </p>
        <p>{{ order.address.detail }}</p>
        <p v-if="order.remark" class="ticket-remark">备注：{{ order.remark }}</p>
        <small class="muted">{{ date(order.payTime) }}</small>
        <div class="ticket-actions">
          <el-button
            v-if="state === 'PENDING_ACCEPT'"
            type="primary"
            :disabled="busy"
            @click="action(order, 'accept')"
            >接单</el-button
          ><el-button
            v-if="state === 'COOKING'"
            type="primary"
            :disabled="busy"
            @click="action(order, 'complete-cooking')"
            >制作完成</el-button
          ><RouterLink
            v-if="state === 'PENDING_DELIVERY'"
            to="/merchant/dispatch"
            class="primary-link"
            >安排配送</RouterLink
          ><el-button
            v-if="state !== 'PENDING_DELIVERY'"
            :disabled="busy"
            @click="action(order, 'cancel')"
            >{{ state === 'PENDING_ACCEPT' ? '拒单' : '取消' }}</el-button
          ><el-button link @click="detail(order)">查看菜品</el-button>
        </div>
      </article>
      <EmptyState
        v-if="!rows[state]?.length"
        :text="
          state === 'PENDING_ACCEPT'
            ? '新订单还在路上'
            : state === 'COOKING'
              ? '厨房暂时歇一歇'
              : '热饭准备好，再出发'
        "
        :description="
          state === 'PENDING_ACCEPT'
            ? '新单到来会自动出现在这里。'
            : state === 'COOKING'
              ? '接单后，这里会显示待制作的餐品。'
              : '制作完成的订单会在这里等候派单。'
        "
      />
    </section>
  </div>
  <el-dialog v-model="dialog" title="订单详情" width="min(620px,94vw)"
    ><OrderDetail v-if="selected" :order="selected"
  /></el-dialog>
</template>
