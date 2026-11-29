package com.snx.takeaway.dish;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import com.snx.takeaway.idempotency.IdempotencyService;
import com.snx.takeaway.shop.ShopRepository;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class DishService {
  private final DishRepository dishes;
  private final ShopRepository shops;
  private final SqliteTransactions tx;
  private final InventoryService inventory;
  private final IdempotencyService idem;
  private final AuditRepository audit;
  private final Json json;
  private final java.time.Clock clock;

  public DishService(
      DishRepository dishes,
      ShopRepository shops,
      SqliteTransactions tx,
      InventoryService inventory,
      IdempotencyService idem,
      AuditRepository audit,
      Json json,
      java.time.Clock clock) {
    this.dishes = dishes;
    this.shops = shops;
    this.tx = tx;
    this.inventory = inventory;
    this.idem = idem;
    this.audit = audit;
    this.json = json;
    this.clock = clock;
  }

  public Object list(LoginPrincipal p, long shop, Map<String, String> q) {
    p.require("CUSTOMER", "MERCHANT");
    if (p.role().equals("MERCHANT")) p.shop(shop);
    shops.raw(shop);
    return dishes.list(shop, p.role().equals("CUSTOMER"), q);
  }

  public Object create(LoginPrincipal p, long shop, Map<String, Object> b) {
    p.shop(shop);
    long price = Money.cents(b.get("price")), stock = Inputs.integer(b, "stock");
    BusinessException.require(
        stock >= 0 && stock <= 1000000, 422, "INVALID_STOCK", "库存须为 0～1000000");
    String tastes = tastes(b.getOrDefault("tastes", List.of()));
    return tx.write(
        () -> {
          long id = dishes.insert(shop, b, price, stock, tastes, clock.millis());
          audit.record(p, "UPDATE_DISH", "DISH", id, "新增菜品");
          return dishes.view(id);
        });
  }

  public Object update(LoginPrincipal p, long shop, long id, Map<String, Object> b, String key) {
    p.shop(shop);
    if (b.isEmpty()) throw BusinessException.bad("请填写需要修改的字段");
    boolean hasStock = b.containsKey("stockDelta");
    String scope = hasStock ? "stock:" + shop + ":" + id + ":" + Inputs.key(key) : null;
    return tx.write(
        () -> {
          if (Db.n(dishes.raw(id), "shop_id") != shop) throw BusinessException.forbidden();
          java.util.function.Supplier<Object> work =
              () -> {
                var fields = new LinkedHashMap<String, Object>();
                for (String k : List.of("category", "name"))
                  if (b.containsKey(k)) fields.put(k, Inputs.text(b, k));
                if (b.containsKey("price")) fields.put("price_cents", Money.cents(b.get("price")));
                if (b.containsKey("tastes")) fields.put("tastes_json", tastes(b.get("tastes")));
                if (b.containsKey("imageUrl"))
                  fields.put("image_url", Inputs.optional(b, "imageUrl"));
                if (b.containsKey("onSale"))
                  fields.put("on_sale", Inputs.bool(b, "onSale") ? 1 : 0);
                dishes.update(id, fields, clock.millis());
                if (hasStock) {
                  long delta = Inputs.integer(b, "stockDelta");
                  BusinessException.require(
                      delta >= -1000000 && delta <= 1000000, 400, "INVALID_ARGUMENT", "库存增量过大");
                  inventory.adjust(shop, id, delta, scope);
                }
                audit.record(p, hasStock ? "UPDATE_STOCK" : "UPDATE_DISH", "DISH", id, "修改菜品");
                return dishes.view(id);
              };
          return hasStock ? idem.execute(scope, b, null, work) : work.get();
        });
  }

  private String tastes(Object value) {
    if (!(value instanceof List<?> l)
        || l.stream().anyMatch(v -> !(v instanceof String s) || s.isBlank())
        || new HashSet<>(l).size() != l.size()) throw BusinessException.bad("口味须为不重复的非空文本数组");
    return json.write(value);
  }
}
