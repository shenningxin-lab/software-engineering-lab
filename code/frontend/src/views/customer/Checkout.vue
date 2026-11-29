<script setup lang="ts">
import { reactive, ref, watch, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { useCart } from '../../stores/cart';
import { useAuth } from '../../stores/auth';
import { orderApi } from '../../api/services';
import { ApiError, showError } from '../../api/client';
import type { Address, Quote } from '../../api/types';
import { money, date } from '../../utils/format';
import { ElMessage } from 'element-plus';
import EmptyState from '../../components/EmptyState.vue';
const router = useRouter(),
  cart = useCart(),
  auth = useAuth(),
  quote = ref<Quote>(),
  remark = ref(''),
  busy = ref(false),
  submitting = ref(false),
  key = ref('');
const pending = ref<unknown>();
const address = reactive<Address>({
  receiverName: '',
  receiverPhone: auth.user?.phone ?? '',
  detail: '',
});
onMounted(async () => {
  try {
    await cart.load();
    const saved = localStorage.getItem(`address:${auth.user?.id}`);
    if (saved) {
      const value = JSON.parse(saved);
      address.receiverName = value.receiverName ?? '';
      address.receiverPhone = value.receiverPhone ?? auth.user?.phone ?? '';
      address.detail = value.detail ?? '';
    }
  } catch (e) {
    showError(e);
  }
});
watch(
  [address, remark],
  () => {
    if (!pending.value) quote.value = undefined;
  },
  { deep: true },
);
async function preview() {
  busy.value = true;
  try {
    quote.value = await orderApi.quote({ ...address }, remark.value);
    key.value = crypto.randomUUID();
    localStorage.setItem(`address:${auth.user?.id}`, JSON.stringify(address));
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
async function submit() {
  if (!quote.value) return;
  submitting.value = true;
  if (!pending.value)
    pending.value = {
      address: { ...address },
      remark: remark.value,
      quoteToken: quote.value.quoteToken,
    };
  try {
    const result = await orderApi.create(pending.value, key.value);
    pending.value = undefined;
    await cart.load();
    ElMessage.success('订单已创建，请完成支付');
    await router.push({ path: '/customer/orders', query: { order: result.orderNo } });
  } catch (e) {
    showError(e);
    if (e instanceof ApiError && e.status >= 400 && e.status < 500) {
      pending.value = undefined;
      quote.value = undefined;
    }
  } finally {
    submitting.value = false;
  }
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>确认这一餐</h1>
      <p>填写收货信息，确认金额后再下单。</p>
    </div>
  </div>
  <section v-if="!cart.items.length" class="surface checkout-empty">
    <EmptyState text="还没选好这一餐？" description="先去逛逛，把喜欢的菜放进购物车。" /><RouterLink
      to="/customer/shops"
      class="primary-link"
      >去选好吃的</RouterLink
    >
  </section>
  <div v-else class="checkout-layout">
    <section class="surface">
      <h2>送到哪里</h2>
      <el-form novalidate label-position="top" :disabled="!!pending"
        ><div class="form-grid">
          <el-form-item label="收货人"
            ><el-input v-model="address.receiverName" placeholder="姓名" /></el-form-item
          ><el-form-item label="联系电话"
            ><el-input v-model="address.receiverPhone" type="tel"
          /></el-form-item>
        </div>
        <el-form-item label="详细地址"
          ><el-input v-model="address.detail" placeholder="校区、楼栋、门牌号"
        /></el-form-item>
        <p class="fine-print">请填写到楼栋、单元或门牌号，配送员会按详细地址送达。</p>
        <el-form-item label="给商家的备注"
          ><el-input
            v-model="remark"
            type="textarea"
            placeholder="例如：餐具需求"
            maxlength="200" /></el-form-item
      ></el-form>
    </section>
    <aside class="surface checkout-summary">
      <p class="receipt-kicker">吃了吗 · 这一餐的小票</p>
      <h2>菜品清单</h2>
      <div v-for="item in cart.items" :key="`${item.dishId}:${item.taste}`" class="summary-item">
        <div>
          {{ item.dishName }} × {{ item.quantity }}<small>{{ item.taste || '原味' }}</small>
        </div>
        <strong class="price">{{ money(item.subtotal) }}</strong>
      </div>
      <template v-if="quote"
        ><div class="amount-lines">
          <div>
            <span>商品合计</span><span class="price">{{ money(quote.itemsAmount) }}</span>
          </div>
          <div>
            <span>配送费</span><span class="price">{{ money(quote.deliveryFee) }}</span>
          </div>
          <div class="amount-total">
            <strong>应付金额</strong><strong class="price">{{ money(quote.amountDue) }}</strong>
          </div>
        </div>
        <p class="fine-print">
          已按当前价格核算，有效至 {{ date(quote.expiresAt) }}。库存以下单结果为准。
        </p>
        <el-button
          type="primary"
          class="full-width"
          size="large"
          :loading="submitting"
          @click="submit"
          >确认下单</el-button
        ></template
      ><el-button
        v-else
        type="primary"
        class="full-width"
        :disabled="!cart.items.length"
        :loading="busy"
        @click="preview"
        >核对金额</el-button
      >
      <p v-if="pending" class="fine-print">上次请求结果未知，可再次点击确认下单查询首次结果。</p>
    </aside>
  </div>
</template>
