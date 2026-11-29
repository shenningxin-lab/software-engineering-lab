package com.snx.takeaway.jobs;

import com.snx.takeaway.common.SqliteTransactions;
import com.snx.takeaway.idempotency.IdempotencyRepository;
import com.snx.takeaway.order.OrderService;
import com.snx.takeaway.refund.RefundService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.jobs-enabled", havingValue = "true", matchIfMissing = true)
public class BusinessJobs {
  private final OrderService orders;
  private final RefundService refunds;
  private final IdempotencyRepository idem;
  private final SqliteTransactions tx;

  public BusinessJobs(
      OrderService orders,
      RefundService refunds,
      IdempotencyRepository idem,
      SqliteTransactions tx) {
    this.orders = orders;
    this.refunds = refunds;
    this.idem = idem;
    this.tx = tx;
  }

  @Scheduled(fixedDelay = 1000)
  public void refunds() {
    safe(refunds::process);
  }

  @Scheduled(fixedDelay = 10000)
  public void timeout() {
    safe(orders::expire);
  }

  @Scheduled(fixedDelay = 3600000)
  public void cleanup() {
    safe(() -> tx.run(() -> idem.clean(System.currentTimeMillis())));
  }

  private void safe(Runnable task) {
    try {
      task.run();
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger(getClass()).error("后台任务失败，将在下一轮重试", e);
    }
  }
}
