package com.snx.takeaway.dish;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class InventoryService {
  private final DishRepository dishes;
  private final StockMovementRepository moves;
  private final java.time.Clock clock;

  public InventoryService(
      DishRepository dishes, StockMovementRepository moves, java.time.Clock clock) {
    this.dishes = dishes;
    this.moves = moves;
    this.clock = clock;
  }

  public void adjust(long shop, long dish, long delta, String scope) {
    change(dish, delta);
    moves.record(null, shop, dish, delta, "STOCK_ADJUST", scope, clock.millis());
  }

  public void deduct(long order, long shop, Map<Long, Long> quantities) {
    quantities.forEach(
        (dish, qty) -> {
          change(dish, -qty);
          moves.record(order, shop, dish, -qty, "ORDER_DEDUCT", null, clock.millis());
        });
  }

  public void cancel(long order, long shop, Map<Long, Long> quantities, boolean restore) {
    quantities.forEach(
        (dish, qty) -> {
          moves.record(
              order,
              shop,
              dish,
              restore ? qty : 0,
              restore ? "ORDER_RESTORE" : "ORDER_LOSS",
              null,
              clock.millis());
          if (restore) change(dish, qty);
        });
  }

  private void change(long dish, long delta) {
    if (!dishes.adjust(dish, delta, clock.millis()))
      throw new BusinessException(422, "INSUFFICIENT_STOCK", "库存不足，请调整数量后重试");
  }
}
