package com.snx.takeaway.order;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.auth.*;
import com.snx.takeaway.cart.*;
import com.snx.takeaway.common.*;
import com.snx.takeaway.delivery.DeliveryRepository;
import com.snx.takeaway.dish.InventoryService;
import com.snx.takeaway.idempotency.IdempotencyService;
import com.snx.takeaway.shop.ShopRepository;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class OrderService {
  private final OrderRepository orders;
  private final OrderQueryService queries;
  private final CartRepository carts;
  private final CartService cartService;
  private final ShopRepository shops;
  private final InventoryService inventory;
  private final DeliveryRepository delivery;
  private final IdempotencyService idem;
  private final AuditRepository audit;
  private final SqliteTransactions tx;
  private final java.time.Clock clock;
  private final Json json;
  private final TokenService tokens;

  public OrderService(
      OrderRepository orders,
      OrderQueryService queries,
      CartRepository carts,
      CartService cartService,
      ShopRepository shops,
      InventoryService inventory,
      DeliveryRepository delivery,
      IdempotencyService idem,
      AuditRepository audit,
      SqliteTransactions tx,
      java.time.Clock clock,
      Json json,
      TokenService tokens) {
    this.orders = orders;
    this.queries = queries;
    this.carts = carts;
    this.cartService = cartService;
    this.shops = shops;
    this.inventory = inventory;
    this.delivery = delivery;
    this.idem = idem;
    this.audit = audit;
    this.tx = tx;
    this.clock = clock;
    this.json = json;
    this.tokens = tokens;
  }

  private record Checkout(
      List<Map<String, Object>> items,
      long shop,
      long amount,
      long fee,
      Map<String, Object> address) {}

  private Checkout checkout(LoginPrincipal p, Map<String, Object> b) {
    var items = carts.raw(p.id());
    BusinessException.require(!items.isEmpty(), 422, "CART_EMPTY", "购物车为空，请先选择菜品");
    long shop = Db.n(items.getFirst(), "shop_id");
    var store = shops.raw(shop);
    BusinessException.require(
        "OPEN".equals(store.get("status")), 422, "SHOP_CLOSED", "店铺休息中，暂时不能下单");
    Map<String, Object> address = new LinkedHashMap<>(Inputs.object(b, "address"));
    for (String key : List.of("receiverName", "receiverPhone", "detail")) {
      Object value = address.get(key);
      BusinessException.require(
          value instanceof String s && !s.isBlank(), 422, "ADDRESS_INVALID", "请完整填写收货人、电话和详细地址");
    }
    // 课程演示版只收集文字地址；坐标由店铺内部快照补齐，不要求顾客填写，也暂不做距离校验。
    address.put("longitude", ((Number) store.get("longitude")).doubleValue());
    address.put("latitude", ((Number) store.get("latitude")).doubleValue());
    Map<Long, Long> quantities = new LinkedHashMap<>();
    long amount = 0;
    for (var item : items) {
      BusinessException.require(
          Db.n(item, "shop_id") == shop, 422, "CART_MULTI_SHOP", "购物车包含不同店铺商品");
      BusinessException.require(
          Db.n(item, "on_sale") == 1, 422, "DISH_NOT_AVAILABLE", "商品已停售，请移除后重试");
      cartService.validateTaste(item, (String) item.get("taste"));
      quantities.merge(Db.n(item, "dish_id"), Db.n(item, "quantity"), Long::sum);
      amount =
          Math.addExact(
              amount, Math.multiplyExact(Db.n(item, "price_cents"), Db.n(item, "quantity")));
    }
    for (var item : items)
      BusinessException.require(
          quantities.get(Db.n(item, "dish_id")) <= Db.n(item, "stock"),
          422,
          "INSUFFICIENT_STOCK",
          "库存不足，请调整数量");
    return new Checkout(
        items, shop, amount, orders.config("delivery_fee_cents"), new LinkedHashMap<>(address));
  }

  private String quoteContent(LoginPrincipal p, Checkout c, Map<String, Object> b, long expires) {
    return json.write(
        Inputs.map(
            "customerId",
            p.id(),
            "items",
            c.items.stream()
                .map(
                    i ->
                        Inputs.map(
                            "dishId",
                            i.get("dish_id"),
                            "taste",
                            i.get("taste"),
                            "quantity",
                            i.get("quantity"),
                            "priceCents",
                            i.get("price_cents")))
                .toList(),
            "fee",
            c.fee,
            "address",
            c.address,
            "remark",
            b.get("remark"),
            "expires",
            expires));
  }

  public Object quote(LoginPrincipal p, Map<String, Object> b) {
    p.require("CUSTOMER");
    return tx.write(
        () -> {
          var c = checkout(p, b);
          long expires = clock.millis() + 300000;
          String content = quoteContent(p, c, b, expires);
          return Inputs.map(
              "items",
              carts.view(p.id()),
              "itemsAmount",
              Money.yuan(c.amount),
              "deliveryFee",
              Money.yuan(c.fee),
              "amountDue",
              Money.yuan(c.amount + c.fee),
              "expiresAt",
              Times.iso(expires),
              "quoteToken",
              expires + "." + tokens.sign(content));
        });
  }

  public Object create(LoginPrincipal p, Map<String, Object> b, String key) {
    p.require("CUSTOMER");
    String scope = "order:" + p.id() + ":" + Inputs.key(key);
    var request =
        Inputs.map(
            "address",
            b.get("address"),
            "remark",
            b.get("remark"),
            "quoteToken",
            b.get("quoteToken"));
    return tx.write(
        () ->
            idem.execute(
                scope,
                request,
                () -> carts.view(p.id()),
                () -> {
                  var c = checkout(p, b);
                  if (b.containsKey("quoteToken")) {
                    String quote = Inputs.text(b, "quoteToken");
                    String[] parts = quote.split("\\.");
                    try {
                      long expires = Long.parseLong(parts[0]);
                      if (parts.length != 2
                          || expires <= clock.millis()
                          || !java.security.MessageDigest.isEqual(
                              tokens
                                  .sign(quoteContent(p, c, b, expires))
                                  .getBytes(java.nio.charset.StandardCharsets.UTF_8),
                              parts[1].getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        throw new Exception();
                    } catch (Exception e) {
                      throw new BusinessException(409, "QUOTE_CHANGED", "价格、购物车或地址已变化，请重新确认结算");
                    }
                  }
                  String no = "O" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
                  long id =
                      orders.create(
                          no,
                          p.id(),
                          c.shop,
                          c.amount,
                          c.fee,
                          c.address,
                          Inputs.optional(b, "remark"),
                          clock.millis());
                  Map<Long, Long> quantities = new LinkedHashMap<>();
                  for (var item : c.items) {
                    orders.addItem(id, c.shop, item);
                    quantities.merge(Db.n(item, "dish_id"), Db.n(item, "quantity"), Long::sum);
                  }
                  inventory.deduct(id, c.shop, quantities);
                  carts.clear(p.id());
                  audit.record(p, "CREATE_ORDER", "ORDER", no, "创建订单，商品金额与配送费已保存快照");
                  return queries.view(orders.byId(id), true, p);
                }));
  }

  public Object action(LoginPrincipal p, String no, String action) {
    return tx.write(
        () -> {
          var order = orders.raw(no);
          String before, after, operation;
          switch (action) {
            case "pay" -> {
              p.require("CUSTOMER");
              OrderRules.access(p, order);
              before = "PENDING_PAYMENT";
              after = "PENDING_ACCEPT";
              operation = "PAY";
            }
            case "accept" -> {
              p.shop(Db.n(order, "shop_id"));
              before = "PENDING_ACCEPT";
              after = "COOKING";
              operation = "ACCEPT";
            }
            case "complete-cooking" -> {
              p.shop(Db.n(order, "shop_id"));
              before = "COOKING";
              after = "PENDING_DELIVERY";
              operation = "COOK_DONE";
            }
            default -> throw BusinessException.missing();
          }
          OrderRules.status(order, before);
          orders.transition(Db.n(order, "id"), before, after, clock.millis());
          audit.record(p, operation, "ORDER", no, action);
          return queries.view(orders.raw(no), true, p);
        });
  }

  public Object cancel(LoginPrincipal p, String no, Map<String, Object> b) {
    return tx.write(
        () -> {
          var order = orders.raw(no);
          OrderRules.cancel(p, order);
          cancelInTransaction(p, order, Cancellation.requested(p, order, b));
          return queries.view(orders.raw(no), true, p);
        });
  }

  public void cancelInTransaction(
      LoginPrincipal actor, Map<String, Object> order, Cancellation cancellation) {
    String reason = cancellation.reason();
    long id = Db.n(order, "id");
    String before = (String) order.get("status");
    if (Set.of("CANCELLED", "COMPLETED").contains(before)) throw BusinessException.conflict();
    orders.cancel(id, before, cancellation, clock.millis());
    inventory.cancel(id, Db.n(order, "shop_id"), orders.quantities(id), OrderRules.restore(before));
    delivery.cancel(id, reason);
    audit.record(
        actor,
        actor != null && actor.role().equals("COURIER") ? "DELIVER_FAIL" : "CANCEL",
        "ORDER",
        order.get("order_no"),
        reason);
  }

  public void expire() {
    for (var candidate : orders.overdue(clock.millis()))
      tx.run(
          () -> {
            var order = orders.byId(Db.n(candidate, "id"));
            String state = (String) order.get("status");
            boolean unpaid =
                state.equals("PENDING_PAYMENT")
                    && Db.n(order, "create_time") + orders.config("payment_timeout_minutes") * 60000
                        <= clock.millis();
            boolean unaccepted =
                state.equals("PENDING_ACCEPT")
                    && Db.n(order, "pay_time") + orders.config("accept_timeout_minutes") * 60000
                        <= clock.millis();
            if (unpaid || unaccepted)
              cancelInTransaction(null, order, Cancellation.timeout(unpaid));
          });
  }
}
