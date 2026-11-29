export const money = (v: number) =>
  new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' }).format(v);
export const date = (v: string | null) =>
  v ? new Date(v).toLocaleString('zh-CN', { hour12: false }) : '—';
export const labels: Record<string, string> = {
  PENDING_PAYMENT: '待付款',
  PENDING_ACCEPT: '待接单',
  COOKING: '制作中',
  PENDING_DELIVERY: '待配送',
  DELIVERING: '配送中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  ASSIGNED: '待取餐',
  FAILED: '失败',
  NONE: '无退款',
  PENDING: '退款中',
  SUCCESS: '退款成功',
  CUSTOMER: '顾客',
  MERCHANT: '商家',
  COURIER: '配送员',
  ADMIN: '管理员',
  SYSTEM: '系统',
  ENABLED: '已启用',
  DISABLED: '已停用',
};
