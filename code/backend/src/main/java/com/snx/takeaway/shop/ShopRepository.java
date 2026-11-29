package com.snx.takeaway.shop;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class ShopRepository {
  private static final String VIEW_SELECT =
      "SELECT shops.*,(SELECT image_url FROM dishes WHERE shop_id=shops.id AND on_sale=1"
          + " AND image_url IS NOT NULL AND TRIM(image_url)<>'' ORDER BY RANDOM() LIMIT 1)"
          + " AS cover_image_url";
  private final Db db;

  public ShopRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> raw(long id) {
    return db.one("SELECT * FROM shops WHERE id=?", id);
  }

  public Map<String, Object> view(long id) {
    return view(db.one(VIEW_SELECT + " FROM shops WHERE shops.id=?", id));
  }

  public Map<String, Object> view(Map<String, Object> r) {
    return Inputs.map(
        "id",
        r.get("id"),
        "merchantId",
        r.get("merchant_id"),
        "name",
        r.get("name"),
        "address",
        r.get("address"),
        "phone",
        r.get("phone"),
        "status",
        r.get("status"),
        "coverImageUrl",
        r.get("cover_image_url"),
        "longitude",
        r.get("longitude"),
        "latitude",
        r.get("latitude"),
        "deliveryRangeKm",
        r.get("delivery_range_km"),
        "createTime",
        Times.iso(r.get("create_time")));
  }

  public void update(long id, Map<String, Object> fields) {
    fields.forEach(
        (key, value) -> {
          if (!Set.of(
                  "name",
                  "address",
                  "phone",
                  "status",
                  "longitude",
                  "latitude",
                  "delivery_range_km")
              .contains(key)) throw new IllegalArgumentException();
          db.update("UPDATE shops SET " + key + "=? WHERE id=?", value, id);
        });
  }

  public Map<String, Object> list(Map<String, String> q) {
    String from = "FROM shops WHERE 1=1";
    var args = new ArrayList<Object>();
    if (!"true".equals(q.get("includeClosed"))) from += " AND status='OPEN'";
    if (q.containsKey("keyword")) {
      from += " AND name LIKE ?";
      args.add("%" + q.get("keyword") + "%");
    }
    var page = db.page(VIEW_SELECT, from, args, q, "id DESC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    page.put("items", rows.stream().map(this::view).toList());
    return page;
  }
}
