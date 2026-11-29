<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { adminApi } from '../../api/services';
import type { User } from '../../api/types';
import { showError } from '../../api/client';
import { labels } from '../../utils/format';
import { ElMessage, ElMessageBox } from 'element-plus';
import StatusBadge from '../../components/StatusBadge.vue';
import FilterTabs from '../../components/FilterTabs.vue';
const users = ref<User[]>([]),
  total = ref(0),
  page = ref(1),
  keyword = ref(''),
  role = ref(''),
  dialog = ref(false),
  busy = ref(false),
  form = reactive({ username: '', password: '', phone: '', role: 'MERCHANT', shopName: '' });
const roles = [
  { value: '', label: '全部' },
  ...['CUSTOMER', 'MERCHANT', 'COURIER', 'ADMIN'].map((value) => ({
    value,
    label: labels[value]!,
  })),
];
let loadVersion = 0;
async function load() {
  const version = ++loadVersion;
  try {
    const r = await adminApi.users({
      keyword: keyword.value,
      role: role.value,
      limit: 20,
      offset: (page.value - 1) * 20,
    });
    if (version !== loadVersion) return;
    users.value = r.items;
    total.value = r.total;
  } catch (e) {
    if (version === loadVersion) showError(e);
  }
}
function selectRole(value: string) {
  role.value = value;
  page.value = 1;
  void load();
}
onMounted(load);
async function create() {
  busy.value = true;
  try {
    await adminApi.createUser({
      ...form,
      shopName: form.role === 'MERCHANT' ? form.shopName : undefined,
    });
    dialog.value = false;
    Object.assign(form, { username: '', password: '', phone: '', role: 'MERCHANT', shopName: '' });
    ElMessage.success('账号已创建');
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
async function update(u: User, password = false) {
  try {
    let data: unknown;
    if (password) {
      let result;
      try {
        result = await ElMessageBox.prompt('请输入 6～32 字符的新密码', '重置密码', {
          inputType: 'password',
          inputValidator: (v) => (!!v && v.length >= 6 && v.length <= 32) || '密码须为 6～32 字符',
        });
      } catch {
        return;
      }
      data = { password: result.value };
    } else {
      try {
        await ElMessageBox.confirm(
          `确认${u.status === 'ENABLED' ? '停用' : '启用'}账号 ${u.username}？`,
          '账号状态',
          { confirmButtonText: '确认', cancelButtonText: '返回' },
        );
      } catch {
        return;
      }
      data = { status: u.status === 'ENABLED' ? 'DISABLED' : 'ENABLED' };
    }
    await adminApi.updateUser(u.id, data);
    ElMessage.success('账号已更新');
    await load();
  } catch (e) {
    showError(e);
  }
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>账号管理</h1>
      <p>管理角色与访问权限，密码重置后旧令牌立即失效。</p>
    </div>
    <el-button type="primary" @click="dialog = true">创建账号</el-button>
  </div>
  <section class="filter-panel">
    <form
      class="toolbar filter-search"
      @submit.prevent="
        page = 1;
        load();
      "
    >
      <el-input v-model="keyword" placeholder="用户名或电话" aria-label="用户名或电话" clearable />
      <el-button type="primary" native-type="submit">查询</el-button>
    </form>
    <FilterTabs
      :model-value="role"
      :options="roles"
      label="角色筛选"
      @update:model-value="selectRole"
    />
  </section>
  <section class="surface table-surface">
    <el-table :data="users"
      ><el-table-column label="用户名" min-width="190"
        ><template #default="{ row }"
          ><div class="account-identity">
            <span :class="['account-avatar', row.role.toLowerCase()]">{{
              row.username.slice(0, 1).toUpperCase()
            }}</span><strong>{{ row.username }}</strong>
          </div></template
        ></el-table-column
      ><el-table-column label="角色" width="100"
        ><template #default="{ row }"
          ><span :class="['role-tag', row.role.toLowerCase()]">{{
            labels[row.role]
          }}</span></template
        ></el-table-column
      ><el-table-column prop="phone" label="电话" min-width="140" /><el-table-column
        label="状态"
        width="110"
        ><template #default="{ row }"
          ><StatusBadge :status="row.status" /></template></el-table-column
      ><el-table-column label="操作" min-width="180"
        ><template #default="{ row }"
          ><el-button
            link
            :type="row.status === 'ENABLED' ? 'danger' : 'primary'"
            @click="update(row)"
            >{{ row.status === 'ENABLED' ? '停用' : '启用' }}</el-button
          ><el-button link type="primary" @click="update(row, true)">重置密码</el-button></template
        ></el-table-column
      ></el-table
    ><el-pagination
      v-if="total > 20"
      v-model:current-page="page"
      :page-size="20"
      :total="total"
      layout="total,prev,pager,next"
      @current-change="load"
    />
  </section>
  <el-dialog v-model="dialog" title="创建账号" width="min(480px,94vw)"
    ><el-form novalidate label-position="top" @submit.prevent="create"
      ><div class="form-section-heading">
        <span>01</span>
        <h2>登录信息</h2>
      </div>
      <el-form-item label="用户名"><el-input v-model="form.username" /></el-form-item
      ><el-form-item label="初始密码"
        ><el-input v-model="form.password" type="password" show-password /></el-form-item
      ><el-form-item label="电话"><el-input v-model="form.phone" /></el-form-item>
      <div class="form-section-heading">
        <span>02</span>
        <h2>角色与工作空间</h2>
      </div>
      <el-form-item label="角色"
        ><el-select v-model="form.role"
          ><el-option
            v-for="r in ['MERCHANT', 'COURIER', 'ADMIN']"
            :key="r"
            :label="labels[r]"
            :value="r" /></el-select></el-form-item
      ><el-form-item v-if="form.role === 'MERCHANT'" label="店铺名称"
        ><el-input v-model="form.shopName" /></el-form-item
      ><el-button type="primary" native-type="submit" :loading="busy">创建账号</el-button></el-form
    ></el-dialog
  >
</template>
