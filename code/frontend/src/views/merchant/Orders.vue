<script setup lang="ts">
import OrdersTable from '../../components/OrdersTable.vue';
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>本店订单</h1>
      <p>查询全部历史订单，查看取消原因、配送失败和退款进度。</p>
    </div>
  </div>
  <OrdersTable />
</template>
