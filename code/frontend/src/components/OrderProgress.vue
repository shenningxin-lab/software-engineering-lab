<script setup lang="ts">
import { computed } from 'vue';
import { Check } from 'lucide-vue-next';
import type { Order } from '../api/types';
import { date, labels } from '../utils/format';
const props = defineProps<{ order: Order }>();
const stage = computed(
  () =>
    ({
      PENDING_PAYMENT: 0,
      PENDING_ACCEPT: 1,
      COOKING: 2,
      PENDING_DELIVERY: 2,
      DELIVERING: 3,
      COMPLETED: 4,
      CANCELLED: -1,
    })[props.order.status] ?? -1,
);
const steps = computed(() => [
  { label: '已下单', time: props.order.createTime },
  { label: '已支付', time: props.order.payTime },
  { label: '商家接单', time: null },
  { label: '配送', time: null },
  { label: '送达', time: props.order.finishTime },
]);
const description = computed(
  () =>
    ({
      PENDING_PAYMENT: '付款后，厨房就能收到你的订单。',
      PENDING_ACCEPT: '订单已支付，等商家接单。',
      COOKING: '厨房正在准备这一餐。',
      PENDING_DELIVERY: '餐品已做好，等待骑手取餐。',
      DELIVERING: '骑手正飞奔而来～请留意电话。',
      COMPLETED: '这一餐已送达，好好吃饭。',
      CANCELLED: '',
    })[props.order.status],
);
</script>
<template>
  <section v-if="stage >= 0" class="order-progress" aria-label="订单进度">
    <div class="progress-heading">
      <strong>这一餐的进度</strong><span>{{ labels[order.status] }}</span>
    </div>
    <ol class="progress-steps">
      <li
        v-for="(step, index) in steps"
        :key="step.label"
        :class="{ reached: index <= stage, current: index === stage }"
        :aria-current="index === stage ? 'step' : undefined"
      >
        <span class="progress-node"
          ><Check
            v-if="index < stage || order.status === 'COMPLETED'"
            :size="13"
            aria-hidden="true"
          /><span v-else>{{ index + 1 }}</span></span
        >
        <span
          v-if="stage === 3 && index === stage"
          class="progress-runner"
          aria-hidden="true"
        ></span>
        <strong>{{ step.label }}</strong>
        <time v-if="index <= stage && step.time" :datetime="step.time">{{ date(step.time) }}</time>
      </li>
    </ol>
    <p class="progress-description">{{ description }}</p>
  </section>
</template>
