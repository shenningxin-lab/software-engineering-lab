import { api, body, query } from './client';
import type {
  User,
  Shop,
  Dish,
  CartItem,
  Order,
  OrderSummary,
  Task,
  Page,
  Quote,
  Address,
  Log,
  Stats,
} from './types';
export const orderApi = {
  summary: () => api<OrderSummary>('/orders/summary'),
  list: (q = {}) => api<Page<Order>>(`/orders?${query(q)}`),
  get: (no: string) => api<Order>(`/orders/${no}`),
  quote: (address: Address, remark: string) =>
    api<Quote>('/orders/quote', { method: 'POST', body: body({ address, remark }) }),
  create: (data: unknown, key: string) =>
    api<Order>('/orders', {
      method: 'POST',
      body: body(data),
      headers: { 'Idempotency-Key': key },
    }),
  action: (no: string, action: string, data?: unknown, key?: string) =>
    api<Order>(`/orders/${no}/${action}`, {
      method: 'POST',
      body: data === undefined ? undefined : body(data),
      headers: key ? { 'Idempotency-Key': key } : {},
    }),
};
