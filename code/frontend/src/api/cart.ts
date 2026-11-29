import { api, body, query } from './client';
import type {
  User,
  Shop,
  Dish,
  CartItem,
  Order,
  Task,
  Page,
  Quote,
  Address,
  Log,
  Stats,
} from './types';
export const cartApi = {
  get: () => api<CartItem[]>('/me/cart'),
  replace: (items: unknown[]) =>
    api<CartItem[]>('/me/cart', { method: 'PUT', body: body({ items }) }),
};
