package com.snx.takeaway.order;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import java.util.*;

public final class OrderRules {
  private OrderRules() {}

  public static void status(Map<String, Object> order, String expected) {
    if (!expected.equals(order.get("status"))) throw BusinessException.conflict();
  }

  public static void access(LoginPrincipal p, Map<String, Object> order) {
    p.require("CUSTOMER", "MERCHANT", "ADMIN");
    if (p.role().equals("CUSTOMER") && p.id() != Db.n(order, "customer_id"))
      throw BusinessException.forbidden();
    if (p.role().equals("MERCHANT")) p.shop(Db.n(order, "shop_id"));
  }

  public static void cancel(LoginPrincipal p, Map<String, Object> order) {
    access(p, order);
    String state = (String) order.get("status");
    Set<String> allowed =
        switch (p.role()) {
          case "CUSTOMER" -> Set.of("PENDING_PAYMENT", "PENDING_ACCEPT");
          case "MERCHANT" -> Set.of("PENDING_ACCEPT", "COOKING", "PENDING_DELIVERY");
          case "ADMIN" -> Set.of("PENDING_DELIVERY");
          default -> Set.of();
        };
    if (!allowed.contains(state)) throw BusinessException.conflict();
  }

  public static boolean restore(String status) {
    return Set.of("PENDING_PAYMENT", "PENDING_ACCEPT", "COOKING").contains(status);
  }
}
