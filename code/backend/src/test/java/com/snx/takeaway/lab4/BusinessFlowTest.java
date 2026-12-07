package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;

import com.snx.takeaway.auth.*;
import com.snx.takeaway.cart.*;
import com.snx.takeaway.common.*;
import com.snx.takeaway.delivery.*;
import com.snx.takeaway.dish.*;
import com.snx.takeaway.order.*;
import com.snx.takeaway.refund.*;
import com.snx.takeaway.reporting.*;
import com.snx.takeaway.shop.*;
import com.snx.takeaway.user.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    properties = {
      "app.jobs-enabled=false",
      "app.seed-demo=false",
      "app.token-secret=test-secret-is-more-than-thirty-two-characters"
    })
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BusinessFlowTest {
  static final java.nio.file.Path DATABASE;

  static {
    try {
      DATABASE = java.nio.file.Files.createTempDirectory("takeaway-tests-").resolve("test.db");
    } catch (Exception e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("app.database", DATABASE::toString);
  }

  static class MutableClock extends Clock {
    Instant now = Instant.parse("2026-11-22T02:00:00Z");

    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    public Clock withZone(ZoneId z) {
      return Clock.fixed(now, z);
    }

    public Instant instant() {
      return now;
    }

    void advance(long seconds) {
      now = now.plusSeconds(seconds);
    }
  }

  @TestConfiguration
  static class TestBeans {
    @Bean
    @Primary
    MutableClock mutableClock() {
      return new MutableClock();
    }

    @Bean
    @Primary
    RefundGateway testRefundGateway() {
      return (no, cents) -> !FAIL.get();
    }
  }

  static final AtomicBoolean FAIL = new AtomicBoolean();
  @Autowired Db db;
  @Autowired SqliteTransactions tx;
  @Autowired UserService users;
  @Autowired UserRepository userRepo;
  @Autowired AuthService auth;
  @Autowired TokenService tokens;
  @Autowired ShopService shops;
  @Autowired DishService dishes;
  @Autowired CartService carts;
  @Autowired OrderService orders;
  @Autowired OrderQueryService queries;
  @Autowired DeliveryService delivery;
  @Autowired RefundService refunds;
  @Autowired ReportService reports;
  @Autowired MutableClock clock;
  LoginPrincipal admin, merchant, customer, courier;
  long shop, dish;

  @BeforeEach
  void setup() {
    clock.now = Instant.parse("2026-11-22T02:00:00Z");
    FAIL.set(false);
    tx.run(
        () -> {
          for (String table :
              List.of(
                  "stock_movements",
                  "operation_logs",
                  "idempotency_records",
                  "delivery_tasks",
                  "order_items",
                  "orders",
                  "cart_items",
                  "dishes",
                  "shops",
                  "users")) db.update("DELETE FROM " + table);
        });
    admin = new LoginPrincipal(0, "bootstrap", "ADMIN", null);
    long adminId =
        tx.write(
            () ->
                db.insert(
                    "INSERT INTO users(username,password_hash,salt,phone,role,create_time)"
                        + " VALUES(?,? ,'','123','ADMIN',?)",
                    "admin_test",
                    new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                        .encode("Test123!"),
                    clock.millis()));
    admin = LoginPrincipal.from(userRepo.raw(adminId));
    var m =
        users.create(
            admin,
            Inputs.map(
                "username",
                "merchant_test",
                "password",
                "Test123!",
                "phone",
                "123",
                "role",
                "MERCHANT",
                "shopName",
                "测试餐厅"),
            false);
    merchant = LoginPrincipal.from(userRepo.raw(Db.n(m, "id")));
    shop = merchant.shopId();
    var c =
        users.create(
            null,
            Inputs.map("username", "customer_test", "password", "Test123!", "phone", "123"),
            true);
    customer = LoginPrincipal.from(userRepo.raw(Db.n(c, "id")));
    var rider =
        users.create(
            admin,
            Inputs.map(
                "username",
                "courier_test",
                "password",
                "Test123!",
                "phone",
                "123",
                "role",
                "COURIER"),
            false);
    courier = LoginPrincipal.from(userRepo.raw(Db.n(rider, "id")));
    shops.update(
        merchant,
        shop,
        Inputs.map(
            "address",
            "店铺地址",
            "phone",
            "123",
            "longitude",
            118.1,
            "latitude",
            24.44,
            "deliveryRangeKm",
            3,
            "status",
            "OPEN"));
    @SuppressWarnings("unchecked")
    var d =
        (Map<String, Object>)
            dishes.create(
                merchant,
                shop,
                Inputs.map(
                    "name",
                    "测试菜品",
                    "category",
                    "米饭",
                    "price",
                    18,
                    "stock",
                    10,
                    "tastes",
                    List.of("微辣", "中辣")));
    dish = Db.n(d, "id");
  }

  Map<String, Object> address() {
    return Inputs.map(
        "receiverName",
        "收货人",
        "receiverPhone",
        "13800000000",
        "detail",
        "宿舍 1 栋",
        "longitude",
        118.101,
        "latitude",
        24.441);
  }

  @Test
  @SuppressWarnings("unchecked")
  void shopCoverUsesOnlyOwnOnSaleImagesAndAllowsAnEmptyMenu() {
    assertNull(shops.detail(customer, shop).get("coverImageUrl"));
    var other =
        users.create(
            admin,
            Inputs.map(
                "username",
                "other_merchant",
                "password",
                "Test123!",
                "phone",
                "123",
                "role",
                "MERCHANT",
                "shopName",
                "另一家店"),
            false);
    var otherMerchant = LoginPrincipal.from(userRepo.raw(Db.n(other, "id")));
    dishes.create(
        otherMerchant,
        otherMerchant.shopId(),
        Inputs.map(
            "name",
            "其他商家的菜",
            "category",
            "米饭",
            "price",
            10,
            "stock",
            1,
            "tastes",
            List.of(),
            "imageUrl",
            "/other-shop.png"));
    var hidden =
        (Map<String, Object>)
            dishes.create(
                merchant,
                shop,
                Inputs.map(
                    "name",
                    "已下架菜品",
                    "category",
                    "米饭",
                    "price",
                    10,
                    "stock",
                    1,
                    "tastes",
                    List.of(),
                    "imageUrl",
                    "/hidden.png"));
    db.update("UPDATE dishes SET on_sale=0 WHERE id=?", Db.n(hidden, "id"));
    db.update("UPDATE dishes SET image_url='   ' WHERE id=?", dish);
    assertNull(shops.detail(customer, shop).get("coverImageUrl"));
    db.update("UPDATE dishes SET image_url='/own-a.png' WHERE id=?", dish);
    dishes.create(
        merchant,
        shop,
        Inputs.map(
            "name",
            "另一道菜",
            "category",
            "米饭",
            "price",
            12,
            "stock",
            0,
            "tastes",
            List.of(),
            "imageUrl",
            "/own-b.png"));
    var candidates = Set.of("/own-a.png", "/own-b.png");
    for (int i = 0; i < 8; i++) {
      assertTrue(candidates.contains(shops.detail(customer, shop).get("coverImageUrl")));
      var result = (Map<String, Object>) shops.list(customer, Map.of());
      var rows = (List<Map<String, Object>>) result.get("items");
      var row = rows.stream().filter(r -> Db.n(r, "id") == shop).findFirst().orElseThrow();
      assertTrue(candidates.contains(row.get("coverImageUrl")));
      assertEquals(1, rows.size());
    }
    db.update("UPDATE dishes SET on_sale=0 WHERE shop_id=?", shop);
    assertNull(shops.detail(customer, shop).get("coverImageUrl"));
    db.update("DELETE FROM dishes WHERE shop_id=?", shop);
    assertNull(shops.detail(customer, shop).get("coverImageUrl"));
  }

  Map<String, Object> request() {
    return Inputs.map("address", address(), "remark", "");
  }

  void cart(long n) {
    carts.replace(
        customer,
        Inputs.map("items", List.of(Inputs.map("dishId", dish, "taste", "微辣", "quantity", n))));
  }

  @SuppressWarnings("unchecked")
  Map<String, Object> create() {
    return (Map<String, Object>) orders.create(customer, request(), UUID.randomUUID().toString());
  }

  String no(Map<String, Object> o) {
    return (String) o.get("orderNo");
  }

  long stock() {
    return db.count("SELECT stock FROM dishes WHERE id=?", dish);
  }

  void code(String expected, Runnable fn) {
    BusinessException e = assertThrows(BusinessException.class, fn::run);
    assertEquals(expected, e.code);
  }

  @Test
  void fullFulfillmentAndStatistics() {
    cart(2);
    var o = create();
    assertEquals(39.0, ((Number) o.get("amountDue")).doubleValue());
    assertFalse(o.containsKey("packagingFee"));
    assertEquals(8, stock());
    assertEquals(0, db.count("SELECT COUNT(*) FROM cart_items"));
    String no = no(o);
    orders.action(customer, no, "pay");
    orders.action(merchant, no, "accept");
    orders.action(merchant, no, "complete-cooking");
    @SuppressWarnings("unchecked")
    var task =
        (Map<String, Object>)
            delivery.dispatch(
                merchant, no, Inputs.map("courierId", courier.id()), UUID.randomUUID().toString());
    assertEquals("店铺地址", task.get("shopAddress"));
    delivery.action(courier, Db.n(task, "id"), "pickup", Map.of());
    delivery.action(courier, Db.n(task, "id"), "deliver", Map.of());
    assertEquals("COMPLETED", queries.detail(customer, no).get("status"));
    @SuppressWarnings("unchecked")
    var stats =
        (Map<String, Object>)
            reports.turnover(
                merchant, shop, Map.of("startTime", "2026-11-22", "endTime", "2026-11-22"));
    assertEquals(39.0, ((Number) stats.get("totalAmount")).doubleValue());
    assertEquals(1L, ((Number) stats.get("orderCount")).longValue());
    code("ORDER_STATE_CONFLICT", () -> orders.cancel(customer, no, Map.of()));
  }

  @Test
  void multiTasteAggregatesInventoryAndRestoresOnce() {
    carts.replace(
        customer,
        Inputs.map(
            "items",
            List.of(
                Inputs.map("dishId", dish, "taste", "微辣", "quantity", 2),
                Inputs.map("dishId", dish, "taste", "中辣", "quantity", 3))));
    var o = create();
    assertEquals(5, stock());
    assertEquals(
        1, db.count("SELECT COUNT(*) FROM stock_movements WHERE operation_type='ORDER_DEDUCT'"));
    orders.cancel(customer, no(o), Map.of());
    assertEquals(10, stock());
    code("ORDER_STATE_CONFLICT", () -> orders.cancel(customer, no(o), Map.of()));
    assertEquals(10, stock());
  }

  @Test
  void cartReplacementDeletesOmittedAndRollsBackFailure() {
    carts.replace(
        customer,
        Inputs.map(
            "items",
            List.of(
                Inputs.map("dishId", dish, "taste", "微辣", "quantity", 2),
                Inputs.map("dishId", dish, "taste", "中辣", "quantity", 3))));
    cart(1);
    assertEquals(1, db.count("SELECT COUNT(*) FROM cart_items"));
    code("INSUFFICIENT_STOCK", () -> cart(11));
    assertEquals(1, db.count("SELECT quantity FROM cart_items"));
    carts.replace(customer, Inputs.map("items", List.of()));
    assertEquals(0, db.count("SELECT COUNT(*) FROM cart_items"));
  }

  @Test
  void idempotentOrderReplaysBeforeCartValidation() {
    cart(1);
    String key = UUID.randomUUID().toString();
    @SuppressWarnings("unchecked")
    var first = (Map<String, Object>) orders.create(customer, request(), key);
    @SuppressWarnings("unchecked")
    var again = (Map<String, Object>) orders.create(customer, request(), key);
    assertEquals(first.get("orderNo"), again.get("orderNo"));
    assertEquals(9, stock());
    var changed = request();
    changed.put("remark", "另一个备注");
    code("IDEMPOTENCY_CONFLICT", () -> orders.create(customer, changed, key));
    assertEquals(1, db.count("SELECT COUNT(*) FROM orders"));
  }

  @Test
  void quoteDetectsPriceChangeWithoutCreatingOrder() {
    cart(1);
    @SuppressWarnings("unchecked")
    var quote = (Map<String, Object>) orders.quote(customer, request());
    dishes.update(merchant, shop, dish, Inputs.map("price", 20), null);
    var b = request();
    b.put("quoteToken", quote.get("quoteToken"));
    code("QUOTE_CHANGED", () -> orders.create(customer, b, UUID.randomUUID().toString()));
    assertEquals(10, stock());
    assertEquals(0, db.count("SELECT COUNT(*) FROM orders"));
    assertEquals(1, db.count("SELECT COUNT(*) FROM cart_items"));
  }

  @Test
  void postAcceptanceCancelIsLossAndRefund() {
    cart(1);
    var o = create();
    orders.action(customer, no(o), "pay");
    orders.action(merchant, no(o), "accept");
    orders.cancel(merchant, no(o), Inputs.map("reason", "无法制作"));
    assertEquals(9, stock());
    assertEquals(
        1, db.count("SELECT COUNT(*) FROM stock_movements WHERE operation_type='ORDER_LOSS'"));
    refunds.process();
    assertEquals("SUCCESS", queries.detail(customer, no(o)).get("refundStatus"));
    assertEquals(
        21.0, ((Number) queries.detail(customer, no(o)).get("refundAmount")).doubleValue());
  }

  @Test
  void refundFailureAndAdminRetry() {
    cart(1);
    var o = create();
    orders.action(customer, no(o), "pay");
    orders.cancel(customer, no(o), Map.of());
    FAIL.set(true);
    for (int i = 0; i < 4; i++) {
      refunds.process();
      clock.advance(30);
    }
    assertEquals("FAILED", queries.detail(customer, no(o)).get("refundStatus"));
    assertEquals(3, db.count("SELECT refund_retry_count FROM orders"));
    code("FORBIDDEN", () -> refunds.retry(customer, no(o)));
    refunds.retry(admin, no(o));
    FAIL.set(false);
    refunds.process();
    assertEquals("SUCCESS", queries.detail(customer, no(o)).get("refundStatus"));
  }

  @Test
  void timeoutUsesPaymentAndCreationTimes() {
    cart(1);
    var o = create();
    clock.advance(901);
    orders.expire();
    assertEquals("CANCELLED", queries.detail(customer, no(o)).get("status"));
    assertEquals("PAYMENT_TIMEOUT", queries.detail(customer, no(o)).get("cancelSource"));
    assertEquals("SYSTEM", queries.detail(customer, no(o)).get("cancelActorRole"));
    assertNull(queries.detail(admin, no(o)).get("cancelActorId"));
    assertEquals(10, stock());
    assertTrue(
        db.count("SELECT COUNT(*) FROM operation_logs WHERE role='SYSTEM' AND operator_id IS NULL")
            > 0);
    cart(1);
    var paid = create();
    orders.action(customer, no(paid), "pay");
    clock.advance(601);
    orders.expire();
    refunds.process();
    assertEquals("SUCCESS", queries.detail(customer, no(paid)).get("refundStatus"));
    assertEquals("ACCEPT_TIMEOUT", queries.detail(customer, no(paid)).get("cancelSource"));
  }

  @Test
  void disabledAndPasswordVersionInvalidateTokens() {
    @SuppressWarnings("unchecked")
    var login =
        auth.login(Inputs.map("username", customer.username(), "password", "Test123!"), "test");
    String token = (String) login.get("token");
    assertEquals(customer.id(), tokens.authenticate(token).id());
    users.update(admin, customer.id(), Inputs.map("status", "DISABLED"));
    code("ACCOUNT_DISABLED", () -> tokens.authenticate(token));
    users.update(admin, customer.id(), Inputs.map("status", "ENABLED", "password", "Changed123!"));
    code("BAD_CREDENTIALS", () -> tokens.authenticate(token));
  }

  @Test
  void dispatchIdempotencyAndCancellationTerminateTask() {
    cart(1);
    var o = create();
    String no = no(o);
    orders.action(customer, no, "pay");
    orders.action(merchant, no, "accept");
    orders.action(merchant, no, "complete-cooking");
    String key = UUID.randomUUID().toString();
    var first = delivery.dispatch(merchant, no, Inputs.map("courierId", courier.id()), key);
    @SuppressWarnings("unchecked")
    var replay =
        (Map<String, Object>)
            delivery.dispatch(merchant, no, Inputs.map("courierId", courier.id()), key);
    assertEquals(((Map<?, ?>) first).get("orderNo"), replay.get("orderNo"));
    assertEquals(1, db.count("SELECT COUNT(*) FROM delivery_tasks"));
    code(
        "ORDER_STATE_CONFLICT",
        () ->
            delivery.dispatch(
                merchant, no, Inputs.map("courierId", courier.id()), UUID.randomUUID().toString()));
    orders.cancel(merchant, no, Inputs.map("reason", "无法履约"));
    assertEquals("FAILED", db.one("SELECT status FROM delivery_tasks").get("status"));
  }

  @Test
  void lastStockConcurrentOrdersOnlyOneSucceeds() throws Exception {
    db.update("UPDATE dishes SET stock=1 WHERE id=?", dish);
    cart(1);
    var u =
        users.create(
            null,
            Inputs.map("username", "second_customer", "password", "Test123!", "phone", "123"),
            true);
    var second = LoginPrincipal.from(userRepo.raw(Db.n(u, "id")));
    carts.replace(
        second,
        Inputs.map("items", List.of(Inputs.map("dishId", dish, "taste", "中辣", "quantity", 1))));
    var pool = Executors.newFixedThreadPool(2);
    var gate = new CountDownLatch(1);
    try {
      List<Future<Boolean>> fs = new ArrayList<>();
      for (var person : List.of(customer, second))
        fs.add(
            pool.submit(
                () -> {
                  gate.await();
                  try {
                    orders.create(person, request(), UUID.randomUUID().toString());
                    return true;
                  } catch (BusinessException e) {
                    assertEquals("INSUFFICIENT_STOCK", e.code);
                    return false;
                  }
                }));
      gate.countDown();
      int success = 0;
      for (var f : fs) if (f.get(20, TimeUnit.SECONDS)) success++;
      assertEquals(1, success);
      assertEquals(0, stock());
      assertEquals(1, db.count("SELECT COUNT(*) FROM orders"));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void stockAdjustmentRetriesDoNotApplyTwice() {
    String key = UUID.randomUUID().toString();
    dishes.update(merchant, shop, dish, Inputs.map("stockDelta", 5), key);
    dishes.update(merchant, shop, dish, Inputs.map("stockDelta", 5), key);
    assertEquals(15, stock());
    code(
        "IDEMPOTENCY_CONFLICT",
        () -> dishes.update(merchant, shop, dish, Inputs.map("stockDelta", 6), key));
    code(
        "INVALID_ARGUMENT",
        () -> dishes.update(merchant, shop, dish, Inputs.map("stockDelta", 1), null));
  }

  @Test
  void addressAndRoleValidation() {
    cart(1);
    var b = request();
    var address = address();
    address.remove("latitude");
    address.remove("longitude");
    b.put("address", address);
    @SuppressWarnings("unchecked")
    var textOnly = (Map<String, Object>) orders.create(customer, b, UUID.randomUUID().toString());
    @SuppressWarnings("unchecked")
    var savedAddress = (Map<String, Object>) textOnly.get("address");
    assertEquals(118.1, ((Number) savedAddress.get("longitude")).doubleValue());
    assertEquals(24.44, ((Number) savedAddress.get("latitude")).doubleValue());
    assertFalse(address.containsKey("latitude"));
    cart(1);
    code("FORBIDDEN", () -> carts.get(courier));
    var o = create();
    code("FORBIDDEN", () -> queries.detail(courier, no(o)));
    code("ORDER_STATE_CONFLICT", () -> orders.action(merchant, no(o), "accept"));
  }

  @Autowired org.springframework.test.web.servlet.MockMvc mvc;

  String bearer(LoginPrincipal p) {
    var raw = userRepo.raw(p.id());
    return "Bearer " + tokens.issue(p.id(), Db.n(raw, "token_version"), clock.millis() + 3600000);
  }

  @Test
  void httpAuthenticationAndErrorContract() throws Exception {
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                "/api/v1/orders"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isUnauthorized())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                .value("BAD_CREDENTIALS"));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/users")
                .header("Authorization", bearer(customer)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isForbidden());
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                    "/api/v1/orders")
                .header("Authorization", bearer(customer))
                .contentType("application/json")
                .content("{}"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isBadRequest())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                .value("INVALID_ARGUMENT"));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/users?role=SYSTEM")
                .header("Authorization", bearer(admin)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isBadRequest());
  }

  @Test
  void httpOrderResponseAndSystemLogs() throws Exception {
    cart(1);
    var o = create();
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/orders/" + no(o))
                .header("Authorization", bearer(customer)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.amountDue")
                .value(21))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.packagingFee")
                .doesNotExist());
    clock.advance(901);
    orders.expire();
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/logs?operationType=CANCEL")
                .header("Authorization", bearer(admin)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.items[0].role")
                .value("SYSTEM"))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.items[0].operatorId")
                .isEmpty());
  }

  @Test
  void customerCannotAccessAnotherCustomersOrder() {
    cart(1);
    var o = create();
    var user =
        users.create(
            null,
            Inputs.map("username", "other_customer", "password", "Test123!", "phone", "123"),
            true);
    var other = LoginPrincipal.from(userRepo.raw(Db.n(user, "id")));
    code("FORBIDDEN", () -> queries.detail(other, no(o)));
    code("FORBIDDEN", () -> orders.action(other, no(o), "pay"));
  }

  @Test
  void deliveryFailureCancelsAndRefundsWithoutRestoringStock() {
    cart(1);
    var o = create();
    String no = no(o);
    orders.action(customer, no, "pay");
    orders.action(merchant, no, "accept");
    orders.action(merchant, no, "complete-cooking");
    @SuppressWarnings("unchecked")
    var task =
        (Map<String, Object>)
            delivery.dispatch(
                merchant, no, Inputs.map("courierId", courier.id()), UUID.randomUUID().toString());
    long taskId = Db.n(task, "id");
    delivery.action(courier, taskId, "pickup", Map.of());
    code(
        "INVALID_ARGUMENT",
        () ->
            delivery.action(
                courier, taskId, "fail", Inputs.map("reasonCode", "OTHER", "note", " ")));
    assertEquals("DELIVERING", queries.detail(customer, no).get("status"));
    assertEquals(
        "DELIVERING", db.one("SELECT status FROM delivery_tasks WHERE id=?", taskId).get("status"));
    delivery.action(
        courier, taskId, "fail", Inputs.map("reasonCode", "ADDRESS_INACCESSIBLE", "note", "小区封闭"));
    var customerView = queries.detail(customer, no);
    assertEquals("DELIVERY_FAILED", customerView.get("cancelSource"));
    assertEquals("COURIER", customerView.get("cancelActorRole"));
    assertNull(customerView.get("cancelActorName"));
    assertNull(customerView.get("cancelActorId"));
    assertEquals("收货地址无法进入：小区封闭", customerView.get("cancelReason"));
    assertEquals(courier.username(), queries.detail(merchant, no).get("cancelActorName"));
    assertEquals(courier.id(), Db.n(queries.detail(admin, no), "cancelActorId"));
    assertEquals(
        "ADDRESS_INACCESSIBLE",
        db.one("SELECT cancel_reason_code FROM orders WHERE order_no=?", no)
            .get("cancel_reason_code"));
    refunds.process();
    assertEquals("CANCELLED", queries.detail(customer, no).get("status"));
    assertEquals("SUCCESS", queries.detail(customer, no).get("refundStatus"));
    assertEquals(
        "FAILED", db.one("SELECT status FROM delivery_tasks WHERE id=?", taskId).get("status"));
    assertEquals(9, stock());
  }

  @Test
  void duplicateCartInputsMergeAndStockValidationSumsTastes() {
    carts.replace(
        customer,
        Inputs.map(
            "items",
            List.of(
                Inputs.map("dishId", dish, "taste", "微辣", "quantity", 2),
                Inputs.map("dishId", dish, "taste", "微辣", "quantity", 3))));
    assertEquals(5, db.count("SELECT quantity FROM cart_items"));
    code(
        "INSUFFICIENT_STOCK",
        () ->
            carts.replace(
                customer,
                Inputs.map(
                    "items",
                    List.of(
                        Inputs.map("dishId", dish, "taste", "微辣", "quantity", 6),
                        Inputs.map("dishId", dish, "taste", "中辣", "quantity", 5)))));
    assertEquals(5, db.count("SELECT quantity FROM cart_items"));
  }

  @Test
  void expiredKeyCanBeReusedAndDishTasteRechecked() {
    cart(1);
    String key = UUID.randomUUID().toString();
    orders.create(customer, request(), key);
    db.update("UPDATE idempotency_records SET expires_at=?", clock.millis());
    cart(1);
    orders.create(customer, request(), key);
    assertEquals(2, db.count("SELECT COUNT(*) FROM orders"));
    cart(1);
    dishes.update(merchant, shop, dish, Inputs.map("tastes", List.of("不辣")), null);
    code("INVALID_TASTE", this::create);
    assertEquals(2, db.count("SELECT COUNT(*) FROM orders"));
  }

  @Test
  void cancellationSourcesAreServerDerivedAndSnapshotSurvivesRename() {
    for (String kind :
        List.of(
            "CUSTOMER_CANCELLED",
            "MERCHANT_REJECTED",
            "MERCHANT_CANCELLED",
            "PLATFORM_CANCELLED")) {
      cart(1);
      var o = create();
      String no = no(o);
      LoginPrincipal actor = customer;
      String reason = "PLAN_CHANGED";
      if (!kind.equals("CUSTOMER_CANCELLED")) {
        orders.action(customer, no, "pay");
        actor = merchant;
        reason = "CANNOT_FULFILL";
        if (!kind.equals("MERCHANT_REJECTED")) orders.action(merchant, no, "accept");
        if (kind.equals("PLATFORM_CANCELLED")) {
          orders.action(merchant, no, "complete-cooking");
          actor = admin;
        }
      }
      orders.cancel(
          actor,
          no,
          Inputs.map(
              "reasonCode",
              reason,
              "note",
              "测试说明",
              "cancelSource",
              "PAYMENT_TIMEOUT",
              "cancelActorId",
              999,
              "cancelActorName",
              "spoof"));
      var detail = queries.detail(admin, no);
      assertEquals(kind, detail.get("cancelSource"));
      assertEquals(actor.id(), Db.n(detail, "cancelActorId"));
      assertEquals(actor.username(), detail.get("cancelActorName"));
      assertEquals(actor.role(), detail.get("cancelActorRole"));
      assertEquals(Times.iso(clock.millis()), detail.get("cancelTime"));
      @SuppressWarnings("unchecked")
      var page = (Map<String, Object>) queries.list(admin, Map.of("orderNo", no));
      var listed = (Map<?, ?>) ((List<?>) page.get("items")).getFirst();
      assertEquals(detail.get("cancelSource"), listed.get("cancelSource"));
      assertEquals(detail.get("cancelReason"), listed.get("cancelReason"));
    }
    db.update("UPDATE users SET username='renamed_merchant' WHERE id=?", merchant.id());
    assertEquals(
        2, db.count("SELECT COUNT(*) FROM orders WHERE cancel_actor_name=?", merchant.username()));
  }

  @Test
  void invalidCancellationReasonsLeaveOrderStockAndRefundUntouched() {
    cart(1);
    var o = create();
    String no = no(o);
    orders.action(customer, no, "pay");
    for (var body :
        List.of(
            Inputs.map("reasonCode", "OTHER", "note", " "),
            Inputs.map("reasonCode", "OUT_OF_STOCK"),
            Inputs.map("reasonCode", "OTHER", "note", "a".repeat(501)),
            Inputs.map("note", "missing code"))) {
      code("INVALID_ARGUMENT", () -> orders.cancel(customer, no, body));
      var state = queries.detail(customer, no);
      assertEquals("PENDING_ACCEPT", state.get("status"));
      assertEquals("NONE", state.get("refundStatus"));
      assertNull(state.get("cancelSource"));
      assertEquals(9, stock());
    }
    orders.cancel(customer, no, Inputs.map("reasonCode", "OTHER", "note", "  重复订餐  "));
    assertEquals("重复订餐", queries.detail(customer, no).get("cancelNote"));
    assertEquals(10, stock());
    refunds.process();
    assertEquals("SUCCESS", queries.detail(customer, no).get("refundStatus"));
  }

  @Test
  void cancellationMetadataAndSideEffectsRollbackTogether() {
    cart(1);
    var o = create();
    String no = no(o);
    orders.action(customer, no, "pay");
    db.update(
        "CREATE TRIGGER reject_cancel_audit BEFORE INSERT ON operation_logs WHEN"
            + " NEW.operation_type='CANCEL' BEGIN SELECT RAISE(ABORT,'test rollback'); END");
    try {
      assertThrows(
          RuntimeException.class,
          () -> orders.cancel(customer, no, Inputs.map("reasonCode", "PLAN_CHANGED")));
      var state = queries.detail(customer, no);
      assertEquals("PENDING_ACCEPT", state.get("status"));
      assertNull(state.get("cancelSource"));
      assertNull(state.get("cancelTime"));
      assertEquals("NONE", state.get("refundStatus"));
      assertEquals(9, stock());
      assertEquals(
          0, db.count("SELECT COUNT(*) FROM stock_movements WHERE operation_type='ORDER_RESTORE'"));
    } finally {
      db.update("DROP TRIGGER reject_cancel_audit");
    }
  }

  @Test
  void historicalCancelledOrderKeepsReasonWithoutInventingSource() {
    cart(1);
    var o = create();
    db.update(
        "UPDATE orders SET status='CANCELLED',cancel_reason='旧版原因',cancel_time=? WHERE order_no=?",
        clock.millis(),
        no(o));
    var state = queries.detail(customer, no(o));
    assertEquals("旧版原因", state.get("cancelReason"));
    assertNull(state.get("cancelSource"));
    assertNull(state.get("cancelActorRole"));
  }

  @Test
  void demoTextAddressDoesNotTrustCustomerCoordinatesAndStillRequiresAddress() {
    cart(1);
    var request = request();
    var address = address();
    address.put("longitude", 0);
    address.put("latitude", 0);
    request.put("address", address);
    @SuppressWarnings("unchecked")
    var order =
        (Map<String, Object>) orders.create(customer, request, UUID.randomUUID().toString());
    var saved = (Map<?, ?>) order.get("address");
    assertEquals(118.1, ((Number) saved.get("longitude")).doubleValue());
    assertEquals(24.44, ((Number) saved.get("latitude")).doubleValue());
    cart(1);
    address.put("detail", " ");
    code("ADDRESS_INVALID", () -> orders.quote(customer, request));
    assertEquals(1, db.count("SELECT COUNT(*) FROM orders"));
    assertEquals(9, stock());
  }

  long summaryFixture(long customerId, long shopId, String state, boolean assigned) {
    return tx.write(
        () -> {
          long id =
              db.insert(
                  "INSERT INTO"
                      + " orders(order_no,customer_id,shop_id,status,items_amount_cents,delivery_fee_cents,amount_due_cents,receiver_name,receiver_phone,address_detail,address_longitude,address_latitude,create_time)"
                      + " VALUES(?,?,?,?,1800,300,2100,'测试收货人','123','宿舍',118.1,24.44,?)",
                  "O" + UUID.randomUUID().toString().replace("-", ""),
                  customerId,
                  shopId,
                  state,
                  clock.millis());
          if (assigned)
            db.insert(
                "INSERT INTO delivery_tasks(order_id,courier_id,assign_time) VALUES(?,?,?)",
                id,
                courier.id(),
                clock.millis());
          return id;
        });
  }

  @Test
  void orderSummaryScopesAllRowsAndExcludesAssignedDispatches() throws Exception {
    for (String state :
        List.of(
            "PENDING_PAYMENT", "PENDING_ACCEPT", "COOKING", "DELIVERING", "COMPLETED", "CANCELLED"))
      summaryFixture(customer.id(), shop, state, false);
    for (int i = 0; i < 25; i++) summaryFixture(customer.id(), shop, "PENDING_DELIVERY", false);
    summaryFixture(customer.id(), shop, "PENDING_DELIVERY", true);
    var otherCustomer =
        users.create(
            null,
            Inputs.map("username", "other_customer", "password", "123456", "phone", "123"),
            true);
    summaryFixture(Db.n(otherCustomer, "id"), shop, "PENDING_PAYMENT", false);
    var otherMerchant =
        users.create(
            admin,
            Inputs.map(
                "username",
                "other_merchant",
                "password",
                "123456",
                "phone",
                "123",
                "role",
                "MERCHANT",
                "shopName",
                "另一家店"),
            false);
    long otherShop = LoginPrincipal.from(userRepo.raw(Db.n(otherMerchant, "id"))).shopId();
    summaryFixture(customer.id(), otherShop, "CANCELLED", false);
    var customerSummary = queries.summary(customer);
    assertEquals(33, Db.n(customerSummary, "total"));
    assertEquals(1, Db.n(customerSummary, "pendingPayment"));
    assertEquals(29, Db.n(customerSummary, "inProgress"));
    assertEquals(1, Db.n(customerSummary, "completed"));
    assertEquals(2, Db.n(customerSummary, "cancelled"));
    assertEquals(25, Db.n(customerSummary, "pendingDispatch"));
    assertEquals(33, Db.n(queries.summary(merchant), "total"));
    assertEquals(2, Db.n(queries.summary(merchant), "pendingPayment"));
    assertEquals(34, Db.n(queries.summary(admin), "total"));
    assertEquals(
        0, Db.n(queries.summary(new LoginPrincipal(-1, "empty", "CUSTOMER", null)), "total"));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/orders/summary")
                .header("Authorization", bearer(customer)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                    "$.pendingDispatch")
                .value(25));
    mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                    "/api/v1/orders/summary")
                .header("Authorization", bearer(courier)))
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .isForbidden());
  }

  @Test
  void orderStatusGroupFiltersBeforePaginationAndRejectsConflicts() throws Exception {
    for (String state :
        List.of(
            "PENDING_ACCEPT",
            "COOKING",
            "PENDING_DELIVERY",
            "DELIVERING",
            "PENDING_PAYMENT",
            "COMPLETED",
            "CANCELLED")) summaryFixture(customer.id(), shop, state, false);
    var page =
        (Map<?, ?>)
            queries.list(
                customer, Map.of("statusGroup", "IN_PROGRESS", "limit", "2", "offset", "2"));
    assertEquals(4, ((Number) page.get("total")).intValue());
    var items = (List<?>) page.get("items");
    assertEquals(2, items.size());
    for (Object item : items)
      assertTrue(
          Set.of("PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY", "DELIVERING")
              .contains(((Map<?, ?>) item).get("status")));
    for (String query : List.of("statusGroup=INVALID", "statusGroup=IN_PROGRESS&status=COOKING"))
      mvc.perform(
              org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                      "/api/v1/orders?" + query)
                  .header("Authorization", bearer(customer)))
          .andExpect(
              org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                  .isBadRequest());
  }

  @Test
  @SuppressWarnings("unchecked")
  void orderListsIncludeHistoricalItemsWithinVisiblePage() {
    cart(2);
    var first = create();
    var snapshot = (List<Map<String, Object>>) first.get("items");
    cart(1);
    create();
    dishes.update(merchant, shop, dish, Inputs.map("name", "新的菜名", "price", 20), null);
    var page =
        (Map<String, Object>) queries.list(customer, Map.of("orderNo", no(first), "limit", "1"));
    var rows = (List<Map<String, Object>>) page.get("items");
    assertEquals(1, rows.size());
    var items = (List<Map<String, Object>>) rows.getFirst().get("items");
    assertEquals(snapshot, items);
    assertEquals(2, ((Number) items.getFirst().get("quantity")).intValue());
    assertNotEquals("新的菜名", items.getFirst().get("dishName"));
    var empty = (Map<String, Object>) queries.list(customer, Map.of("orderNo", "not-visible"));
    assertTrue(((List<?>) empty.get("items")).isEmpty());
    var stranger = new LoginPrincipal(999999, "stranger", "CUSTOMER", null);
    var invisible = (Map<String, Object>) queries.list(stranger, Map.of("orderNo", no(first)));
    assertTrue(((List<?>) invisible.get("items")).isEmpty());
  }
}
