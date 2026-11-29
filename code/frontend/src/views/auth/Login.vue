<script setup lang="ts">
import BrandLogo from '../../components/BrandLogo.vue';
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { useAuth } from '../../stores/auth';
import { home } from '../../router';
import { showError } from '../../api/client';
import { ChefHat, Truck } from 'lucide-vue-next';
const username = ref(''),
  password = ref(''),
  busy = ref(false),
  auth = useAuth(),
  router = useRouter();
async function login() {
  busy.value = true;
  try {
    const u = await auth.login(username.value, password.value);
    await router.push(home[u.role]);
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div class="login-page food-login">
    <aside class="login-food-scene" aria-label="吃了吗，校园里的这一餐">
      <div class="scene-content">
        <div class="scene-brand">
          <span class="scene-brand-stamp"><BrandLogo /></span><strong>吃了吗</strong>
        </div>
        <div class="scene-copy">
          <h1>下课了，<br />吃什么？</h1>
          <p>从食堂到宿舍，<br />照顾好今天这一餐。</p>
        </div>
        <div class="food-collage">
          <div class="food-photo-main">
            <img src="/dishes/crab-platter.png" alt="清蒸帝王蟹" fetchpriority="high" /><span
              >认真吃饭，今天也算数。</span
            >
          </div>
          <img
            class="food-photo-small food-photo-soup"
            src="/dishes/fo-tiao-qiang.png"
            alt="佛跳墙"
          />
          <img
            class="food-photo-small food-photo-congee"
            src="/dishes/century-egg-congee.png"
            alt="皮蛋瘦肉粥"
          />
        </div>
        <div class="scene-badges">
          <span><ChefHat :size="15" />现点现做</span><span><Truck :size="15" />骑手直达</span>
        </div>
      </div>
    </aside>
    <img class="login-side-photo" src="/dishes/garlic-abalone.png" alt="" aria-hidden="true" />
    <section class="login-form" aria-label="账号登录">
      <div class="form-inner">
        <div class="login-card-brand">
          <span><BrandLogo class="brand-logo" /></span>吃了吗
        </div>
        <h2>欢迎回来</h2>
        <p class="muted">顾客、商家、配送员与管理员统一登录</p>
        <el-form novalidate label-position="top" @submit.prevent="login"
          ><el-form-item label="用户名"
            ><el-input
              v-model="username"
              size="large"
              autocomplete="username"
              placeholder="请输入用户名" /></el-form-item
          ><el-form-item label="密码"
            ><el-input
              v-model="password"
              size="large"
              type="password"
              autocomplete="current-password"
              show-password
              placeholder="请输入密码" /></el-form-item
          ><el-button
            type="primary"
            size="large"
            native-type="submit"
            :loading="busy"
            class="full-width"
            >登录</el-button
          ></el-form
        >
        <p class="register-link">
          还没有顾客账号？<RouterLink to="/register">立即注册</RouterLink>
        </p>
        <p class="fine-print">商家和配送员账号由管理员创建。<br />登录后会进入对应的工作空间。</p>
        <p class="login-demo-note">课程演示 · 使用模拟支付</p>
      </div>
    </section>
  </div>
</template>
<style scoped src="../../styles/login.css"></style>
