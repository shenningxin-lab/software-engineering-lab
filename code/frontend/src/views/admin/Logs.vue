<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { adminApi } from '../../api/services';
import type { Log } from '../../api/types';
import { showError } from '../../api/client';
import { date, labels } from '../../utils/format';
import { Activity, Wallet, Package, UserRound, Truck } from 'lucide-vue-next';
const logIcon = (type: string) =>
  /PAY|REFUND/.test(type)
    ? Wallet
    : /DISH|STOCK/.test(type)
      ? Package
      : /USER|LOGIN|REGISTER/.test(type)
        ? UserRound
        : /DISPATCH|PICKUP|DELIVER/.test(type)
          ? Truck
          : Activity;
const logs = ref<Log[]>([]),
  total = ref(0),
  page = ref(1),
  operation = ref(''),
  operator = ref('');
const operations: Record<string, string> = {
  REGISTER: '注册',
  LOGIN: '登录',
  CREATE_ORDER: '下单',
  PAY: '支付',
  ACCEPT: '接单',
  COOK_DONE: '制作完成',
  DISPATCH: '派单',
  PICKUP: '取餐',
  DELIVER: '送达',
  DELIVER_FAIL: '配送失败',
  CANCEL: '取消',
  REFUND: '退款',
  REFUND_RETRY: '退款重试',
  UPDATE_DISH: '修改菜品',
  UPDATE_STOCK: '调整库存',
  UPDATE_USER: '修改账号',
};
async function load() {
  try {
    const r = await adminApi.logs({
      limit: 20,
      offset: (page.value - 1) * 20,
      operationType: operation.value,
      operatorId: operator.value,
    });
    logs.value = r.items;
    total.value = r.total;
  } catch (e) {
    showError(e);
  }
}
onMounted(load);
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>操作日志</h1>
      <p>关键操作保留人员、时间和原因，系统任务也可追踪。</p>
    </div>
  </div>
  <form
    class="toolbar"
    @submit.prevent="
      page = 1;
      load();
    "
  >
    <el-input v-model="operator" placeholder="操作人 ID（可选）" clearable /><el-select
      v-model="operation"
      placeholder="全部操作"
      clearable
      ><el-option
        v-for="(label, value) in operations"
        :key="value"
        :value="value"
        :label="label" /></el-select
    ><el-button type="primary" native-type="submit">查询</el-button>
  </form>
  <section class="surface table-surface">
    <el-table :data="logs"
      ><el-table-column label="时间" min-width="170"
        ><template #default="{ row }">{{ date(row.createTime) }}</template></el-table-column
      ><el-table-column label="操作人" min-width="130"
        ><template #default="{ row }"
          >{{ row.operatorName }}<small class="muted">{{ labels[row.role] }}</small></template
        ></el-table-column
      ><el-table-column label="操作" width="120"
        ><template #default="{ row }"
          ><span class="log-operation"
            ><component :is="logIcon(row.operationType)" :size="16" />{{
              operations[row.operationType] ?? row.operationType
            }}</span
          ></template
        ></el-table-column
      ><el-table-column
        prop="targetId"
        label="对象"
        min-width="180"
        show-overflow-tooltip
      /><el-table-column prop="content" label="内容" min-width="240"
        ><template #default="{ row }"
          ><details v-if="String(row.content ?? '').length > 72" class="log-content">
            <summary>{{ String(row.content).slice(0, 72) }}… 展开</summary>
            <p>{{ row.content }}</p>
          </details>
          <span v-else>{{ row.content || '—' }}</span></template
        ></el-table-column
      ></el-table
    ><el-pagination
      v-if="total > 20"
      v-model:current-page="page"
      :page-size="20"
      :total="total"
      layout="total,prev,pager,next"
      @current-change="load"
    />
  </section>
</template>
