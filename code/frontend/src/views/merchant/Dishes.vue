<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { useAuth } from '../../stores/auth';
import { shopApi } from '../../api/services';
import { showError } from '../../api/client';
import type { Dish } from '../../api/types';
import { money } from '../../utils/format';
import { ElMessage } from 'element-plus';
import DishArt from '../../components/DishArt.vue';
const shop = useAuth().user!.shopId!,
  dishes = ref<Dish[]>([]),
  total = ref(0),
  page = ref(1),
  keyword = ref(''),
  dialog = ref(false),
  editing = ref<Dish>(),
  busy = ref(false),
  loading = ref(false),
  adjustOpen = ref(false),
  adjustDish = ref<Dish>(),
  delta = ref(0),
  adjustKey = ref('');
const dishForm = ref({ name: '', category: '', price: 18, stock: 100, tastes: '', imageUrl: '' });
async function load() {
  loading.value = true;
  try {
    const r = await shopApi.dishes(shop, {
      limit: 20,
      offset: (page.value - 1) * 20,
      keyword: keyword.value,
    });
    dishes.value = r.items;
    total.value = r.total;
  } catch (e) {
    showError(e);
  } finally {
    loading.value = false;
  }
}
onMounted(load);
function setImageUrl(value: string) {
  dishForm.value.imageUrl = value;
}
function edit(d?: Dish) {
  editing.value = d;
  Object.assign(
    dishForm.value,
    d
      ? { ...d, tastes: d.tastes.join('，'), imageUrl: d.imageUrl ?? '' }
      : {
          name: '',
          category: '招牌饭',
          price: 18,
          stock: 100,
          tastes: '微辣，中辣，不辣',
          imageUrl: '',
        },
  );
  dialog.value = true;
}
async function save() {
  busy.value = true;
  try {
    const data = {
      name: dishForm.value.name,
      category: dishForm.value.category,
      price: dishForm.value.price,
      tastes: dishForm.value.tastes
        .split(/[,，]/)
        .map((s) => s.trim())
        .filter(Boolean),
      imageUrl: dishForm.value.imageUrl || null,
    };
    if (editing.value) await shopApi.updateDish(shop, editing.value.id, data);
    else await shopApi.createDish(shop, { ...data, stock: dishForm.value.stock });
    dialog.value = false;
    ElMessage.success('菜品已保存');
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
async function toggle(d: Dish) {
  try {
    await shopApi.updateDish(shop, d.id, { onSale: !d.onSale });
    await load();
  } catch (e) {
    showError(e);
  }
}
function resetAdjustmentKey() {
  adjustKey.value = crypto.randomUUID();
}
function adjust(d: Dish) {
  adjustDish.value = d;
  delta.value = 0;
  adjustKey.value = crypto.randomUUID();
  adjustOpen.value = true;
}
async function stock() {
  if (!adjustDish.value) return;
  busy.value = true;
  try {
    await shopApi.updateDish(
      shop,
      adjustDish.value.id,
      { stockDelta: delta.value },
      adjustKey.value,
    );
    adjustOpen.value = false;
    ElMessage.success('库存已调整');
    await load();
  } catch (e) {
    showError(e);
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div class="page-heading">
    <div>
      <h1>菜品与库存</h1>
      <p>管理口味、价格和可售数量，改价只影响新订单。</p>
    </div>
    <el-button type="primary" @click="edit()">新增菜品</el-button>
  </div>
  <form
    class="toolbar"
    @submit.prevent="
      page = 1;
      load();
    "
  >
    <el-input v-model="keyword" placeholder="搜索菜品" clearable />
    <el-button native-type="submit">搜索</el-button>
  </form>
  <section class="surface table-surface" v-loading="loading">
    <el-table :data="dishes">
      <el-table-column label="菜品" min-width="220">
        <template #default="{ row }"
          ><div class="dish-name-cell">
            <DishArt :name="row.name" :image="row.imageUrl" /><strong>{{ row.name }}</strong>
          </div></template
        >
      </el-table-column>
      <el-table-column prop="category" label="分类" width="110" />
      <el-table-column label="价格" width="100" align="right">
        <template #default="{ row }"
          ><span class="price">{{ money(row.price) }}</span></template
        >
      </el-table-column>
      <el-table-column prop="stock" label="库存" width="90" align="right" />
      <el-table-column label="口味" min-width="140">
        <template #default="{ row }">{{ row.tastes.join(' / ') || '无口味' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <span :class="['status', row.onSale ? 'completed' : 'cancelled']">{{
            row.onSale ? '起售' : '停售'
          }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" min-width="230">
        <template #default="{ row }">
          <el-button link type="primary" @click="edit(row)">编辑</el-button>
          <el-button link type="primary" @click="adjust(row)">调整库存</el-button>
          <el-button link @click="toggle(row)">{{ row.onSale ? '停售' : '起售' }}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      v-if="total > 20"
      v-model:current-page="page"
      :page-size="20"
      :total="total"
      layout="prev,pager,next"
      @current-change="load"
    />
  </section>
  <el-dialog v-model="dialog" :title="editing ? '编辑菜品' : '新增菜品'" width="min(520px,94vw)">
    <el-form novalidate label-position="top" @submit.prevent="save">
      <el-form-item label="菜品名称">
        <el-input v-model="dishForm.name" />
      </el-form-item>
      <div class="form-grid">
        <el-form-item label="分类">
          <el-input v-model="dishForm.category" />
        </el-form-item>
        <el-form-item label="价格（元）">
          <el-input-number v-model="dishForm.price" :min="0.01" :step="0.01" :precision="2" />
        </el-form-item>
      </div>
      <el-form-item v-if="!editing" label="初始库存">
        <el-input-number v-model="dishForm.stock" :min="0" :max="1000000" />
      </el-form-item>
      <el-form-item label="口味（用逗号分隔，留空表示无口味）">
        <el-input v-model="dishForm.tastes" />
      </el-form-item>
      <el-form-item label="图片地址（可选）">
        <el-input
          :model-value="dishForm.imageUrl"
          @update:model-value="setImageUrl"
          placeholder="https://..."
        />
        <DishArt
          class="dish-edit-preview"
          :image="dishForm.imageUrl"
          :name="dishForm.name || '菜品预览'"
        />
      </el-form-item>
      <el-button type="primary" native-type="submit" :loading="busy">保存菜品</el-button>
    </el-form>
  </el-dialog>
  <el-dialog v-model="adjustOpen" title="调整库存" width="min(420px,94vw)">
    <p>{{ adjustDish?.name }} · 当前库存 {{ adjustDish?.stock }}</p>
    <el-form novalidate label-position="top">
      <el-form-item label="调整数量（正数补货，负数减少）">
        <el-input-number
          v-model="delta"
          :min="-1000000"
          :max="1000000"
          @change="resetAdjustmentKey"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="busy" @click="stock">确认调整</el-button>
    </template>
  </el-dialog>
</template>
