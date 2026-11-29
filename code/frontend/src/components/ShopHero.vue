<script setup lang="ts">
import { ref, watch } from 'vue';
import { MapPin } from 'lucide-vue-next';
import type { Shop } from '../api/types';
const props = defineProps<{
  shop?: Shop;
  heading?: string;
  description?: string;
  back?: boolean;
}>();
const broken = ref(false);
watch(
  () => props.shop?.coverImageUrl,
  () => {
    broken.value = false;
  },
);
const fallback = '/images/shop-placeholder.png';
</script>
<template>
  <section class="shop-hero" :class="{ 'shop-hero-workbench': heading }">
    <div class="hero-copy">
      <RouterLink v-if="back" to="/customer/shops" class="hero-back">返回店铺列表</RouterLink>
      <p class="hero-eyebrow">
        {{ heading ? '吃了吗 · 商家工作空间' : '吃了吗 · 今天也好好吃饭' }}
      </p>
      <h1>{{ heading || shop?.name || '店铺菜单' }}</h1>
      <p v-if="heading && shop" class="hero-shop-name">{{ shop.name }}</p>
      <p v-if="description" class="hero-description">{{ description }}</p>
      <p v-else-if="shop?.address" class="hero-description">
        <MapPin :size="15" />{{ shop.address }}
      </p>
      <div class="hero-actions">
        <span v-if="shop" class="hero-status"
          ><i :class="{ closed: shop.status !== 'OPEN' }"></i
          >{{ shop.status === 'OPEN' ? '营业中' : '休息中' }}</span
        >
        <slot />
      </div>
    </div>
    <div class="hero-photo" :class="{ 'hero-photo-placeholder': broken || !shop?.coverImageUrl }">
      <img
        :src="broken ? fallback : shop?.coverImageUrl || fallback"
        :alt="shop?.name ? `${shop.name}封面` : '店铺封面'"
        @error="broken = true"
      />
    </div>
  </section>
</template>
