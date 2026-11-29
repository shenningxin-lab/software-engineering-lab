package com.snx.takeaway.order;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class OrderQueryService {
  private final OrderRepository repo;

  public OrderQueryService(OrderRepository repo) {
    this.repo = repo;
  }

  public Map<String, Object> detail(LoginPrincipal p, String no) {
    var row = repo.raw(no);
    OrderRules.access(p, row);
    return view(row, true, p);
  }

  public Map<String, Object> view(Map<String, Object> r, boolean details, LoginPrincipal viewer) {
    var names = repo.names(r);
    var out =
        Inputs.map(
            "id",
            r.get("id"),
            "orderNo",
            r.get("order_no"),
            "customerId",
            r.get("customer_id"),
            "customerName",
            names.get("customer_name"),
            "shopId",
            r.get("shop_id"),
            "shopName",
            names.get("shop_name"),
            "status",
            r.get("status"),
            "itemsAmount",
            Money.yuan(r.get("items_amount_cents")),
            "deliveryFee",
            Money.yuan(r.get("delivery_fee_cents")),
            "amountDue",
            Money.yuan(r.get("amount_due_cents")),
            "address",
            Inputs.map(
                "receiverName",
                r.get("receiver_name"),
                "receiverPhone",
                r.get("receiver_phone"),
                "detail",
                r.get("address_detail"),
                "longitude",
                r.get("address_longitude"),
                "latitude",
                r.get("address_latitude")),
            "remark",
            r.get("remark"),
            "refundStatus",
            r.get("refund_status"),
            "refundAmount",
            Money.yuan(r.get("refund_amount_cents")),
            "refundReason",
            r.get("refund_reason"),
            "cancelReason",
            r.get("cancel_reason"),
            "cancelSource",
            r.get("cancel_source"),
            "cancelActorId",
            viewer.role().equals("CUSTOMER") ? null : r.get("cancel_actor_id"),
            "cancelActorRole",
            r.get("cancel_actor_role"),
            "cancelActorName",
            viewer.role().equals("CUSTOMER") ? null : r.get("cancel_actor_name"),
            "cancelReasonCode",
            r.get("cancel_reason_code"),
            "cancelReasonLabel",
            r.get("cancel_reason_label"),
            "cancelNote",
            r.get("cancel_note"));
    for (String[] pair :
        new String[][] {
          {"createTime", "create_time"},
          {"payTime", "pay_time"},
          {"finishTime", "finish_time"},
          {"cancelTime", "cancel_time"},
          {"refundTime", "refund_time"}
        }) out.put(pair[0], Times.iso(r.get(pair[1])));
    out.put("deliveryTaskId", names.get("delivery_task_id"));
    out.put(
        "items",
        details
            ? repo.items(Db.n(r, "id")).stream()
                .map(
                    i ->
                        Inputs.map(
                            "dishId",
                            i.get("dish_id"),
                            "dishName",
                            i.get("dish_name"),
                            "taste",
                            i.get("taste"),
                            "quantity",
                            i.get("quantity"),
                            "unitPrice",
                            Money.yuan(i.get("unit_price_cents")),
                            "subtotal",
                            Money.yuan(i.get("subtotal_cents"))))
                .toList()
            : List.of());
    return out;
  }

  public Object list(LoginPrincipal p, Map<String, String> q) {
    var args = new ArrayList<Object>();
    String from = scope(p, args);
    if (q.containsKey("shopId")) {
      p.require("ADMIN");
      from += " AND o.shop_id=?";
      args.add(Inputs.id(q, "shopId"));
    }
    if (q.containsKey("status") && !q.get("status").isBlank()) {
      Inputs.choice(
          q.get("status"),
          Arrays.stream(OrderStatus.values()).map(Enum::name).toArray(String[]::new));
      from += " AND o.status=?";
      args.add(q.get("status"));
    }
    if (q.containsKey("statusGroup") && !q.get("statusGroup").isBlank()) {
      Inputs.choice(q.get("statusGroup"), "IN_PROGRESS");
      if (q.containsKey("status") && !q.get("status").isBlank())
        throw BusinessException.bad("status 与 statusGroup 不能同时使用");
      from += " AND o.status IN ('PENDING_ACCEPT','COOKING','PENDING_DELIVERY','DELIVERING')";
    }
    if (q.containsKey("refundStatus") && !q.get("refundStatus").isBlank()) {
      from += " AND o.refund_status=?";
      args.add(Inputs.choice(q.get("refundStatus"), "NONE", "PENDING", "SUCCESS", "FAILED"));
    }
    if (q.containsKey("orderNo") && !q.get("orderNo").isBlank()) {
      from += " AND o.order_no=?";
      args.add(q.get("orderNo"));
    }
    for (String k : List.of("startTime", "endTime"))
      if (q.containsKey(k) && !q.get(k).isBlank()) {
        from += k.equals("startTime") ? " AND o.create_time>=?" : " AND o.create_time<=?";
        args.add(Times.instant(q.get(k)));
      }
    String sort = q.getOrDefault("sort", "-createTime");
    if (!Set.of("-createTime", "createTime").contains(sort))
      throw BusinessException.bad("sort 仅支持 createTime/-createTime");
    var page =
        repo.page(
            from,
            args,
            q,
            "o.create_time " + (sort.startsWith("-") ? "DESC" : "ASC") + ",o.id DESC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    var items = repo.itemsFor(rows);
    page.put(
        "items",
        rows.stream()
            .map(
                o -> {
                  var result = view(o, false, p);
                  result.put(
                      "items",
                      items.getOrDefault(Db.n(o, "id"), List.of()).stream()
                          .map(
                              i ->
                                  Inputs.map(
                                      "dishId",
                                      i.get("dish_id"),
                                      "dishName",
                                      i.get("dish_name"),
                                      "taste",
                                      i.get("taste"),
                                      "quantity",
                                      i.get("quantity"),
                                      "unitPrice",
                                      Money.yuan(i.get("unit_price_cents")),
                                      "subtotal",
                                      Money.yuan(i.get("subtotal_cents"))))
                          .toList());
                  return result;
                })
            .toList());
    return page;
  }

  public Map<String, Object> summary(LoginPrincipal p) {
    var args = new ArrayList<Object>();
    return repo.summary(scope(p, args), args);
  }

  private String scope(LoginPrincipal p, List<Object> args) {
    p.require("CUSTOMER", "MERCHANT", "ADMIN");
    String from = "FROM orders o WHERE 1=1";
    if (p.role().equals("CUSTOMER")) {
      from += " AND o.customer_id=?";
      args.add(p.id());
    }
    if (p.role().equals("MERCHANT")) {
      from += " AND o.shop_id=?";
      args.add(p.shopId());
    }
    return from;
  }
}
