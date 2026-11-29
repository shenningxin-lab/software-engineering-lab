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
export const authApi = {
  login: (username: string, password: string) =>
    api<{ token: string; expiresAt: string; user: User }>('/auth/login', {
      method: 'POST',
      body: body({ username, password }),
    }),
  register: (data: unknown) => api<User>('/auth/register', { method: 'POST', body: body(data) }),
  me: () => api<User>('/me'),
  password: (data: unknown) => api<void>('/me/password', { method: 'PATCH', body: body(data) }),
};
