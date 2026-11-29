import type { components } from './generated/schema';
export type Role = components['schemas']['Role'];
export type User = components['schemas']['User'];
export type Shop = components['schemas']['Shop'];
export type Dish = components['schemas']['Dish'];
export type CartItem = components['schemas']['CartItem'];
export type OrderStatus = components['schemas']['OrderStatus'];
export type Address = components['schemas']['Address'];
export type OrderItem = components['schemas']['OrderItem'];
export type Order = components['schemas']['Order'];
export type OrderSummary = components['schemas']['OrderSummary'];
export type Task = components['schemas']['Task'];
export type Quote = components['schemas']['Quote'];
export type Log = components['schemas']['Log'];
export type Stats = components['schemas']['Stats'];
export interface Page<T> {
  items: T[];
  total: number;
  limit: number;
  offset: number;
}
