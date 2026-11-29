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
export const shopApi = {
  list: (q = {}) => api<Page<Shop>>(`/shops?${query(q)}`),
  get: (id: number) => api<Shop>(`/shops/${id}`),
  update: (id: number, data: unknown) =>
    api<Shop>(`/shops/${id}`, { method: 'PATCH', body: body(data) }),
  dishes: (id: number, q = {}) => api<Page<Dish>>(`/shops/${id}/dishes?${query(q)}`),
  createDish: (id: number, data: unknown) =>
    api<Dish>(`/shops/${id}/dishes`, { method: 'POST', body: body(data) }),
  updateDish: (shop: number, id: number, data: unknown, key?: string) =>
    api<Dish>(`/shops/${shop}/dishes/${id}`, {
      method: 'PATCH',
      body: body(data),
      headers: key ? { 'Idempotency-Key': key } : {},
    }),
};
