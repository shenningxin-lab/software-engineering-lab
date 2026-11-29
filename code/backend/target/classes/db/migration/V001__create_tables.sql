CREATE TABLE users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    username      TEXT    NOT NULL UNIQUE,
    password_hash TEXT    NOT NULL,   -- PBKDF2-HMAC-SHA256(≥100000迭代) 或 bcrypt；禁止单次 SHA-256
    salt          TEXT    NOT NULL,   -- PBKDF2 盐；bcrypt 内嵌盐时存空串
    phone         TEXT    NOT NULL,
    role          TEXT    NOT NULL
                  CHECK (role IN ('CUSTOMER','MERCHANT','COURIER','ADMIN')),
    status        TEXT    NOT NULL DEFAULT 'ENABLED'
                  CHECK (status IN ('ENABLED','DISABLED')),
    token_version INTEGER NOT NULL DEFAULT 0,
    create_time   INTEGER NOT NULL
);

CREATE TABLE shops (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    merchant_id       INTEGER NOT NULL UNIQUE REFERENCES users(id),
    name              TEXT    NOT NULL,
    address           TEXT,
    phone             TEXT,
    status            TEXT    NOT NULL DEFAULT 'CLOSED'
                      CHECK (status IN ('OPEN','CLOSED')),
    longitude         REAL,
    latitude          REAL,
    delivery_range_km REAL,
    create_time       INTEGER NOT NULL
);

CREATE TABLE dishes (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    shop_id     INTEGER NOT NULL REFERENCES shops(id),
    category    TEXT    NOT NULL,
    name        TEXT    NOT NULL,
    price_cents INTEGER NOT NULL CHECK (price_cents > 0),
    stock       INTEGER NOT NULL DEFAULT 0 CHECK (stock >= 0),
    tastes_json TEXT    NOT NULL DEFAULT '[]',
    on_sale     INTEGER NOT NULL DEFAULT 1 CHECK (on_sale IN (0,1)),
    image_url   TEXT,
    create_time INTEGER NOT NULL,
    update_time INTEGER NOT NULL,
    UNIQUE (id, shop_id)                -- 供 cart_items 复合外键引用
);

CREATE TABLE cart_items (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    customer_id INTEGER NOT NULL REFERENCES users(id),
    shop_id     INTEGER NOT NULL,                        -- 冗余：与菜品店铺一致性由复合外键保证
    dish_id     INTEGER NOT NULL,
    taste       TEXT    NOT NULL DEFAULT '',
    quantity    INTEGER NOT NULL CHECK (quantity > 0),
    create_time INTEGER NOT NULL,
    update_time INTEGER NOT NULL,
    UNIQUE (customer_id, dish_id, taste),
    FOREIGN KEY (dish_id, shop_id) REFERENCES dishes(id, shop_id)   -- 菜品必属该店
);

