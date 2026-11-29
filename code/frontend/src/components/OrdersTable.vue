<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { useAuth } from '../stores/auth';
import { orderApi } from '../api/services';
import { showError } from '../api/client';
import type { Order, OrderSummary } from '../api/types';
import { money, date, labels } from '../utils/format';
import { cancellationSource } from '../utils/cancellation';
import { ElMessage } from 'element-plus';
import CancellationReasonDialog from './CancellationReasonDialog.vue';
const reasonDialog = ref<InstanceType<typeof CancellationReasonDialog>>();
import { usePolling } from '../composables/usePolling';
import StatusBadge from './StatusBadge.vue';
import OrderDetail from './OrderDetail.vue';
import EmptyState from './EmptyState.vue';
import FilterTabs from './FilterTabs.vue';
const props = defineProps<{ refundsOnly?: boolean }>(),
  auth = useAuth(),
  route = useRoute(),
  rows = ref<Order[]>([]),
  total = ref(0),
  page = ref(1),
  status = ref(''),
  orderNo = ref(''),
  loading = ref(false),
  category = ref('total'),
  summary = ref<OrderSummary>(),
  selected = ref<Order>(),
  detailOpen = ref(false),
  busy = ref(false);
const categories = [
  { id: 'total', label: '全部' },
  { id: 'pendingPayment', label: '待付款' },
  { id: 'inProgress', label: '进行中' },
  { id: 'completed', label: '已完成' },
  { id: 'cancelled', label: '已取消' },
] as const;
const categoryStatuses: Record<string, string> = {
  pendingPayment: 'PENDING_PAYMENT',
  completed: 'COMPLETED',
  cancelled: 'CANCELLED',
};
const statusOptions = [
  { value: '', label: '全部' },
  ...[
    'PENDING_PAYMENT',
    'PENDING_ACCEPT',
    'COOKING',
    'PENDING_DELIVERY',
    'DELIVERING',
    'COMPLETED',
    'CANCELLED',
  ].map((value) => ({ value, label: labels[value]! })),
];
function selectStatus(value: string) {
  status.value = value;
  page.value = 1;
  void refresh();
}
function openCard(event: MouseEvent, no: string) {
  if (event.target instanceof Element && event.target.closest('button, a, input, select, textarea'))
    return;
  void detail(no);
}
let loadVersion = 0;
async function load() {
  const version = ++loadVersion;
  const customer = auth.user?.role === 'CUSTOMER';
  loading.value = true;
  try {
    const [result, counts] = await Promise.all([
      orderApi.list({
        limit: 20,
        offset: (page.value - 1) * 20,
        status: customer ? categoryStatuses[category.value] : status.value,
        statusGroup: customer && category.value === 'inProgress' ? 'IN_PROGRESS' : undefined,
        orderNo: orderNo.value,
        refundStatus: props.refundsOnly ? 'FAILED' : undefined,
      }),
      customer ? orderApi.summary() : Promise.resolve(undefined),
    ]);
    if (version !== loadVersion) return;
    rows.value = result.items;
    total.value = result.total;
    if (counts) summary.value = counts;
    if (page.value > 1 && !result.items.length) {
      page.value = Math.max(1, Math.ceil(result.total / 20));
      await load();
      return;
    }
    if (detailOpen.value && selected.value) {
      const order = await orderApi.get(selected.value.orderNo);
      if (version === loadVersion) selected.value = order;
    }
  } finally {
    if (version === loadVersion) loading.value = false;
  }
}
function selectCategory(id: string) {
  category.value = id;
  page.value = 1;
  void refresh();
}

