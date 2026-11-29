package com.snx.takeaway.config;

import java.nio.file.*;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.sqlite.*;

@Configuration
public class DatabaseConfig {
  @Bean
  public DataSource dataSource(@Value("${app.database}") String path) throws Exception {
    Path absolute = Path.of(path).toAbsolutePath();
    Files.createDirectories(absolute.getParent());
    SQLiteConfig c = new SQLiteConfig();
    c.enforceForeignKeys(true);
    c.setBusyTimeout(15000);
    c.setJournalMode(SQLiteConfig.JournalMode.WAL);
    c.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
    SQLiteDataSource ds = new SQLiteDataSource(c);
    ds.setUrl("jdbc:sqlite:" + absolute);
    return ds;
  }

  @Bean
  public PlatformTransactionManager transactionManager(DataSource ds) {
    return new DataSourceTransactionManager(ds);
  }

  @Bean
  public java.time.Clock clock() {
    return java.time.Clock.systemUTC();
  }
}
