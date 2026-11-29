package com.snx.takeaway.common;

import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SqliteTransactions {
  private final TransactionTemplate template;

  public SqliteTransactions(PlatformTransactionManager manager) {
    template = new TransactionTemplate(manager);
  }

  public <T> T write(Supplier<T> action) {
    return template.execute(status -> action.get());
  }

  public void run(Runnable action) {
    write(
        () -> {
          action.run();
          return null;
        });
  }
}
