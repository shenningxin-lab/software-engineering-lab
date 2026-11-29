<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { shopApi } from '../../api/services';
import type { Shop, Dish } from '../../api/types';
import { useCart } from '../../stores/cart';
import { showError } from '../../api/client';
import { money } from '../../utils/format';
import { ElMessage, ElMessageBox } from 'element-plus';
import CartPanel from '../../components/CartPanel.vue';
import DishArt from '../../components/DishArt.vue';
import EmptyState from '../../components/EmptyState.vue';
import ShopHero from '../../components/ShopHero.vue';
import { Plus } from 'lucide-vue-next';
const route = useRoute(),
  cart = useCart(),
  shop = ref<Shop>(),
  dishes = ref<Dish[]>([]),
  category = ref('全部'),
  selected = ref<Dish>(),
  taste = ref(''),
  dialog = ref(false),
  loading = ref(false);
const categories = computed(() => ['全部', ...new Set(dishes.value.map((d) => d.category))]);
const visible = computed(() =>
  dishes.value.filter((d) => category.value === '全部' || d.category === category.value),
);
onMounted(async () => {
  loading.value = true;
  try {
    const id = Number(route.params.id);
    shop.value = await shopApi.get(id);
    dishes.value = (await shopApi.dishes(id, { limit: 100 })).items;
    await cart.load();
  } catch (e) {
    showError(e);
  } finally {
    loading.value = false;
  }
});
async function choose(d: Dish) {
  if (cart.items.length && cart.items[0]?.shopId !== d.shopId) {
    try {
      await ElMessageBox.confirm('购物车中已有其他店铺菜品，是否清空后继续？', '更换店铺', {
        confirmButtonText: '清空并继续',
        cancelButtonText: '保留购物车',
      });
      await cart.replace([]);
    } catch {
      return;
    }
  }
  selected.value = d;
  taste.value = d.tastes[0] ?? '';
  if (d.tastes.length) dialog.value = true;
  else await add();
}
async function add() {
  if (!selected.value) return;
  try {
    await cart.add(selected.value, taste.value);
    dialog.value = false;
    ElMessage.success('已加入购物车');
  } catch (e) {
    showError(e);
  }
}
</script>
<template>
  <div v-loading="loading">
    <ShopHero :shop="shop" back />
    <div class="menu-layout">
      <section>
        <div class="category-tabs">
          <button
            v-for="c in categories"
            :key="c"
            :class="{ active: category === c }"
            @click="category = c"
          >
            {{ c }}
          </button>
        </div>
        <div class="dish-grid">
          <article v-for="dish in visible" :key="dish.id" class="dish-card">
            <DishArt :name="dish.name" :image="dish.imageUrl" :sold-out="dish.soldOut" />
            <div class="dish-content">
              <span class="dish-category">{{ dish.category }}</span>
              <h2>{{ dish.name }}</h2>
              <p>{{ dish.tastes.length ? dish.tastes.join(' / ') : '原味，简单好吃' }}</p>
              <div class="dish-purchase">
                <el-button
                  type="primary"
                  circle
                  :disabled="dish.soldOut || cart.busy"
                  :aria-label="`添加${dish.name}`"
                  @click="choose(dish)"
                  ><Plus :size="18"
                /></el-button>
                <strong class="price">{{ money(dish.price) }}</strong>
              </div>
              <small v-if="dish.soldOut" class="sold-out-note">今日售罄</small>
            </div>
          </article>
        </div>
        <EmptyState
          v-if="!visible.length && !loading"
          text="这道好味道，还在准备中"
          description="换个分类看看，或者返回店铺列表逛逛。"
        />
      </section>
      <CartPanel />
    </div>
    <el-dialog v-model="dialog" :title="selected?.name" width="min(440px,94vw)"
      ><p class="muted">选一个喜欢的口味</p>
      <el-radio-group v-model="taste"
        ><el-radio-button v-for="t in selected?.tastes" :key="t" :value="t">{{
          t
        }}</el-radio-button></el-radio-group
      ><template #footer
        ><el-button type="primary" :loading="cart.busy" @click="add"
          >加入购物车</el-button
        ></template
      ></el-dialog
    >
  </div>
</template>
