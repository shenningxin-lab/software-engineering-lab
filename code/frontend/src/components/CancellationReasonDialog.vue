<script setup lang="ts">
import { ref, computed, onBeforeUnmount } from 'vue';
import type { Role } from '../api/types';
import { reasonOptions } from '../utils/cancellation';
const visible = ref(false),
  role = ref<Role>('CUSTOMER'),
  reasonCode = ref(''),
  note = ref(''),
  error = ref('');
const options = computed(() => reasonOptions[role.value]);
type Answer = { reasonCode: string; note: string } | undefined;
let resolve: ((value: Answer) => void) | undefined;
function finish(answer?: Answer) {
  const done = resolve;
  resolve = undefined;
  visible.value = false;
  done?.(answer);
}
function open(actorRole: Role): Promise<Answer> {
  finish();
  role.value = actorRole;
  reasonCode.value = '';
  note.value = '';
  error.value = '';
  visible.value = true;
  return new Promise((done) => {
    resolve = done;
  });
}
function submit() {
  if (!reasonCode.value) {
    error.value = '请选择原因';
    return;
  }
  if (reasonCode.value === 'OTHER' && !note.value.trim()) {
    error.value = '选择其他原因时请填写补充说明';
    return;
  }
  finish({ reasonCode: reasonCode.value, note: note.value.trim() });
}
onBeforeUnmount(() => finish());
defineExpose({ open });
</script>
<template>
  <el-dialog
    v-model="visible"
    :title="role === 'COURIER' ? '报告配送失败' : '取消订单'"
    width="min(480px,94vw)"
    @close="finish()"
  >
    <p v-if="role === 'COURIER'" class="refund-note">确认后订单立即取消，并自动发起全额退款。</p>
    <el-form label-position="top" @submit.prevent="submit">
      <el-form-item label="选择原因" required>
        <el-select
          v-model="reasonCode"
          aria-label="选择原因"
          placeholder="请选择原因"
          class="full-width"
        >
          <el-option
            v-for="option in options"
            :key="option.code"
            :label="option.label"
            :value="option.code"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="补充说明" :required="reasonCode === 'OTHER'">
        <el-input
          v-model="note"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          aria-label="补充说明"
          placeholder="选择其他原因时必填，最多500字"
        />
      </el-form-item>
      <p v-if="error" role="alert" class="cancellation-error">{{ error }}</p>
    </el-form>
    <template #footer>
      <el-button @click="finish()">{{ role === 'COURIER' ? '继续配送' : '保留订单' }}</el-button>
      <el-button type="danger" @click="submit">{{
        role === 'COURIER' ? '确认报告' : '确认取消'
      }}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.cancellation-error {
  color: var(--el-color-danger);
}
</style>