CREATE TABLE orders (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    order_no            TEXT    NOT NULL UNIQUE,
    customer_id         INTEGER NOT NULL REFERENCES users(id),
    shop_id             INTEGER NOT NULL REFERENCES shops(id),
    status              TEXT    NOT NULL DEFAULT 'PENDING_PAYMENT'
                        CHECK (status IN ('PENDING_PAYMENT','PENDING_ACCEPT','COOKING',
                                          'PENDING_DELIVERY','DELIVERING','COMPLETED','CANCELLED')),
    -- 金额（分），非负
    items_amount_cents  INTEGER NOT NULL CHECK (items_amount_cents >= 0),
    delivery_fee_cents  INTEGER NOT NULL DEFAULT 0 CHECK (delivery_fee_cents >= 0),
    amount_due_cents    INTEGER NOT NULL CHECK (amount_due_cents >= 0),
    -- 收货地址快照
    receiver_name       TEXT    NOT NULL,
    receiver_phone      TEXT    NOT NULL,
    address_detail      TEXT    NOT NULL,
    address_longitude   REAL    NOT NULL,
    address_latitude    REAL    NOT NULL,
    remark              TEXT,
    -- 退款字段（全额退款，与订单 1-1）
    refund_status       TEXT    NOT NULL DEFAULT 'NONE'
                        CHECK (refund_status IN ('NONE','PENDING','SUCCESS','FAILED')),
    refund_amount_cents INTEGER NOT NULL DEFAULT 0 CHECK (refund_amount_cents >= 0),
                        -- 仅 SUCCESS 时 = amount_due_cents，其余为 0
    refund_retry_count  INTEGER NOT NULL DEFAULT 0 CHECK (refund_retry_count BETWEEN 0 AND 3),
    refund_time         INTEGER,
    refund_reason       TEXT,
    -- 时间戳
    create_time         INTEGER NOT NULL,
    pay_time            INTEGER,
    finish_time         INTEGER,
    cancel_reason       TEXT,
    cancel_time         INTEGER,
    -- 表级约束：应付金额 = 商品 + 配送
    CHECK (amount_due_cents = items_amount_cents + delivery_fee_cents),
    -- 表级约束：退款金额与状态关系（SUCCESS=应付；其余=0）
    CHECK (
        (refund_status = 'SUCCESS' AND refund_amount_cents = amount_due_cents)
        OR
        (refund_status IN ('NONE','PENDING','FAILED') AND refund_amount_cents = 0)
    ),
    -- 表级约束：退款时间与状态关系（SUCCESS 非空；其余为空）
    CHECK (
        (refund_status = 'SUCCESS' AND refund_time IS NOT NULL)
        OR
        (refund_status IN ('NONE','PENDING','FAILED') AND refund_time IS NULL)
    ),
    UNIQUE (id, shop_id)                -- 供 order_items / stock_movements 复合外键引用
);

CREATE TABLE order_items (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id         INTEGER NOT NULL,
    shop_id          INTEGER NOT NULL,                  -- 冗余：与订单/菜品店铺一致
    dish_id          INTEGER NOT NULL,
    dish_name        TEXT    NOT NULL,
    taste            TEXT    NOT NULL DEFAULT '',
    unit_price_cents INTEGER NOT NULL CHECK (unit_price_cents > 0),
    quantity         INTEGER NOT NULL CHECK (quantity > 0),
    subtotal_cents   INTEGER NOT NULL CHECK (subtotal_cents >= 0),
    CHECK (subtotal_cents = unit_price_cents * quantity),
    -- 复合外键：明细 shop 与订单 shop、菜品 shop 一致（菜品必属订单店铺）
    FOREIGN KEY (order_id, shop_id) REFERENCES orders(id, shop_id),
    FOREIGN KEY (dish_id, shop_id)  REFERENCES dishes(id, shop_id)
);

CREATE TABLE delivery_tasks (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id     INTEGER NOT NULL UNIQUE REFERENCES orders(id),
    courier_id   INTEGER NOT NULL REFERENCES users(id),
    status       TEXT    NOT NULL DEFAULT 'ASSIGNED'
                 CHECK (status IN ('ASSIGNED','DELIVERING','COMPLETED','FAILED')),
    assign_time  INTEGER NOT NULL,
    pickup_time  INTEGER,
    deliver_time INTEGER,
    fail_reason  TEXT
);

