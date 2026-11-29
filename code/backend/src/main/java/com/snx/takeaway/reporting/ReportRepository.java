package com.snx.takeaway.reporting;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class ReportRepository {
  private final Db db;

  public ReportRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> completed(long shop, long start, long end) {
    return db.one(
        "SELECT COALESCE(SUM(amount_due_cents),0) amount,COUNT(*) count FROM orders WHERE shop_id=?"
            + " AND status='COMPLETED' AND finish_time>=? AND finish_time<?",
        shop,
        start,
        end);
  }

  public Map<String, Object> refunds(long shop, long start, long end) {
    return db.one(
        "SELECT COALESCE(SUM(refund_amount_cents),0) amount,COUNT(*) count FROM orders WHERE"
            + " shop_id=? AND refund_status='SUCCESS' AND refund_time>=? AND refund_time<?",
        shop,
        start,
        end);
  }

  public List<Map<String, Object>> finished(long shop, long start, long end) {
    return db.list(
        "SELECT amount_due_cents,finish_time FROM orders WHERE shop_id=? AND status='COMPLETED' AND"
            + " finish_time>=? AND finish_time<? ORDER BY finish_time",
        shop,
        start,
        end);
  }

  public Object overview() {
    var out = new LinkedHashMap<String, Object>();
    for (String role : List.of("CUSTOMER", "MERCHANT", "COURIER"))
      out.put(
          role.toLowerCase() + "Count", db.count("SELECT COUNT(*) FROM users WHERE role=?", role));
    out.put("orderCount", db.count("SELECT COUNT(*) FROM orders"));
    out.put(
        "completedOrderCount", db.count("SELECT COUNT(*) FROM orders WHERE status='COMPLETED'"));
    out.put(
        "turnoverAmount",
        Money.yuan(
            db.count(
                "SELECT COALESCE(SUM(amount_due_cents),0) FROM orders WHERE status='COMPLETED'")));
    out.put(
        "refundAmount",
        Money.yuan(
            db.count(
                "SELECT COALESCE(SUM(refund_amount_cents),0) FROM orders WHERE"
                    + " refund_status='SUCCESS'")));
    return out;
  }

  public Object logs(Map<String, String> q) {
    String from = "FROM operation_logs WHERE 1=1";
    var args = new ArrayList<Object>();
    for (String[] f :
        new String[][] {
          {"operatorId", "operator_id"},
          {"operationType", "operation_type"},
          {"targetType", "target_type"}
        })
      if (q.containsKey(f[0]) && !q.get(f[0]).isBlank()) {
        from += " AND " + f[1] + "=?";
        args.add(q.get(f[0]));
      }
    for (String k : List.of("startTime", "endTime"))
      if (q.containsKey(k) && !q.get(k).isBlank()) {
        from += k.equals("startTime") ? " AND create_time>=?" : " AND create_time<=?";
        args.add(Times.instant(q.get(k)));
      }
    var page = db.page("SELECT *", from, args, q, "id DESC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    page.put(
        "items",
        rows.stream()
            .map(
                r ->
                    Inputs.map(
                        "id",
                        r.get("id"),
                        "operatorId",
                        r.get("operator_id"),
                        "operatorName",
                        r.get("operator_name"),
                        "role",
                        r.get("role"),
                        "operationType",
                        r.get("operation_type"),
                        "targetType",
                        r.get("target_type"),
                        "targetId",
                        r.get("target_id"),
                        "content",
                        r.get("content"),
                        "createTime",
                        Times.iso(r.get("create_time"))))
            .toList());
    return page;
  }
}
