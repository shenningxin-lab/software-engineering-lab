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
export const deliveryApi = {
  couriers: () => api<User[]>('/couriers'),
  tasks: (q = {}) => api<Page<Task>>(`/me/delivery-tasks?${query(q)}`),
  action: (id: number, action: string, data?: unknown) =>
    api<Task>(`/delivery-tasks/${id}/${action}`, {
      method: 'POST',
      body: data === undefined ? undefined : body(data),
    }),
};
