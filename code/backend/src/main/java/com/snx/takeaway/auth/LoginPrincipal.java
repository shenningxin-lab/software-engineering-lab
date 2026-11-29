package com.snx.takeaway.auth;

import com.snx.takeaway.common.*;
import java.util.Map;

public record LoginPrincipal(long id, String username, String role, Long shopId) {
  public void require(String... roles) {
    if (!java.util.Arrays.asList(roles).contains(role)) throw BusinessException.forbidden();
  }

  public void shop(long id) {
    require("MERCHANT");
    if (shopId == null || shopId != id) throw BusinessException.forbidden();
  }

  public static LoginPrincipal from(Map<String, Object> row) {
    Object shop = row.get("shop_id");
    return new LoginPrincipal(
        Db.n(row, "id"),
        (String) row.get("username"),
        (String) row.get("role"),
        shop == null ? null : ((Number) shop).longValue());
  }
}
