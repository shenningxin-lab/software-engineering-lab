package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import com.snx.takeaway.order.OrderRules;
import java.util.*;
import org.junit.jupiter.api.Test;

class OrderRulesTest {
  @Test
  void customerCancellationStopsAfterAcceptance() {
    var p = new LoginPrincipal(1, "customer", "CUSTOMER", null);
    for (String state : List.of("PENDING_PAYMENT", "PENDING_ACCEPT"))
      assertDoesNotThrow(
          () -> OrderRules.cancel(p, Inputs.map("customer_id", 1, "shop_id", 2, "status", state)));
    for (String state :
        List.of("COOKING", "PENDING_DELIVERY", "DELIVERING", "COMPLETED", "CANCELLED"))
      assertThrows(
          BusinessException.class,
          () -> OrderRules.cancel(p, Inputs.map("customer_id", 1, "shop_id", 2, "status", state)));
  }

  @Test
  void merchantCannotAccessAnotherShop() {
    var p = new LoginPrincipal(3, "merchant", "MERCHANT", 2L);
    assertThrows(
        BusinessException.class,
        () -> OrderRules.access(p, Inputs.map("customer_id", 1, "shop_id", 4)));
  }

  @Test
  void centsAreExact() {
    assertEquals(1801, Money.cents("18.01"));
    assertThrows(BusinessException.class, () -> Money.cents("18.001"));
    assertThrows(BusinessException.class, () -> Money.cents("0"));
    assertEquals("18.01", Money.yuan(1801L).toString());
  }
}
