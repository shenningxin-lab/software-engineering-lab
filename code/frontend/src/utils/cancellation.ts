import type { Order, Role } from '../api/types';
export const cancellationSources: Record<string, string> = {
  CUSTOMER_CANCELLED: '顾客主动取消',
  MERCHANT_REJECTED: '商家拒单',
  MERCHANT_CANCELLED: '商家取消',
  DELIVERY_FAILED: '骑手配送失败',
  PAYMENT_TIMEOUT: '付款超时自动取消',
  ACCEPT_TIMEOUT: '商家接单超时自动取消',
  PLATFORM_CANCELLED: '平台取消',
};
const roleNames: Record<string, string> = {
  CUSTOMER: '顾客',
  MERCHANT: '商家',
  COURIER: '骑手',
  ADMIN: '平台管理员',
  SYSTEM: '系统',
};
export function cancellationSource(order: Order) {
  return cancellationSources[order.cancelSource ?? ''] ?? '历史取消记录（来源未记录）';
}
export function cancellationActor(order: Order) {
  const role = roleNames[order.cancelActorRole ?? ''] ?? '未记录';
  return order.cancelActorName && order.cancelActorRole !== 'SYSTEM'
    ? `${role}（${order.cancelActorName}）`
    : role;
}
export const reasonOptions: Record<Role, { code: string; label: string }[]> = {
  CUSTOMER: [
    { code: 'PLAN_CHANGED', label: '计划有变' },
    { code: 'WRONG_ADDRESS', label: '收货信息有误' },
    { code: 'REORDER', label: '重新下单' },
    { code: 'OTHER', label: '其他原因' },
  ],
  MERCHANT: [
    { code: 'OUT_OF_STOCK', label: '菜品售罄' },
    { code: 'EQUIPMENT_FAILURE', label: '设备故障' },
    { code: 'CANNOT_FULFILL', label: '无法履约' },
    { code: 'OTHER', label: '其他原因' },
  ],
  COURIER: [
    { code: 'UNREACHABLE_RECEIVER', label: '无法联系收货人' },
    { code: 'ADDRESS_INACCESSIBLE', label: '收货地址无法进入' },
    { code: 'FOOD_DAMAGED', label: '餐品损坏' },
    { code: 'DELIVERY_BREAKDOWN', label: '配送途中发生故障' },
    { code: 'OTHER', label: '其他原因' },
  ],
  ADMIN: [
    { code: 'CANNOT_FULFILL', label: '无法履约' },
    { code: 'OTHER', label: '其他原因' },
  ],
};
