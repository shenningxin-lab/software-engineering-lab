package com.snx.takeaway.shop;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class ShopService {
  private final ShopRepository repo;
  private final SqliteTransactions tx;

  public ShopService(ShopRepository repo, SqliteTransactions tx) {
    this.repo = repo;
    this.tx = tx;
  }

  public Object list(LoginPrincipal p, Map<String, String> q) {
    p.require("CUSTOMER");
    return repo.list(q);
  }

  public Map<String, Object> detail(LoginPrincipal p, long id) {
    p.require("CUSTOMER", "MERCHANT");
    if (p.role().equals("MERCHANT")) p.shop(id);
    return repo.view(id);
  }

  public Object update(LoginPrincipal p, long id, Map<String, Object> b) {
    p.shop(id);
    return tx.write(
        () -> {
          var fields = new LinkedHashMap<String, Object>();
          for (String k : List.of("name", "address", "phone"))
            if (b.containsKey(k)) fields.put(k, Inputs.text(b, k));
          if (b.containsKey("status"))
            fields.put("status", Inputs.choice(Inputs.text(b, "status"), "OPEN", "CLOSED"));
          for (String k : List.of("longitude", "latitude", "deliveryRangeKm"))
            if (b.containsKey(k)) {
              double n = Inputs.number(b, k);
              boolean valid =
                  k.equals("longitude")
                      ? n >= -180 && n <= 180
                      : k.equals("latitude") ? n >= -90 && n <= 90 : n > 0 && n <= 100;
              BusinessException.require(valid, 400, "INVALID_ARGUMENT", k + " 超出有效范围");
              fields.put(k.equals("deliveryRangeKm") ? "delivery_range_km" : k, n);
            }
          var merged = new LinkedHashMap<>(repo.raw(id));
          merged.putAll(fields);
          if ("OPEN".equals(merged.get("status")))
            for (String k :
                List.of("name", "address", "phone", "longitude", "latitude", "delivery_range_km"))
              BusinessException.require(
                  merged.get(k) != null && !merged.get(k).toString().isBlank(),
                  422,
                  "SHOP_INFO_INCOMPLETE",
                  "营业前请完善店铺资料和配送范围");
          repo.update(id, fields);
          return repo.view(id);
        });
  }
}
