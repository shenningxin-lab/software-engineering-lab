package com.snx.takeaway.cart;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class CartRepository {
  private final Db db;

  public CartRepository(Db db) {
    this.db = db;
  }

  public List<Map<String, Object>> raw(long customer) {
    return db.list(
        "SELECT c.*,d.name dish_name,d.price_cents,d.stock,d.on_sale,d.tastes_json FROM cart_items"
            + " c JOIN dishes d ON d.id=c.dish_id WHERE c.customer_id=? ORDER BY c.id",
        customer);
  }

  public List<Map<String, Object>> view(long customer) {
    return raw(customer).stream()
        .map(
            r ->
                Inputs.map(
                    "dishId",
                    r.get("dish_id"),
                    "shopId",
                    r.get("shop_id"),
                    "dishName",
                    r.get("dish_name"),
                    "taste",
                    r.get("taste"),
                    "quantity",
                    r.get("quantity"),
                    "unitPrice",
                    Money.yuan(r.get("price_cents")),
                    "stock",
                    r.get("stock"),
                    "onSale",
                    Db.n(r, "on_sale") == 1,
                    "subtotal",
                    Money.yuan(Math.multiplyExact(Db.n(r, "price_cents"), Db.n(r, "quantity")))))
        .toList();
  }

  public void clear(long customer) {
    db.update("DELETE FROM cart_items WHERE customer_id=?", customer);
  }

  public void insert(long customer, long shop, long dish, String taste, long qty, long now) {
    db.update(
        "INSERT INTO cart_items(customer_id,shop_id,dish_id,taste,quantity,create_time,update_time)"
            + " VALUES(?,?,?,?,?,?,?)",
        customer,
        shop,
        dish,
        taste,
        qty,
        now,
        now);
  }
}
