package com.snx.takeaway.idempotency;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class IdempotencyRepository {
  private final Db db;

  public IdempotencyRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> find(String scope, long now) {
    return db.find(
        "SELECT * FROM idempotency_records WHERE scope_key=? AND expires_at>?", scope, now);
  }

  public void save(
      String scope, String hash, String request, String cart, String response, long now) {
    db.update("DELETE FROM idempotency_records WHERE scope_key=? AND expires_at<=?", scope, now);
    db.update(
        "INSERT INTO"
            + " idempotency_records(scope_key,request_hash,request_json,cart_snapshot_json,response_json,create_time,expires_at)"
            + " VALUES(?,?,?,?,?,?,?)",
        scope,
        hash,
        request,
        cart,
        response,
        now,
        now + db.config("idempotency_ttl_hours") * 3600000);
  }

  public void clean(long now) {
    db.update("DELETE FROM idempotency_records WHERE expires_at<=?", now);
  }
}
