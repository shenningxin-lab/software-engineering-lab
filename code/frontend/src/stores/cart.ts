import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { cartApi } from '../api/services';
import type { Dish, CartItem } from '../api/types';
export const useCart = defineStore('cart', () => {
  const items = ref<CartItem[]>([]),
    busy = ref(false),
    increaseVersion = ref(0);
  const count = computed(() => items.value.reduce((s, x) => s + x.quantity, 0));
  const amount = computed(
    () => items.value.reduce((s, x) => s + Math.round(x.subtotal * 100), 0) / 100,
  );
  async function load() {
    items.value = await cartApi.get();
  }
  async function replace(next: Pick<CartItem, 'dishId' | 'taste' | 'quantity'>[]) {
    if (busy.value) return;
    busy.value = true;
    try {
      const previousCount = count.value;
      items.value = await cartApi.replace(next);
      if (count.value > previousCount) increaseVersion.value++;
    } finally {
      busy.value = false;
    }
  }
  async function add(dish: Dish, taste: string) {
    const next = items.value.map((x) => ({
      dishId: x.dishId,
      taste: x.taste,
      quantity: x.quantity,
    }));
    const existing = next.find((x) => x.dishId === dish.id && x.taste === taste);
    if (existing) existing.quantity++;
    else next.push({ dishId: dish.id, taste, quantity: 1 });
    await replace(next);
  }
  async function quantity(item: CartItem, n: number) {
    await replace(
      items.value
        .map((x) => ({ dishId: x.dishId, taste: x.taste, quantity: x === item ? n : x.quantity }))
        .filter((x) => x.quantity > 0),
    );
  }
  return { items, busy, count, amount, increaseVersion, load, replace, add, quantity };
});
