-- Nullable metadata preserves existing orders without fabricating historical actors.
ALTER TABLE orders ADD COLUMN cancel_source TEXT CHECK(cancel_source IN ('CUSTOMER_CANCELLED','MERCHANT_REJECTED','MERCHANT_CANCELLED','DELIVERY_FAILED','PAYMENT_TIMEOUT','ACCEPT_TIMEOUT','PLATFORM_CANCELLED'));
ALTER TABLE orders ADD COLUMN cancel_actor_id INTEGER;
ALTER TABLE orders ADD COLUMN cancel_actor_role TEXT CHECK(cancel_actor_role IN ('CUSTOMER','MERCHANT','COURIER','ADMIN','SYSTEM'));
ALTER TABLE orders ADD COLUMN cancel_actor_name TEXT;
ALTER TABLE orders ADD COLUMN cancel_reason_code TEXT;
ALTER TABLE orders ADD COLUMN cancel_reason_label TEXT;
ALTER TABLE orders ADD COLUMN cancel_note TEXT;
