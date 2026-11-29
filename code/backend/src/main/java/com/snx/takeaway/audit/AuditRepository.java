package com.snx.takeaway.audit;

import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.common.*;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {
  private final Db db;
  private final java.time.Clock clock;

  public AuditRepository(Db db, java.time.Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  public void record(
      LoginPrincipal actor, String operation, String type, Object id, String content) {
    db.update(
        "INSERT INTO"
            + " operation_logs(operator_id,operator_name,role,operation_type,target_type,target_id,content,create_time)"
            + " VALUES(?,?,?,?,?,?,?,?)",
        actor == null ? null : actor.id(),
        actor == null ? "SYSTEM" : actor.username(),
        actor == null ? "SYSTEM" : actor.role(),
        operation,
        type,
        String.valueOf(id),
        content,
        clock.millis());
  }
}
