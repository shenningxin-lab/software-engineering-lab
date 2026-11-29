<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { useAuth } from '../../stores/auth';
import { shopApi } from '../../api/services';
import { showError } from '../../api/client';
import { ElMessage } from 'element-plus';
import { MapPin, Phone } from 'lucide-vue-next';
const auth = useAuth(),
  form = reactive({
    name: '',
    address: '',
    phone: '',
    longitude: 118.1,
    latitude: 24.44,
    deliveryRangeKm: 3,
    status: 'CLOSED',
  }),
  loading = ref(false),
  cover = ref<string | null>(null),
  loaded = ref(false);
onMounted(async () => {
  try {
    const shop = await shopApi.get(auth.user!.shopId!);
    cover.value = shop.coverImageUrl ?? null;
    loaded.value = true;
    Object.assign(form, {
      ...shop,
      longitude: shop.longitude ?? 118.1,
      latitude: shop.latitude ?? 24.44,
      deliveryRangeKm: shop.deliveryRangeKm ?? 3,
      address: shop.address ?? '',
      phone: shop.phone ?? '',
    });
  } catch (e) {
    showError(e);
  }
});
async function save() {
  loading.value = true;
  try {
    const { name, address, phone, longitude, latitude, deliveryRangeKm, status } = form;
    await shopApi.update(auth.user!.shopId!, {
      name,
      address,
      phone,
      longitude,
      latitude,
      deliveryRangeKm,
      status,
    });
    ElMessage.success('店铺设置已保存');
  } catch (e) {
    showError(e);
  } finally {
    loading.value = false;
  }
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>店铺设置</h1>
      <p>把店铺信息准备好，迎接下一位饥肠辘辘的同学。</p>
    </div>
  </div>
  <div class="settings-layout">
    <section class="surface settings-form">
      <el-form novalidate label-position="top" @submit.prevent="save" :disabled="!loaded"
        ><div class="form-section-heading">
          <span>01</span>
          <div>
            <h2>店铺名片</h2>
            <p>这些信息会展示给顾客和配送员</p>
          </div>
        </div>
        <el-form-item label="店铺名称"><el-input v-model="form.name" /></el-form-item
        ><el-form-item label="取餐地址"><el-input v-model="form.address" /></el-form-item
        ><el-form-item label="联系电话"><el-input v-model="form.phone" /></el-form-item>
        <details class="settings-advanced">
          <summary>配送参数</summary>
          <p class="fine-print">课程演示使用文字地址，当前不按距离限制顾客下单。</p>
          <div class="form-grid">
            <el-form-item label="店铺经度"
              ><el-input-number
                v-model="form.longitude"
                :precision="6"
                :min="-180"
                :max="180" /></el-form-item
            ><el-form-item label="店铺纬度"
              ><el-input-number v-model="form.latitude" :precision="6" :min="-90" :max="90"
            /></el-form-item>
          </div>
          <el-form-item label="配送半径（公里）"
            ><el-input-number v-model="form.deliveryRangeKm" :min="0.1" :max="100" :precision="1"
          /></el-form-item>
        </details>
        <div class="form-section-heading">
          <span>02</span>
          <div>
            <h2>今天开门吗？</h2>
            <p>保存后更新顾客可下单的状态</p>
          </div>
        </div>
        <el-form-item label="营业状态"
          ><el-radio-group v-model="form.status"
            ><el-radio-button value="OPEN">营业中</el-radio-button
            ><el-radio-button value="CLOSED">休息中</el-radio-button></el-radio-group
          ></el-form-item
        ><el-button type="primary" native-type="submit" :loading="loading"
          >保存店铺设置</el-button
        ></el-form
      >
    </section>
    <aside class="surface settings-preview">
      <div class="settings-preview-head">顾客看到的店铺预览</div>
      <div class="preview-cover">
        <img :src="cover || '/images/shop-placeholder.png'" alt="店铺封面" @error="cover = null" />
      </div>
      <div class="preview-body">
        <span :class="['status', form.status === 'OPEN' ? 'completed' : 'cancelled']">{{
          form.status === 'OPEN' ? '厨房开火中' : '休息中'
        }}</span>
        <h2>{{ form.name || '你的店铺名称' }}</h2>
        <p><MapPin :size="16" />{{ form.address || '完善取餐地址，让骑手更快找到你' }}</p>
        <p><Phone :size="16" />{{ form.phone || '联系电话待填写' }}</p>
        <small>预览随输入更新，保存后正式生效</small>
      </div>
    </aside>
  </div>
</template>
