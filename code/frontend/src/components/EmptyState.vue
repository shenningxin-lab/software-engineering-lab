<script setup lang="ts">
import { Smile } from 'lucide-vue-next';
defineProps<{ text: string; description?: string }>();
</script>
<template>
  <div class="empty">
    <span class="empty-illustration"><Smile :size="32" /></span>
    <p>{{ text }}</p>
    <small v-if="description">{{ description }}</small>
    <slot />
  </div>
</template>
