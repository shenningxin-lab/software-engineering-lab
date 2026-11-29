package com.snx.takeaway.delivery;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryRepository {
  private final Db db;

  public DeliveryRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> raw(long id) {
    return db.one("SELECT * FROM delivery_tasks WHERE id=?", id);
  }

  public boolean exists(long order) {
    return db.count("SELECT COUNT(*) FROM delivery_tasks WHERE order_id=?", order) > 0;
  }

  public boolean courierEnabled(long id) {
    return db.count(
            "SELECT COUNT(*) FROM users WHERE id=? AND role='COURIER' AND status='ENABLED'", id)
        == 1;
  }

  public long assign(long order, long courier, long now) {
    return db.insert(
        "INSERT INTO delivery_tasks(order_id,courier_id,status,assign_time)"
            + " VALUES(?,?,'ASSIGNED',?)",
        order,
        courier,
        now);
  }

  public void cancel(long order, String reason) {
    db.update(
        "UPDATE delivery_tasks SET status='FAILED',fail_reason=? WHERE order_id=? AND status NOT IN"
            + " ('FAILED','COMPLETED')",
        reason,
        order);
  }

  public void transition(long id, String before, String after, long now) {
    String col = after.equals("DELIVERING") ? "pickup_time" : "deliver_time";
    if (db.update(
            "UPDATE delivery_tasks SET status=?," + col + "=? WHERE id=? AND status=?",
            after,
            now,
            id,
            before)
        != 1) throw BusinessException.conflict();
  }

  public Map<String, Object> view(long id) {
    var r =
        db.one(
            "SELECT"
                + " t.*,o.order_no,o.shop_id,o.receiver_name,o.receiver_phone,o.address_detail,o.amount_due_cents,s.name"
                + " shop_name,s.address shop_address,s.phone shop_phone,u.username courier_name"
                + " FROM delivery_tasks t JOIN orders o ON o.id=t.order_id JOIN shops s ON"
                + " s.id=o.shop_id JOIN users u ON u.id=t.courier_id WHERE t.id=?",
            id);
    return Inputs.map(
        "id",
        r.get("id"),
        "orderId",
        r.get("order_id"),
        "orderNo",
        r.get("order_no"),
        "courierId",
        r.get("courier_id"),
        "courierName",
        r.get("courier_name"),
        "status",
        r.get("status"),
        "shopId",
        r.get("shop_id"),
        "shopName",
        r.get("shop_name"),
        "shopAddress",
        r.get("shop_address"),
        "shopPhone",
        r.get("shop_phone"),
        "receiverName",
        r.get("receiver_name"),
        "receiverPhone",
        r.get("receiver_phone"),
        "deliveryAddress",
        r.get("address_detail"),
        "amountDue",
        Money.yuan(r.get("amount_due_cents")),
        "assignTime",
        Times.iso(r.get("assign_time")),
        "pickupTime",
        Times.iso(r.get("pickup_time")),
        "deliverTime",
        Times.iso(r.get("deliver_time")),
        "failReason",
        r.get("fail_reason"));
  }

  public Object list(long courier, Map<String, String> q) {
    String from = "FROM delivery_tasks WHERE courier_id=?";
    var args = new ArrayList<Object>();
    args.add(courier);
    if (q.containsKey("status") && !q.get("status").isBlank()) {
      from += " AND status=?";
      args.add(Inputs.choice(q.get("status"), "ASSIGNED", "DELIVERING", "COMPLETED", "FAILED"));
    }
    var page = db.page("SELECT *", from, args, q, "assign_time DESC,id DESC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    page.put("items", rows.stream().map(r -> view(Db.n(r, "id"))).toList());
    return page;
  }

  public List<Map<String, Object>> couriers() {
    return db
        .list(
            "SELECT id,username,phone,role,status,create_time FROM users WHERE role='COURIER' AND"
                + " status='ENABLED' ORDER BY id")
        .stream()
        .map(
            r ->
                Inputs.map(
                    "id",
                    r.get("id"),
                    "username",
                    r.get("username"),
                    "phone",
                    r.get("phone"),
                    "role",
                    r.get("role"),
                    "status",
                    r.get("status"),
                    "shopId",
                    null,
                    "createTime",
                    Times.iso(r.get("create_time"))))
        .toList();
  }
}
