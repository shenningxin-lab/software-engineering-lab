<script setup lang="ts">
import { ref, reactive } from 'vue';
import { useRouter } from 'vue-router';
import { authApi } from '../../api/services';
import { showError } from '../../api/client';
import { ElMessage } from 'element-plus';
import BrandLogo from '../../components/BrandLogo.vue';
const form = reactive({ username: '', password: '', phone: '' }),
  busy = ref(false),
  router = useRouter();
async function save() {
  busy.value = true;
  try {
    await authApi.register(form);
    ElMessage.success('注册成功，请登录');
    await router.push('/login');
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div class="register-page food-register">
    <div class="register-scene" aria-hidden="true">
      <div class="register-scene-brand">
        <span><BrandLogo /></span><strong>吃了吗</strong>
      </div>
      <p class="register-scene-title">给今天的好胃口，<br />留个位置。</p>
      <p class="register-scene-copy">从食堂到宿舍，照顾好今天这一餐。</p>
      <img class="register-main-photo" src="/dishes/crab-platter.png" alt="" />
    </div>
    <img class="register-side-photo" src="/dishes/garlic-abalone.png" alt="" aria-hidden="true" />
    <div class="surface register-card">
      <RouterLink to="/login">返回登录</RouterLink>
      <div class="register-card-brand">
        <span><BrandLogo /></span>吃了吗
      </div>
      <h1>注册顾客账号</h1>
      <p class="muted">准备好，选一份今天想吃的。</p>
      <el-form novalidate label-position="top" @submit.prevent="save"
        ><el-form-item label="用户名（4～32 字符）"
          ><el-input v-model="form.username" maxlength="32" autocomplete="username" /></el-form-item
        ><el-form-item label="密码（6～32 字符）"
          ><el-input
            v-model="form.password"
            type="password"
            show-password
            autocomplete="new-password"
            maxlength="32" /></el-form-item
        ><el-form-item label="联系电话"><el-input v-model="form.phone" type="tel" /></el-form-item
        ><el-button type="primary" native-type="submit" :loading="busy" class="full-width"
          >创建账号</el-button
        ></el-form
      >
    </div>
  </div>
</template>
<style scoped src="../../styles/register.css"></style>
