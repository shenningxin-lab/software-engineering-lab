package com.snx.takeaway.order;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import java.util.*;

/** Cancellation facts only: state, inventory and refund rules remain in their existing services. */
public record Cancellation(
    String source,
    Long actorId,
    String actorRole,
    String actorName,
    String reasonCode,
    String reasonLabel,
    String note) {
  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("PLAN_CHANGED", "计划有变"),
          Map.entry("WRONG_ADDRESS", "收货信息有误"),
          Map.entry("REORDER", "重新下单"),
          Map.entry("OUT_OF_STOCK", "菜品售罄"),
          Map.entry("EQUIPMENT_FAILURE", "设备故障"),
          Map.entry("CANNOT_FULFILL", "无法履约"),
          Map.entry("UNREACHABLE_RECEIVER", "无法联系收货人"),
          Map.entry("ADDRESS_INACCESSIBLE", "收货地址无法进入"),
          Map.entry("FOOD_DAMAGED", "餐品损坏"),
          Map.entry("DELIVERY_BREAKDOWN", "配送途中发生故障"),
          Map.entry("OTHER", "其他原因"));

  public static Cancellation requested(
      LoginPrincipal actor, Map<String, Object> order, Map<String, Object> body) {
    String source =
        switch (actor.role()) {
          case "CUSTOMER" -> "CUSTOMER_CANCELLED";
          case "MERCHANT" ->
              "PENDING_ACCEPT".equals(order.get("status"))
                  ? "MERCHANT_REJECTED"
                  : "MERCHANT_CANCELLED";
          case "COURIER" -> "DELIVERY_FAILED";
          case "ADMIN" -> "PLATFORM_CANCELLED";
          default -> throw BusinessException.forbidden();
        };
    // Source and actor always come from authenticated server context, never request fields.
    String code, label, note;
    if (!body.containsKey("reasonCode")) {
      if (body.containsKey("note")) throw BusinessException.bad("请选择原因");
      note =
          actor.role().equals("CUSTOMER")
              ? Inputs.optional(body, "reason")
              : Inputs.text(body, "reason");
      if (note == null || note.isBlank()) note = "顾客取消";
      code = "LEGACY";
      label = "历史接口填写原因";
    } else {
      code = Inputs.text(body, "reasonCode");
      String[] allowed =
          switch (actor.role()) {
            case "CUSTOMER" -> new String[] {"PLAN_CHANGED", "WRONG_ADDRESS", "REORDER", "OTHER"};
            case "MERCHANT" ->
                new String[] {"OUT_OF_STOCK", "EQUIPMENT_FAILURE", "CANNOT_FULFILL", "OTHER"};
            case "COURIER" ->
                new String[] {
                  "UNREACHABLE_RECEIVER",
                  "ADDRESS_INACCESSIBLE",
                  "FOOD_DAMAGED",
                  "DELIVERY_BREAKDOWN",
                  "OTHER"
                };
            default -> new String[] {"CANNOT_FULFILL", "OTHER"};
          };
      Inputs.choice(code, allowed);
      label = LABELS.get(code);
      note = Inputs.optional(body, "note");
      note = note == null ? null : note.trim();
      if ("OTHER".equals(code) && (note == null || note.isBlank()))
        throw BusinessException.bad("选择其他原因时请填写补充说明");
    }
    if (note != null && note.length() > 500) throw BusinessException.bad("补充说明不能超过500字");
    return new Cancellation(source, actor.id(), actor.role(), actor.username(), code, label, note);
  }

  public static Cancellation timeout(boolean unpaid) {
    String code = unpaid ? "PAYMENT_TIMEOUT" : "ACCEPT_TIMEOUT";
    return new Cancellation(
        code, null, "SYSTEM", "系统", code, unpaid ? "付款超时自动取消" : "接单超时自动取消", null);
  }

  public String reason() {
    if ("LEGACY".equals(reasonCode)) return note;
    return reasonLabel + (note == null || note.isBlank() ? "" : "：" + note);
  }
}
