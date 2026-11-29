import { createRouter, createWebHistory } from 'vue-router';
import { useAuth } from '../stores/auth';
import type { Role } from '../api/types';
export const home: Record<Role, string> = {
  CUSTOMER: '/customer/shops',
  MERCHANT: '/merchant/workbench',
  COURIER: '/courier/tasks',
  ADMIN: '/admin/orders',
};
const routes = [
  { path: '/login', component: () => import('../views/auth/Login.vue') },
  { path: '/register', component: () => import('../views/auth/Register.vue') },
  { path: '/', redirect: '/login' },
  {
    path: '/customer/shops',
    component: () => import('../views/customer/ShopList.vue'),
    meta: { role: 'CUSTOMER' },
  },
  {
    path: '/customer/menu/:id',
    component: () => import('../views/customer/Menu.vue'),
    meta: { role: 'CUSTOMER' },
  },
  {
    path: '/customer/checkout',
    component: () => import('../views/customer/Checkout.vue'),
    meta: { role: 'CUSTOMER' },
  },
  {
    path: '/customer/orders',
    component: () => import('../views/customer/Orders.vue'),
    meta: { role: 'CUSTOMER' },
  },
  {
    path: '/merchant/orders',
    component: () => import('../views/merchant/Orders.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/merchant/settings',
    component: () => import('../views/merchant/ShopSettings.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/merchant/dishes',
    component: () => import('../views/merchant/Dishes.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/merchant/workbench',
    component: () => import('../views/merchant/Workbench.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/merchant/dispatch',
    component: () => import('../views/merchant/Dispatch.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/merchant/statistics',
    component: () => import('../views/merchant/Statistics.vue'),
    meta: { role: 'MERCHANT' },
  },
  {
    path: '/courier/tasks',
    component: () => import('../views/courier/Tasks.vue'),
    meta: { role: 'COURIER' },
  },
  {
    path: '/admin/users',
    component: () => import('../views/admin/Users.vue'),
    meta: { role: 'ADMIN' },
  },
  {
    path: '/admin/orders',
    component: () => import('../views/admin/Orders.vue'),
    meta: { role: 'ADMIN' },
  },
  {
    path: '/admin/refunds',
    component: () => import('../views/admin/Refunds.vue'),
    meta: { role: 'ADMIN' },
  },
  {
    path: '/admin/logs',
    component: () => import('../views/admin/Logs.vue'),
    meta: { role: 'ADMIN' },
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
];
const router = createRouter({ history: createWebHistory(), routes });
let restored = false;
router.beforeEach(async (to) => {
  const auth = useAuth();
  if (!restored) {
    restored = true;
    await auth.restore();
  }
  if (to.meta.role && !auth.user) return '/login';
  if (to.meta.role && auth.user?.role !== to.meta.role) return home[auth.user!.role];
  if (to.path === '/login' && auth.user) return home[auth.user.role];
});
window.addEventListener('auth-expired', () => {
  useAuth().logout();
  void router.push('/login');
});
export default router;
