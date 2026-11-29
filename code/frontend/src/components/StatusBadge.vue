<script setup lang="ts">
import { labels } from '../utils/format';
defineProps<{ status: string }>();
</script>
<template>
  <Transition name="status-pop" mode="out-in">
    <span :key="status" class="status" :class="status.toLowerCase()"
      ><i class="status-dot" aria-hidden="true"></i>{{ labels[status] ?? status }}</span
    >
  </Transition>
</template>
