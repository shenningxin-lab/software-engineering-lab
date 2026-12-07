package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.BusinessException;
import com.snx.takeaway.order.OrderRules;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

/** Pure unit tests: no Spring context, database, or mocked production rules. */
class OrderCancellationUnitTest {
  private static final String[] STATES = {
    "PENDING_PAYMENT", "PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY",
    "DELIVERING", "COMPLETED", "CANCELLED"
  };

  static Stream<Arguments> cancellationMatrix() {
    // Expected values come from the role/state business table, not the implementation.
    var allowed = Map.of(
        "CUSTOMER", Set.of("PENDING_PAYMENT", "PENDING_ACCEPT"),
        "MERCHANT", Set.of("PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY"),
        "ADMIN", Set.of("PENDING_DELIVERY"),
        "COURIER", Set.<String>of());
    return Stream.of("CUSTOMER", "MERCHANT", "ADMIN", "COURIER")
        .flatMap(role -> Stream.of(STATES)
            .map(state -> Arguments.of(role, state, allowed.get(role).contains(state))));
  }

  @ParameterizedTest(name = "{0} cancels {1}: allowed={2}")
  @MethodSource("cancellationMatrix")
  void cancellationRoleStateMatrix(String role, String state, boolean allowed) {
    var actor = new LoginPrincipal(101, "unit-user", role, 201L);
    var order = order(101, 201, state);
    if (allowed) assertDoesNotThrow(() -> OrderRules.cancel(actor, order));
    else {
      var e = assertThrows(BusinessException.class, () -> OrderRules.cancel(actor, order));
      assertEquals(role.equals("COURIER") ? "FORBIDDEN" : "ORDER_STATE_CONFLICT", e.code);
      assertEquals(role.equals("COURIER") ? 403 : 409, e.status);
    }
  }

  @ParameterizedTest(name = "foreign order owner={0} is rejected")
  @ValueSource(longs = {1, 100, 102, Long.MAX_VALUE})
  void customerCannotCancelAnotherOwnersOrder(long owner) {
    forbidden(() -> OrderRules.cancel(
        new LoginPrincipal(101, "customer", "CUSTOMER", null),
        order(owner, 201, "PENDING_PAYMENT")));
  }

  @ParameterizedTest(name = "foreign shop={0} is rejected")
  @ValueSource(longs = {1, 200, 202, Long.MAX_VALUE})
  void merchantCannotCancelAnotherShopsOrder(long shop) {
    forbidden(() -> OrderRules.cancel(
        new LoginPrincipal(101, "merchant", "MERCHANT", 201L),
        order(101, shop, "PENDING_ACCEPT")));
  }

  @Test
  void merchantWithoutShopIsRejected() {
    forbidden(() -> OrderRules.cancel(
        new LoginPrincipal(101, "merchant", "MERCHANT", null),
        order(101, 201, "PENDING_ACCEPT")));
  }

  @Test
  void administratorCanCancelForeignOrderInPendingDelivery() {
    assertDoesNotThrow(() -> OrderRules.cancel(
        new LoginPrincipal(999, "admin", "ADMIN", null),
        order(101, 201, "PENDING_DELIVERY")));
  }

  @ParameterizedTest(name = "inventory restore in {0}={1}")
  @CsvSource({
    "PENDING_PAYMENT,true", "PENDING_ACCEPT,true", "COOKING,false",
    "PENDING_DELIVERY,false", "DELIVERING,false", "COMPLETED,false", "CANCELLED,false"
  })
  void inventoryRestorationBoundary(String state, boolean expected) {
    assertEquals(expected, OrderRules.restore(state));
  }

  @Test
  void matchingStateIsAccepted() {
    assertDoesNotThrow(() -> OrderRules.status(order(101, 201, "COOKING"), "COOKING"));
  }

  @Test
  void mismatchingStateIsConflict() {
    var e = assertThrows(BusinessException.class,
        () -> OrderRules.status(order(101, 201, "COMPLETED"), "COOKING"));
    assertEquals("ORDER_STATE_CONFLICT", e.code);
    assertEquals(409, e.status);
  }

  private static Map<String, Object> order(long owner, long shop, String state) {
    return Map.of("customer_id", owner, "shop_id", shop, "status", state);
  }

  private static void forbidden(Runnable operation) {
    var e = assertThrows(BusinessException.class, operation::run);
    assertEquals("FORBIDDEN", e.code);
    assertEquals(403, e.status);
  }
}
