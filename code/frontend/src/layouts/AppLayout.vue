<script setup lang="ts">
import BrandLogo from '../components/BrandLogo.vue';
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuth } from '../stores/auth';
import { labels } from '../utils/format';
import { authApi } from '../api/services';
import { showError } from '../api/client';
import { ElMessage } from 'element-plus';
import {
  LogOut,
  KeyRound,
  Menu,
  Store,
  ClipboardList,
  Truck,
  Package,
  Settings,
  ChartNoAxesCombined,
  Users,
  ScrollText,
  Wallet,
  ChefHat,
  ShoppingBag,
} from 'lucide-vue-next';
const auth = useAuth(),
  route = useRoute(),
  router = useRouter(),
  passwordOpen = ref(false),
  oldPassword = ref(''),
  newPassword = ref(''),
  saving = ref(false),
  mobileOpen = ref(false);
const navigation = computed(
  () =>
    ({
      CUSTOMER: [
        ['/customer/shops', '发现店铺'],
        ['/customer/orders', '我的订单'],
      ],
      MERCHANT: [
        ['/merchant/workbench', '接单工作台'],
        ['/merchant/dispatch', '配送派单'],
        ['/merchant/orders', '订单查询'],
        ['/merchant/dishes', '菜品与库存'],
        ['/merchant/settings', '店铺设置'],
        ['/merchant/statistics', '营业统计'],
      ],
      COURIER: [['/courier/tasks', '我的配送任务']],
      ADMIN: [
        ['/admin/orders', '全局订单'],
        ['/admin/refunds', '退款处理'],
        ['/admin/users', '账号管理'],
        ['/admin/logs', '操作日志'],
      ],
    })[auth.user?.role ?? 'CUSTOMER'],
);
function navIcon(path: string) {
  if (path.endsWith('/shops')) return Store;
  if (path.endsWith('/workbench')) return ChefHat;
  if (path.endsWith('/dispatch') || path.endsWith('/tasks')) return Truck;
  if (path.endsWith('/dishes')) return Package;
  if (path.endsWith('/settings')) return Settings;
  if (path.endsWith('/statistics')) return ChartNoAxesCombined;
  if (path.endsWith('/users')) return Users;
  if (path.endsWith('/logs')) return ScrollText;
  if (path.endsWith('/refunds')) return Wallet;
  return ClipboardList;
}
function logout() {
  auth.logout();
  void router.push('/login');
}
async function changePassword() {
  saving.value = true;
  try {
    await authApi.password({ oldPassword: oldPassword.value, newPassword: newPassword.value });
    passwordOpen.value = false;
    ElMessage.success('密码已修改，请重新登录');
    logout();
  } catch (e) {
    showError(e);
  } finally {
    saving.value = false;
  }
}
</script>
<template>
  <div v-if="!auth.user" class="auth-shell"><RouterView /></div>
  <div v-else class="app-shell" :class="auth.user.role.toLowerCase()">
    <header class="topbar">
      <RouterLink :to="navigation[0]?.[0] ?? '/'" class="brand"
        ><span class="brand-mark"><BrandLogo class="brand-logo" /></span
        ><span class="brand-name">吃了吗<small>校园点餐与配送</small></span></RouterLink
      >
      <div class="top-actions">
        <span class="role-label"><span class="role-dot"></span>{{ labels[auth.user.role] }}</span
        ><span class="username" :title="auth.user.username">{{ auth.user.username }}</span
        ><button class="icon-button" aria-label="修改密码" @click="passwordOpen = true">
          <KeyRound :size="18" /></button
        ><button class="icon-button" aria-label="退出登录" @click="logout">
          <LogOut :size="18" /></button
        ><button
          class="icon-button mobile-toggle"
          aria-label="打开导航"
          @click="mobileOpen = !mobileOpen"
        >
          <Menu />
        </button>
      </div>
    </header>
    <div class="workspace">
      <aside class="sidebar" :class="{ open: mobileOpen }">
        <p class="nav-heading">
          {{ auth.user.role === 'CUSTOMER' ? '好好吃饭，每天都算数' : '工作空间' }}
        </p>
        <nav>
          <RouterLink
            v-for="item in navigation"
            :key="item[0]"
            :to="item[0]!"
            :class="{
              'nav-current':
                item[0] === '/customer/shops' &&
                (route.path.startsWith('/customer/menu/') || route.path === '/customer/checkout'),
            }"
            @click="mobileOpen = false"
            ><component :is="navIcon(item[0]!)" :size="19" /><span>{{ item[1] }}</span></RouterLink
          >
        </nav>
        <div class="sidebar-note">
          <ShoppingBag :size="22" /><strong>校园里的这一餐</strong>
          <p>认真做饭，安心送达。</p>
          <span>南京大学 · 仙林校区</span>
        </div>
      </aside>
      <main class="main-content"><RouterView :key="route.path" /></main>
    </div>
    <el-dialog v-model="passwordOpen" title="修改密码" width="min(440px, 94vw)"
      ><el-form novalidate label-position="top" @submit.prevent="changePassword"
        ><el-form-item label="原密码"
          ><el-input v-model="oldPassword" type="password" show-password /></el-form-item
        ><el-form-item label="新密码（6～32 字符）"
          ><el-input
            v-model="newPassword"
            type="password"
            show-password
            maxlength="32" /></el-form-item
        ><el-button type="primary" native-type="submit" :loading="saving"
          >保存并重新登录</el-button
        ></el-form
      ></el-dialog
    >
  </div>
</template>
