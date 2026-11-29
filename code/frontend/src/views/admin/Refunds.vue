<script setup lang="ts">
import OrdersTable from '../../components/OrdersTable.vue';
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>退款处理</h1>
      <p>查看退款失败订单，并发起人工重试。</p>
    </div>
  </div>
  <OrdersTable refunds-only />
</template>
