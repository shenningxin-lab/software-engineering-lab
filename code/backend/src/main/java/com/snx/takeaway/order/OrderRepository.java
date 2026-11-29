package com.snx.takeaway.order;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class OrderRepository {
  private final Db db;

  public OrderRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> raw(String no) {
    return db.one("SELECT * FROM orders WHERE order_no=?", no);
  }

  public Map<String, Object> byId(long id) {
    return db.one("SELECT * FROM orders WHERE id=?", id);
  }

  public List<Map<String, Object>> items(long id) {
    return db.list("SELECT * FROM order_items WHERE order_id=? ORDER BY id", id);
  }

  public Map<Long, List<Map<String, Object>>> itemsFor(List<Map<String, Object>> orders) {
    Map<Long, List<Map<String, Object>>> result = new LinkedHashMap<>();
    if (orders.isEmpty()) return result;
    var ids = orders.stream().map(o -> o.get("id")).toArray();
    String slots = String.join(",", Collections.nCopies(ids.length, "?"));
    for (var item :
        db.list("SELECT * FROM order_items WHERE order_id IN (" + slots + ") ORDER BY id", ids))
      result.computeIfAbsent(Db.n(item, "order_id"), k -> new ArrayList<>()).add(item);
    return result;
  }

  public Map<Long, Long> quantities(long id) {
    Map<Long, Long> out = new LinkedHashMap<>();
    for (var r :
        db.list(
            "SELECT dish_id,SUM(quantity) qty FROM order_items WHERE order_id=? GROUP BY dish_id",
            id)) out.put(Db.n(r, "dish_id"), Db.n(r, "qty"));
    return out;
  }

  public long create(
      String no,
      long customer,
      long shop,
      long amount,
      long fee,
      Map<String, Object> address,
      String remark,
      long now) {
    return db.insert(
        "INSERT INTO"
            + " orders(order_no,customer_id,shop_id,items_amount_cents,delivery_fee_cents,amount_due_cents,receiver_name,receiver_phone,address_detail,address_longitude,address_latitude,remark,create_time)"
            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        no,
        customer,
        shop,
        amount,
        fee,
        amount + fee,
        address.get("receiverName"),
        address.get("receiverPhone"),
        address.get("detail"),
        address.get("longitude"),
        address.get("latitude"),
        remark,
        now);
  }

  public void addItem(long order, long shop, Map<String, Object> item) {
    db.update(
        "INSERT INTO"
            + " order_items(order_id,shop_id,dish_id,dish_name,taste,unit_price_cents,quantity,subtotal_cents)"
            + " VALUES(?,?,?,?,?,?,?,?)",
        order,
        shop,
        item.get("dish_id"),
        item.get("dish_name"),
        item.get("taste"),
        item.get("price_cents"),
        item.get("quantity"),
        Math.multiplyExact(Db.n(item, "price_cents"), Db.n(item, "quantity")));
  }

  public void transition(long id, String before, String after, long now) {
    String extra =
        after.equals("PENDING_ACCEPT")
            ? ",pay_time=?"
            : after.equals("COMPLETED") ? ",finish_time=?" : "";
    int changed =
        extra.isEmpty()
            ? db.update("UPDATE orders SET status=? WHERE id=? AND status=?", after, id, before)
            : db.update(
                "UPDATE orders SET status=?" + extra + " WHERE id=? AND status=?",
                after,
                now,
                id,
                before);
    if (changed != 1) throw BusinessException.conflict();
  }

  public void cancel(long id, String before, Cancellation cancellation, long now) {
    if (db.update(
            "UPDATE orders SET"
                + " status='CANCELLED',cancel_reason=?,cancel_time=?,cancel_source=?,cancel_actor_id=?,cancel_actor_role=?,cancel_actor_name=?,cancel_reason_code=?,cancel_reason_label=?,cancel_note=?,refund_status=CASE"
                + " WHEN pay_time IS NOT NULL THEN 'PENDING' ELSE 'NONE' END WHERE id=? AND"
                + " status=?",
            cancellation.reason(),
            now,
            cancellation.source(),
            cancellation.actorId(),
            cancellation.actorRole(),
            cancellation.actorName(),
            cancellation.reasonCode(),
            cancellation.reasonLabel(),
            cancellation.note(),
            id,
            before)
        != 1) throw BusinessException.conflict();
  }

  public long config(String key) {
    return db.config(key);
  }

  public List<Map<String, Object>> overdue(long now) {
    return db.list(
        "SELECT * FROM orders WHERE (status='PENDING_PAYMENT' AND create_time+?<=?) OR"
            + " (status='PENDING_ACCEPT' AND pay_time+?<=?)",
        db.config("payment_timeout_minutes") * 60000,
        now,
        db.config("accept_timeout_minutes") * 60000,
        now);
  }

  public List<Map<String, Object>> pendingRefunds() {
    return db.list("SELECT * FROM orders WHERE refund_status='PENDING' AND status='CANCELLED'");
  }

  public void refundSuccess(long id, long now) {
    db.update(
        "UPDATE orders SET"
            + " refund_status='SUCCESS',refund_amount_cents=amount_due_cents,refund_time=? WHERE"
            + " id=? AND refund_status='PENDING'",
        now,
        id);
  }

  public void refundFailure(long id, long retries, boolean exhausted, String reason) {
    db.update(
        "UPDATE orders SET refund_retry_count=?,refund_status=?,refund_reason=? WHERE id=? AND"
            + " refund_status='PENDING'",
        Math.min(retries, 3),
        exhausted ? "FAILED" : "PENDING",
        reason,
        id);
  }

  public void retryRefund(long id) {
    if (db.update(
            "UPDATE orders SET refund_status='PENDING',refund_retry_count=0 WHERE id=? AND"
                + " refund_status='FAILED' AND status='CANCELLED' AND pay_time IS NOT NULL",
            id)
        != 1) throw BusinessException.conflict();
  }

  public Map<String, Object> page(
      String from, List<Object> args, Map<String, String> q, String sort) {
    return db.page("SELECT o.*", from, args, q, sort);
  }

  public Map<String, Object> summary(String from, List<Object> args) {
    return db.one(
        "SELECT COUNT(*) total, COALESCE(SUM(CASE WHEN o.status='PENDING_PAYMENT' THEN 1 ELSE 0"
            + " END),0) pendingPayment, COALESCE(SUM(CASE WHEN o.status IN"
            + " ('PENDING_ACCEPT','COOKING','PENDING_DELIVERY','DELIVERING') THEN 1 ELSE 0 END),0)"
            + " inProgress, COALESCE(SUM(CASE WHEN o.status='COMPLETED' THEN 1 ELSE 0 END),0)"
            + " completed, COALESCE(SUM(CASE WHEN o.status='CANCELLED' THEN 1 ELSE 0 END),0)"
            + " cancelled, COALESCE(SUM(CASE WHEN o.status='PENDING_DELIVERY' AND NOT EXISTS"
            + " (SELECT 1 FROM delivery_tasks t WHERE t.order_id=o.id) THEN 1 ELSE 0 END),0)"
            + " pendingDispatch "
            + from,
        args.toArray());
  }

  public Map<String, Object> names(Map<String, Object> o) {
    return db.one(
        "SELECT u.username customer_name,s.name shop_name,(SELECT id FROM delivery_tasks WHERE"
            + " order_id=o.id) delivery_task_id FROM orders o JOIN users u ON u.id=o.customer_id"
            + " JOIN shops s ON s.id=o.shop_id WHERE o.id=?",
        o.get("id"));
  }
}
