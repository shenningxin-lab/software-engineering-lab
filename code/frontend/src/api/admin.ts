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
export const adminApi = {
  users: (q = {}) => api<Page<User>>(`/users?${query(q)}`),
  createUser: (data: unknown) => api<User>('/users', { method: 'POST', body: body(data) }),
  updateUser: (id: number, data: unknown) =>
    api<User>(`/users/${id}`, { method: 'PATCH', body: body(data) }),
  overview: () => api<Record<string, number>>('/stats/overview'),
  logs: (q = {}) => api<Page<Log>>(`/logs?${query(q)}`),
  turnover: (id: number, q = {}) => api<Stats>(`/shops/${id}/stats/turnover?${query(q)}`),
};
