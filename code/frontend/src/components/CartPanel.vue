<script setup lang="ts">
import { useCart } from '../stores/cart';
import { money } from '../utils/format';
import { showError } from '../api/client';
const cart = useCart();
async function clear() {
  try {
    await cart.replace([]);
  } catch (e) {
    showError(e);
  }
}
async function quantity(item: (typeof cart.items)[number], n: number) {
  try {
    await cart.quantity(item, n);
  } catch (e) {
    showError(e);
  }
}
</script>
<template>
  <aside class="cart-panel surface">
    <div class="row-between">
      <h2>
        已选菜品
        <small v-increase-pulse="cart.increaseVersion" class="cart-count">{{ cart.count }}</small>
      </h2>
      <button class="text-button" :disabled="cart.busy" @click="clear">清空</button>
    </div>
    <p v-if="!cart.items.length" class="muted cart-empty">肚子饿了吗？先逛逛吧</p>
    <div v-for="item in cart.items" :key="`${item.dishId}-${item.taste}`" class="cart-row">
      <div>
        <strong>{{ item.dishName }}</strong><small>{{ item.taste || '原味' }}</small
        ><span class="price">{{ money(item.subtotal) }}</span>
      </div>
      <div class="quantity">
        <button
          :disabled="cart.busy"
          :aria-label="`减少${item.dishName}`"
          @click="quantity(item, item.quantity - 1)"
        >
          −</button
        ><span v-increase-pulse="item.quantity">{{ item.quantity }}</span
        ><button
          :disabled="cart.busy"
          :aria-label="`增加${item.dishName}`"
          @click="quantity(item, item.quantity + 1)"
        >
          +
        </button>
      </div>
    </div>
    <div class="cart-footer">
      <div class="row-between">
        <span>商品合计</span><strong class="price">{{ money(cart.amount) }}</strong>
      </div>
      <p class="fine-print">配送费在结算时确认</p>
      <RouterLink v-if="cart.items.length" to="/customer/checkout" class="primary-link full-width"
        >去结算</RouterLink
      >
    </div>
  </aside>
</template>