async function refresh() {
  try {
    await load();
  } catch (e) {
    showError(e);
  }
}
usePolling(load);
onMounted(async () => {
  if (typeof route.query.order === 'string') await detail(route.query.order);
});
async function detail(no: string) {
  try {
    selected.value = await orderApi.get(no);
    detailOpen.value = true;
  } catch (e) {
    showError(e);
  }
}
function canCancel(o: Order) {
  return auth.user?.role === 'CUSTOMER'
    ? ['PENDING_PAYMENT', 'PENDING_ACCEPT'].includes(o.status)
    : auth.user?.role === 'MERCHANT'
      ? ['PENDING_ACCEPT', 'COOKING', 'PENDING_DELIVERY'].includes(o.status)
      : o.status === 'PENDING_DELIVERY';
}
async function action(o: Order, action: string) {
  busy.value = true;
  try {
    let data: unknown;
    if (action === 'cancel') {
      data = await reasonDialog.value!.open(auth.user!.role);
      if (!data) return;
    }
    await orderApi.action(o.orderNo, action, data);
    ElMessage.success(
      action === 'pay' ? '支付成功' : action === 'refund/retry' ? '已发起退款重试' : '订单已取消',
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
  <div v-if="refundsOnly" class="refund-attention">
    <strong>关注退款失败的订单</strong><span>核对失败原因后，可在操作栏重新发起退款。</span>
  </div>
  <div v-if="auth.user?.role === 'CUSTOMER'" class="customer-order-filters">
    <div class="order-category-tabs" role="group" aria-label="订单分类">
      <button
        v-for="item in categories"
        :key="item.id"
        type="button"
        :class="{ active: category === item.id }"
        :aria-pressed="category === item.id"
        @click="selectCategory(item.id)"
      >
        {{ item.label }}<span>{{ summary?.[item.id] ?? '—' }}</span>
      </button>
    </div>
    <el-button @click="refresh" :loading="loading">刷新</el-button>
  </div>
  <section v-else class="filter-panel">
    <form
      class="toolbar filter-search"
      @submit.prevent="
        page = 1;
        refresh();
      "
    >
      <el-input v-model="orderNo" placeholder="输入订单号" clearable aria-label="订单号" />
      <el-button native-type="submit" type="primary">查询</el-button
      ><el-button @click="refresh">刷新</el-button>
    </form>
    <FilterTabs
      :model-value="status"
      :options="statusOptions"
      label="订单状态筛选"
      @update:model-value="selectStatus"
    />
  </section>
  <div v-if="auth.user?.role === 'CUSTOMER'" class="customer-order-list" v-loading="loading">
    <article
      v-for="row in rows"
      :key="row.orderNo"
      class="customer-order-card"
      @click="openCard($event, row.orderNo)"
    >
      <header class="customer-order-card-head">
        <div class="customer-shop-mark">
          <span>{{ row.shopName?.slice(0, 1) || '店' }}</span>
          <div>
            <strong :data-testid="'order-' + row.orderNo"> {{ row.shopName }}</strong><small>{{
              date(row.createTime)
            }}</small>
          </div>
        </div>
        <span v-status-highlight="row.status" class="status-cell-feedback"
          ><StatusBadge :status="row.status"
        /></span>
      </header>
      <div class="customer-order-card-body">
        <div class="customer-order-summary">
          <strong>{{
            row.items?.length
              ? [...new Set(row.items.map((i) => i.dishName))].slice(0, 3).join('、') +
                (new Set(row.items.map((i) => i.dishName)).size > 3 ? ' 等' : '')
              : '本单菜品'
          }}</strong><small>{{
            row.items?.length
              ? '共 ' + row.items.reduce((n, i) => n + i.quantity, 0) + ' 份'
              : '点击详情查看菜品'
          }}</small>
        </div>
        <strong class="price customer-card-amount">{{ money(row.amountDue) }}</strong>
      </div>
      <div v-if="row.status === 'CANCELLED'" class="cancellation-summary">
        <strong>{{ cancellationSource(row) }}</strong><small>{{
          row.cancelReason || '原因未记录'
        }}</small>
      </div>
      <p v-if="row.status === 'DELIVERING'" class="delivery-caption">骑手正飞奔而来～</p>
      <div v-if="row.refundStatus !== 'NONE'" class="card-refund">
        <span>退款状态</span><StatusBadge :status="row.refundStatus" />
      </div>
      <footer class="customer-order-card-foot">
        <span class="customer-order-number">订单号 {{ row.orderNo }}</span>
        <div>
          <el-button
            link
            type="primary"
            :title="'查看' + row.shopName + '订单详情'"
            @click.stop="detail(row.orderNo)"
            >详情</el-button
          >
          <el-button
            v-if="row.status === 'PENDING_PAYMENT'"
            link
            type="primary"
            :disabled="busy"
            @click.stop="action(row, 'pay')"
            >支付</el-button
          >
          <el-button
            v-if="canCancel(row)"
            link
            type="danger"
            :disabled="busy"
            @click.stop="action(row, 'cancel')"
            >取消</el-button
          >
        </div>
      </footer>
    </article>
    <EmptyState
      v-if="!rows.length"
      text="这一餐，还在等你安排"
      description="去逛逛店铺，选一份今天想吃的。"
    />
  </div>
  <div v-else class="surface table-surface" v-loading="loading">
    <el-table :data="rows" row-key="orderNo">
      <el-table-column label="订单" min-width="235">
        <template #default="{ row }"
          ><button
            class="order-link"
            :data-testid="'order-' + row.orderNo"
            :aria-label="'查看' + row.orderNo + '订单'"
            @click="detail(row.orderNo)"
          >
            {{ row.orderNo }}</button
          ><small class="muted">{{ row.shopName }}</small></template
        >
      </el-table-column>
      <el-table-column label="下单时间" min-width="170"
        ><template #default="{ row }">{{ date(row.createTime) }}</template></el-table-column
      >
      <el-table-column label="应付金额" width="115" align="right"
        ><template #default="{ row }"
          ><span class="price">{{ money(row.amountDue) }}</span></template
        ></el-table-column
      >
      <el-table-column label="订单状态" min-width="210"
        ><template #default="{ row }"
          ><span v-status-highlight="row.status" class="status-cell-feedback"
            ><StatusBadge :status="row.status"
          /></span>
          <div v-if="row.status === 'CANCELLED'" class="cancellation-summary">
            <strong>{{ cancellationSource(row) }}</strong><small :title="row.cancelReason ?? ''">{{
              row.cancelReason || '原因未记录'
            }}</small>
          </div></template
        ></el-table-column
      >
      <el-table-column label="退款" width="110"
        ><template #default="{ row }"
          ><span v-if="row.refundStatus === 'NONE'">—</span
          ><StatusBadge v-else :status="row.refundStatus" /></template
      ></el-table-column>
      <el-table-column v-if="refundsOnly" label="待退款金额" width="130" align="right"
        ><template #default="{ row }"
          ><span class="price price-refund">{{ money(row.amountDue) }}</span></template
        ></el-table-column
      >
      <el-table-column v-if="refundsOnly" label="失败原因" min-width="200"
        ><template #default="{ row }"
          ><span class="refund-failure-reason">{{
            row.refundReason || '未记录失败原因'
          }}</span></template
        ></el-table-column
      >
      <el-table-column label="操作" min-width="165"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="detail(row.orderNo)">详情</el-button
          ><el-button
            v-if="canCancel(row)"
            link
            type="danger"
            :disabled="busy"
            @click="action(row, 'cancel')"
            >取消</el-button
          ><el-button
            v-if="auth.user?.role === 'ADMIN' && row.refundStatus === 'FAILED'"
            link
            type="primary"
            :disabled="busy"
            @click="action(row, 'refund/retry')"
            >重试退款</el-button
          ></template
        ></el-table-column
      >
      <template #empty
        ><EmptyState
          :text="refundsOnly ? '当前没有退款失败的订单' : '暂时没有符合条件的订单'"
          :description="
            refundsOnly ? '这一餐的售后，暂时都处理妥当了。' : '试试其他筛选条件，或稍后刷新。'
          "
      /></template>
    </el-table>
    <el-pagination
      v-if="total > 20"
      v-model:current-page="page"
      :page-size="20"
      :total="total"
      layout="total,prev,pager,next"
      @current-change="refresh"
    />
  </div>
  <el-pagination
    v-if="auth.user?.role === 'CUSTOMER' && total > 20"
    v-model:current-page="page"
    :page-size="20"
    :total="total"
    layout="total,prev,pager,next"
    @current-change="refresh"
  />
  <el-dialog
    class="order-detail-dialog"
    v-model="detailOpen"
    title="订单详情"
    width="min(620px,94vw)"
    ><OrderDetail
      v-if="selected"
      :order="selected"
      :show-order-no="auth.user?.role !== 'CUSTOMER'"
    /><template #footer
      ><el-button
        v-if="selected && auth.user?.role === 'CUSTOMER' && selected.status === 'PENDING_PAYMENT'"
        type="primary"
        :loading="busy"
        @click="action(selected, 'pay')"
        >支付 {{ money(selected.amountDue) }}</el-button
      ><el-button @click="detailOpen = false">关闭</el-button></template
    ></el-dialog
  >
</template>
