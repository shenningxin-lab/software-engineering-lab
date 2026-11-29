<script setup lang="ts">
import type { Order } from '../api/types';
import { money, date, labels } from '../utils/format';
import StatusBadge from './StatusBadge.vue';
import OrderProgress from './OrderProgress.vue';
import { cancellationSource, cancellationActor } from '../utils/cancellation';
const props = defineProps<{ order: Order; showOrderNo?: boolean }>();
</script>
<template>
  <div class="order-detail">
    <div class="row-between">
      <h2>{{ order.shopName }}</h2>
      <StatusBadge :status="order.status" />
    </div>
    <p v-if="props.showOrderNo !== false" class="order-number">{{ order.orderNo }}</p>
    <OrderProgress
      v-if="props.showOrderNo === false && order.status !== 'CANCELLED'"
      :order="order"
    />
    <div class="detail-items">
      <div v-for="(item, i) in order.items" :key="i" class="summary-item">
        <span
          >{{ item.dishName }}<small>{{ item.taste || '原味' }} × {{ item.quantity }}</small></span
        ><strong class="price">{{ money(item.subtotal) }}</strong>
      </div>
    </div>
    <div class="amount-lines">
      <div>
        <span>商品合计</span><span class="price">{{ money(order.itemsAmount) }}</span>
      </div>
      <div>
        <span>配送费</span><span class="price">{{ money(order.deliveryFee) }}</span>
      </div>
      <div class="amount-total">
        <strong>应付金额</strong><strong class="price">{{ money(order.amountDue) }}</strong>
      </div>
    </div>
    <dl class="details-list">
      <dt>收货人</dt>
      <dd>{{ order.address.receiverName }} {{ order.address.receiverPhone }}</dd>
      <dt>送达地址</dt>
      <dd>{{ order.address.detail }}</dd>
      <dt>下单时间</dt>
      <dd>{{ date(order.createTime) }}</dd>
      <dt v-if="order.payTime">支付时间</dt>
      <dd v-if="order.payTime">{{ date(order.payTime) }}</dd>
      <dt v-if="order.finishTime">完成时间</dt>
      <dd v-if="order.finishTime">{{ date(order.finishTime) }}</dd>
      <dt v-if="order.remark">备注</dt>
      <dd v-if="order.remark">{{ order.remark }}</dd>
    </dl>
    <section v-if="order.status === 'CANCELLED'" class="cancellation-detail" aria-label="取消信息">
      <h3>{{ cancellationSource(order) }}</h3>
      <dl class="details-list">
        <dt>操作人</dt>
        <dd>{{ cancellationActor(order) }}</dd>
        <dt>取消时间</dt>
        <dd>{{ date(order.cancelTime) }}</dd>
        <dt>取消原因</dt>
        <dd>
          {{
            order.cancelReasonLabel && order.cancelReasonCode !== 'LEGACY'
              ? order.cancelReasonLabel
              : order.cancelReason || '未记录'
          }}
        </dd>
        <template v-if="order.cancelNote && order.cancelReasonCode !== 'LEGACY'"
          ><dt>补充说明</dt>
          <dd>{{ order.cancelNote }}</dd></template
        >
      </dl>
    </section>
    <div v-if="order.refundStatus !== 'NONE'" class="refund-note">
      <strong>{{ labels[order.refundStatus] }}</strong>
      <p v-if="order.refundStatus === 'SUCCESS'">
        已退 <span class="price price-refund">{{ money(order.refundAmount) }}</span> ·
        {{ date(order.refundTime) }}
      </p>
      <p v-else-if="order.refundStatus === 'PENDING'">退款正在处理，稍后刷新可查看结果。</p>
      <p v-else>退款失败，平台管理员可发起重试。</p>
      <small v-if="order.refundReason">{{ order.refundReason }}</small>
    </div>
  </div>
</template>
