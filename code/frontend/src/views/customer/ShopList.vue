<script setup lang="ts">
import { nextTick, ref, onMounted } from 'vue';
import { shopApi } from '../../api/services';
import type { Shop } from '../../api/types';
import { showError } from '../../api/client';
import EmptyState from '../../components/EmptyState.vue';
import { MapPin, ArrowUpRight } from 'lucide-vue-next';
const defaultCover = '/images/shop-placeholder.png';
const failedCovers = ref(new Set<number>());
const shops = ref<Shop[]>([]),
  keyword = ref(''),
  loading = ref(false),
  closed = ref(false),
  page = ref(1),
  total = ref(0);
const firstEntrance = ref(true);
async function load() {
  loading.value = true;
  try {
    const result = await shopApi.list({
      keyword: keyword.value,
      includeClosed: closed.value,
      offset: (page.value - 1) * 12,
      limit: 12,
    });
    shops.value = result.items;
    await nextTick();
    firstEntrance.value = false;
    failedCovers.value.clear();
    total.value = result.total;
  } catch (e) {
    showError(e);
  } finally {
    loading.value = false;
  }
}
onMounted(load);
</script>
<template>
  <section class="discovery-welcome">
    <div class="page-heading">
      <div>
        <h1>今天，想吃点什么？</h1>
        <p>从一份热饭开始，选你喜欢的口味。</p>
      </div>
    </div>
    <form
      class="toolbar"
      @submit.prevent="
        page = 1;
        load();
      "
    >
      <el-input
        v-model="keyword"
        placeholder="搜索店铺"
        clearable
        aria-label="搜索店铺"
      /><el-checkbox
        v-model="closed"
        @change="
          page = 1;
          load();
        "
        >包含休息店铺</el-checkbox
      ><el-button native-type="submit" type="primary">搜索</el-button>
    </form>
    <div class="welcome-food">
      <img src="/dishes/crab-platter.png" alt="" /><span>好好吃饭 · 每天都算数</span>
    </div>
  </section>
  <div class="section-heading">
    <h2>校园好味道</h2>
    <span>找到 {{ total }} 家店铺</span>
  </div>
  <div v-loading="loading" class="shop-grid">
    <RouterLink
      v-for="(shop, index) in shops"
      v-first-enter="firstEntrance ? index : false"
      :key="shop.id"
      :to="`/customer/menu/${shop.id}`"
      class="shop-card"
      ><div
        class="shop-banner"
        :class="{ 'shop-banner-placeholder': !shop.coverImageUrl || failedCovers.has(shop.id) }"
      >
        <img
          class="shop-cover-image"
          :src="failedCovers.has(shop.id) ? defaultCover : shop.coverImageUrl || defaultCover"
          :alt="
            shop.coverImageUrl && !failedCovers.has(shop.id)
              ? `${shop.name}的菜品封面`
              : '店铺默认封面'
          "
          @error="failedCovers.add(shop.id)"
        />
        <span class="shop-open-badge" :class="shop.status === 'OPEN' ? 'is-open' : 'is-closed'"
          ><i aria-hidden="true"></i>{{ shop.status === 'OPEN' ? '厨房开火中' : '休息中' }}</span
        >
      </div>
      <div class="shop-info">
        <div class="row-between">
          <h2>{{ shop.name }}</h2>
          <ArrowUpRight :size="22" />
        </div>
        <p><MapPin :size="16" />{{ shop.address || '地址待完善' }}</p>
        <span class="muted">{{
          shop.status === 'OPEN' ? '现点现做，可立即下单' : '可浏览菜品，暂时不能下单'
        }}</span>
      </div></RouterLink
    >
  </div>
  <EmptyState
    v-if="!loading && !shops.length"
    text="好味道，换个词再找找"
    description="试试店名，或清空搜索看看全部店铺。"
  /><el-pagination
    v-if="total > 12"
    v-model:current-page="page"
    :page-size="12"
    :total="total"
    layout="prev,pager,next"
    @current-change="load"
  />
</template>
