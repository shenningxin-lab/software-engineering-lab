package com.snx.takeaway.delivery;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import com.snx.takeaway.idempotency.IdempotencyService;
import com.snx.takeaway.order.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class DeliveryService {
  private final DeliveryRepository repo;
  private final OrderRepository orders;
  private final OrderService orderService;
  private final SqliteTransactions tx;
  private final IdempotencyService idem;
  private final AuditRepository audit;
  private final java.time.Clock clock;

  public DeliveryService(
      DeliveryRepository repo,
      OrderRepository orders,
      OrderService orderService,
      SqliteTransactions tx,
      IdempotencyService idem,
      AuditRepository audit,
      java.time.Clock clock) {
    this.repo = repo;
    this.orders = orders;
    this.orderService = orderService;
    this.tx = tx;
    this.idem = idem;
    this.audit = audit;
    this.clock = clock;
  }

  public Object couriers(LoginPrincipal p) {
    p.require("MERCHANT", "ADMIN");
    return repo.couriers();
  }

  public Object tasks(LoginPrincipal p, Map<String, String> q) {
    p.require("COURIER");
    return repo.list(p.id(), q);
  }

  public Object dispatch(LoginPrincipal p, String no, Map<String, Object> b, String key) {
    p.require("MERCHANT");
    String normalized = Inputs.key(key);
    return tx.write(
        () -> {
          var o = orders.raw(no);
          p.shop(Db.n(o, "shop_id"));
          return idem.execute(
              "dispatch:" + p.shopId() + ":" + no + ":" + normalized,
              b,
              null,
              () -> {
                OrderRules.status(o, "PENDING_DELIVERY");
                long id = Db.n(o, "id"), courier = Inputs.id(b, "courierId");
                if (repo.exists(id)) throw BusinessException.conflict();
                BusinessException.require(
                    repo.courierEnabled(courier), 422, "COURIER_UNAVAILABLE", "配送员不存在或已停用");
                long task = repo.assign(id, courier, clock.millis());
                audit.record(p, "DISPATCH", "ORDER", no, "指派配送员 " + courier);
                return repo.view(task);
              });
        });
  }

  public Object action(LoginPrincipal p, long id, String action, Map<String, Object> b) {
    p.require("COURIER");
    return tx.write(
        () -> {
          var task = repo.raw(id);
          if (Db.n(task, "courier_id") != p.id()) throw BusinessException.forbidden();
          var order = orders.byId(Db.n(task, "order_id"));
          switch (action) {
            case "pickup" -> {
              OrderRules.status(order, "PENDING_DELIVERY");
              if (!"ASSIGNED".equals(task.get("status"))) throw BusinessException.conflict();
              orders.transition(
                  Db.n(order, "id"), "PENDING_DELIVERY", "DELIVERING", clock.millis());
              repo.transition(id, "ASSIGNED", "DELIVERING", clock.millis());
              audit.record(p, "PICKUP", "ORDER", order.get("order_no"), "确认取餐");
            }
            case "deliver" -> {
              OrderRules.status(order, "DELIVERING");
              if (!"DELIVERING".equals(task.get("status"))) throw BusinessException.conflict();
              orders.transition(Db.n(order, "id"), "DELIVERING", "COMPLETED", clock.millis());
              repo.transition(id, "DELIVERING", "COMPLETED", clock.millis());
              audit.record(p, "DELIVER", "ORDER", order.get("order_no"), "确认送达");
            }
            case "fail" -> {
              OrderRules.status(order, "DELIVERING");
              if (!"DELIVERING".equals(task.get("status"))) throw BusinessException.conflict();
              orderService.cancelInTransaction(p, order, Cancellation.requested(p, order, b));
            }
            default -> throw BusinessException.missing();
          }
          return repo.view(id);
        });
  }
}
