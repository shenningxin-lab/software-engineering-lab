package com.snx.takeaway.dish;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class DishRepository {
  private final Db db;
  private final Json json;

  public DishRepository(Db db, Json json) {
    this.db = db;
    this.json = json;
  }

  public Map<String, Object> raw(long id) {
    return db.one("SELECT * FROM dishes WHERE id=?", id);
  }

  public Map<String, Object> view(long id) {
    return view(raw(id));
  }

  public Map<String, Object> view(Map<String, Object> r) {
    return Inputs.map(
        "id",
        r.get("id"),
        "shopId",
        r.get("shop_id"),
        "category",
        r.get("category"),
        "name",
        r.get("name"),
        "price",
        Money.yuan(r.get("price_cents")),
        "stock",
        r.get("stock"),
        "tastes",
        json.read((String) r.get("tastes_json")),
        "onSale",
        Db.n(r, "on_sale") == 1,
        "imageUrl",
        r.get("image_url"),
        "soldOut",
        Db.n(r, "on_sale") == 0 || Db.n(r, "stock") == 0,
        "createTime",
        Times.iso(r.get("create_time")),
        "updateTime",
        Times.iso(r.get("update_time")));
  }

  public long insert(
      long shop, Map<String, Object> b, long cents, long stock, String tastes, long now) {
    return db.insert(
        "INSERT INTO"
            + " dishes(shop_id,category,name,price_cents,stock,tastes_json,image_url,create_time,update_time)"
            + " VALUES(?,?,?,?,?,?,?,?,?)",
        shop,
        Inputs.text(b, "category"),
        Inputs.text(b, "name"),
        cents,
        stock,
        tastes,
        Inputs.optional(b, "imageUrl"),
        now,
        now);
  }

  public void update(long id, Map<String, Object> fields, long now) {
    fields.forEach(
        (k, v) -> {
          if (!Set.of("category", "name", "price_cents", "tastes_json", "image_url", "on_sale")
              .contains(k)) throw new IllegalArgumentException();
          db.update("UPDATE dishes SET " + k + "=?,update_time=? WHERE id=?", v, now, id);
        });
  }

  public boolean adjust(long id, long delta, long now) {
    return db.update(
            "UPDATE dishes SET stock=stock+?,update_time=? WHERE id=? AND stock+?>=0",
            delta,
            now,
            id,
            delta)
        == 1;
  }

  public Map<String, Object> list(long shop, boolean customer, Map<String, String> q) {
    String from = "FROM dishes WHERE shop_id=?";
    var args = new ArrayList<Object>();
    args.add(shop);
    if (customer) from += " AND on_sale=1";
    else if (q.containsKey("onSale")) {
      if (!Set.of("true", "false").contains(q.get("onSale")))
        throw BusinessException.bad("onSale 须为布尔值");
      from += " AND on_sale=?";
      args.add(q.get("onSale").equals("true") ? 1 : 0);
    }
    for (String k : List.of("category", "keyword"))
      if (q.containsKey(k) && !q.get(k).isBlank()) {
        from += k.equals("category") ? " AND category=?" : " AND name LIKE ?";
        args.add(k.equals("category") ? q.get(k) : "%" + q.get(k) + "%");
      }
    var page = db.page("SELECT *", from, args, q, "id ASC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    page.put("items", rows.stream().map(this::view).toList());
    return page;
  }
}