CREATE TABLE stock_movements (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id        INTEGER,                               -- 订单类流水必填；STOCK_ADJUST 为 NULL
    shop_id         INTEGER NOT NULL,                      -- 冗余：与菜品店铺一致
    dish_id         INTEGER NOT NULL,
    quantity        INTEGER NOT NULL,                     -- 库存变动量：负=扣减，正=恢复/入库，0=仅记录(损耗)
    operation_type  TEXT    NOT NULL
                    CHECK (operation_type IN ('ORDER_DEDUCT','ORDER_RESTORE','ORDER_LOSS','STOCK_ADJUST')),
    scope_key       TEXT,                                 -- 与 idempotency_records.scope_key 一致，便于审计关联
    create_time     INTEGER NOT NULL,
    -- 表级约束：数量符号与操作类型一致
    CHECK (
        (operation_type = 'ORDER_DEDUCT'   AND quantity < 0)
        OR (operation_type = 'ORDER_RESTORE' AND quantity > 0)
        OR (operation_type = 'ORDER_LOSS'   AND quantity = 0)
        OR (operation_type = 'STOCK_ADJUST')
    ),
    -- 表级约束：订单关联规则（订单类操作 order_id 非空；STOCK_ADJUST 为空）
    CHECK (
        (operation_type IN ('ORDER_DEDUCT','ORDER_RESTORE','ORDER_LOSS') AND order_id IS NOT NULL)
        OR (operation_type = 'STOCK_ADJUST' AND order_id IS NULL)
    ),
    -- 表级约束：scope_key 与操作类型一致（STOCK_ADJUST 必填；订单类流水必空）
    CHECK (
        (operation_type = 'STOCK_ADJUST' AND scope_key IS NOT NULL)
        OR
        (operation_type IN ('ORDER_DEDUCT','ORDER_RESTORE','ORDER_LOSS') AND scope_key IS NULL)
    ),
    -- 复合外键：菜品必属该店；订单类流水时菜品店 = 订单店（order_id 为 NULL 时自动跳过）
    FOREIGN KEY (dish_id, shop_id)  REFERENCES dishes(id, shop_id),
    FOREIGN KEY (order_id, shop_id) REFERENCES orders(id, shop_id)
);

-- 防重复：同一订单同一菜品同一类型仅一次（扣减/恢复/损耗各一次）
CREATE UNIQUE INDEX ux_stock_movement_order
    ON stock_movements(order_id, dish_id, operation_type)
    WHERE operation_type IN ('ORDER_DEDUCT','ORDER_RESTORE','ORDER_LOSS');

CREATE TABLE operation_logs (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    operator_id    INTEGER REFERENCES users(id),          -- 系统自动操作为 NULL
    operator_name  TEXT    NOT NULL,               -- 系统操作固定写 'SYSTEM'
    role           TEXT    NOT NULL
                   CHECK (role IN ('CUSTOMER','MERCHANT','COURIER','ADMIN','SYSTEM')),
    operation_type TEXT    NOT NULL
                   CHECK (operation_type IN (
                       'REGISTER','LOGIN','CREATE_ORDER','PAY','ACCEPT','COOK_DONE','DISPATCH',
                       'PICKUP','DELIVER','DELIVER_FAIL','CANCEL','REFUND','REFUND_RETRY',
                       'UPDATE_DISH','UPDATE_STOCK','UPDATE_USER')),
    target_type    TEXT    NOT NULL,                      -- ORDER/DISH/USER/... 允许扩展，不加 CHECK
    target_id      TEXT    NOT NULL,
    content        TEXT,
    create_time    INTEGER NOT NULL
);

CREATE TABLE idempotency_records (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    scope_key     TEXT    NOT NULL UNIQUE,
    request_hash  TEXT    NOT NULL,   -- 规范化请求摘要，不包含购物车快照
    request_json  TEXT    NOT NULL,   -- 规范化的首次请求参数
    cart_snapshot_json TEXT,         -- 下单时必填；派单/库存调整为 NULL
    response_json TEXT    NOT NULL,   -- 首次成功响应体，和业务变更同事务提交
    create_time   INTEGER NOT NULL,
    expires_at    INTEGER NOT NULL
);

CREATE TABLE system_configs (
    config_key   TEXT PRIMARY KEY,
    config_value TEXT    NOT NULL,
    description  TEXT,
    update_time  INTEGER NOT NULL
);
CREATE INDEX ix_orders_customer ON orders(customer_id,create_time);
CREATE INDEX ix_orders_shop ON orders(shop_id,status,create_time);
CREATE INDEX ix_tasks_courier ON delivery_tasks(courier_id,status);
CREATE INDEX ix_idempotency_expiry ON idempotency_records(expires_at);
