<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { UtensilsCrossed, Leaf, CupSoda } from 'lucide-vue-next';
const p = defineProps<{ name: string; image?: string | null; soldOut?: boolean }>();
const broken = ref(false);
watch(
  () => p.image,
  () => {
    broken.value = false;
  },
);
const kind = computed(() =>
  p.name.includes('汤') ? 'drink' : p.name.includes('蔬') ? 'green' : 'rice',
);
</script>
<template>
  <div class="dish-art" :class="[kind, { 'dish-art-sold-out': soldOut }]">
    <img
      v-if="image && !broken"
      :src="image"
      :alt="name"
      loading="lazy"
      @error="broken = true"
    /><template v-else
      ><span class="plate"
        ><CupSoda v-if="kind === 'drink'" :size="42" /><Leaf
          v-else-if="kind === 'green'"
          :size="42" /><UtensilsCrossed v-else :size="42" /></span
      ><span class="dish-art-name">{{ name }}</span></template
    >
    <span v-if="soldOut" class="sold-out-overlay">已售罄</span>
  </div>
</template>
