package com.snx.takeaway.dish;

import com.snx.takeaway.common.Db;
import org.springframework.stereotype.Repository;

@Repository
public class StockMovementRepository {
  private final Db db;

  public StockMovementRepository(Db db) {
    this.db = db;
  }

  public void record(
      Long order, long shop, long dish, long quantity, String type, String scope, long now) {
    db.update(
        "INSERT INTO"
            + " stock_movements(order_id,shop_id,dish_id,quantity,operation_type,scope_key,create_time)"
            + " VALUES(?,?,?,?,?,?,?)",
        order,
        shop,
        dish,
        quantity,
        type,
        scope,
        now);
  }
}
