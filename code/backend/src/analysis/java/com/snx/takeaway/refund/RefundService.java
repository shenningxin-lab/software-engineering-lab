package com.snx.takeaway.refund;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import com.snx.takeaway.order.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class RefundService {
  private final OrderRepository orders;
  private final OrderQueryService queries;
  private final RefundGateway gateway;
  private final SqliteTransactions tx;
  private final AuditRepository audit;
  private final java.time.Clock clock;
  private final Map<Long, Long> nextAttempt = new ConcurrentHashMap<>();

  public RefundService(
      OrderRepository orders,
      OrderQueryService queries,
      RefundGateway gateway,
      SqliteTransactions tx,
      AuditRepository audit,
      java.time.Clock clock) {
    this.orders = orders;
    this.queries = queries;
    this.gateway = gateway;
    this.tx = tx;
    this.audit = audit;
    this.clock = clock;
  }

  public Object retry(LoginPrincipal p, String no) {
    p.require("ADMIN");
    return tx.write(
        () -> {
          var o = orders.raw(no);
          orders.retryRefund(Db.n(o, "id"));
          nextAttempt.remove(Db.n(o, "id"));
          audit.record(p, "REFUND_RETRY", "ORDER", no, "管理员重试退款");
          return queries.view(orders.raw(no), true, p);
        });
  }

  public void process() {
    for (var order : orders.pendingRefunds()) {
      long id = Db.n(order, "id");
      synchronized (Long.valueOf(id)) {
      if (nextAttempt.getOrDefault(id, 0L) > clock.millis()) continue;
      boolean ok;
      try {
        ok = gateway.refund((String) order.get("order_no"), Db.n(order, "amount_due_cents"));
      } catch (RuntimeException e) {
        ok = false;
      }
      boolean success = ok;
      tx.run(
          () -> {
            var latest = orders.byId(id);
            if (!"PENDING".equals(latest.get("refund_status"))) return;
            if (success) {
              orders.refundSuccess(id, clock.millis());
              nextAttempt.remove(id);
              audit.record(null, "REFUND", "ORDER", latest.get("order_no"), "全额退款成功");
            } else {
              long count = Db.n(latest, "refund_retry_count");
              boolean exhausted = count >= 3;
              orders.refundFailure(id, exhausted ? 3 : count + 1, exhausted, "模拟退款失败");
              if (exhausted) nextAttempt.remove(id);
              else nextAttempt.put(id, clock.millis() + (1L << count) * 1000);
              audit.record(
                  null,
                  "REFUND",
                  "ORDER",
                  latest.get("order_no"),
                  exhausted ? "自动重试耗尽" : "退款失败，等待自动重试");
            }
          });
      }
    }
  }
}
