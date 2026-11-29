package com.snx.takeaway.cart;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import com.snx.takeaway.dish.DishRepository;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class CartService {
  private final CartRepository repo;
  private final DishRepository dishes;
  private final SqliteTransactions tx;
  private final Json json;
  private final java.time.Clock clock;

  public CartService(
      CartRepository repo,
      DishRepository dishes,
      SqliteTransactions tx,
      Json json,
      java.time.Clock clock) {
    this.repo = repo;
    this.dishes = dishes;
    this.tx = tx;
    this.json = json;
    this.clock = clock;
  }

  public Object get(LoginPrincipal p) {
    p.require("CUSTOMER");
    return repo.view(p.id());
  }

  public Object replace(LoginPrincipal p, Map<String, Object> b) {
    p.require("CUSTOMER");
    var input = Inputs.items(b);
    if (input.size() > 100) throw BusinessException.bad("购物车最多 100 条");
    return tx.write(
        () -> {
          Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
          Map<Long, Long> totals = new LinkedHashMap<>();
          Long shop = null;
          for (var item : input) {
            long id = Inputs.id(item, "dishId"), qty = Inputs.integer(item, "quantity");
            BusinessException.require(
                qty > 0 && qty <= 10000, 422, "INVALID_QUANTITY", "数量须为 1～10000");
            if (!(item.get("taste") instanceof String taste))
              throw BusinessException.bad("taste 必须为文本");
            var dish = dishes.raw(id);
            validateTaste(dish, taste);
            BusinessException.require(
                Db.n(dish, "on_sale") == 1, 422, "DISH_NOT_AVAILABLE", "商品已停售，请移除后重试");
            long own = Db.n(dish, "shop_id");
            if (shop != null && shop != own)
              throw new BusinessException(422, "CART_MULTI_SHOP", "购物车只能包含一家店铺的商品");
            shop = own;
            String key = id + ":" + taste;
            var row = merged.get(key);
            if (row == null)
              merged.put(key, Inputs.map("dishId", id, "taste", taste, "quantity", qty));
            else row.put("quantity", Db.n(row, "quantity") + qty);
            totals.merge(id, qty, Long::sum);
          }
          totals.forEach(
              (id, qty) ->
                  BusinessException.require(
                      qty <= Db.n(dishes.raw(id), "stock"),
                      422,
                      "INSUFFICIENT_STOCK",
                      "同一菜品各口味合计超过库存"));
          repo.clear(p.id());
          for (var row : merged.values())
            repo.insert(
                p.id(),
                shop,
                Db.n(row, "dishId"),
                (String) row.get("taste"),
                Db.n(row, "quantity"),
                clock.millis());
          return repo.view(p.id());
        });
  }

  public void validateTaste(Map<String, Object> dish, String taste) {
    Object parsed = json.read((String) dish.get("tastes_json"));
    var tastes = (List<?>) parsed;
    BusinessException.require(
        tastes.isEmpty() ? taste.isEmpty() : tastes.contains(taste),
        422,
        "INVALID_TASTE",
        "菜品口味已变化，请重新选择");
  }
}
