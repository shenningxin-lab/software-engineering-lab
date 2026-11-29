package com.snx.takeaway.config;

import java.nio.charset.StandardCharsets;
import java.sql.*;
import javax.sql.DataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class SchemaInitializer {
  public SchemaInitializer(DataSource ds) throws Exception {
    try (var c = ds.getConnection();
        var s = c.createStatement()) {
      s.executeUpdate("CREATE TABLE IF NOT EXISTS schema_versions(version INTEGER PRIMARY KEY)");
      String[] files = {
        "V001__create_tables.sql", "V002__insert_defaults.sql", "V003__cancellation_metadata.sql"
      };
      for (int version = 1; version <= files.length; version++) {
        try (var q = c.prepareStatement("SELECT version FROM schema_versions WHERE version=?")) {
          q.setInt(1, version);
          try (var result = q.executeQuery()) {
            if (result.next()) continue;
          }
        }
        String file = files[version - 1];
        String sql =
            new ClassPathResource("db/migration/" + file)
                .getContentAsString(StandardCharsets.UTF_8);
        c.setAutoCommit(false);
        try {
          for (String part : sql.replaceAll("(?m)--[^\n]*", "").split(";"))
            if (!part.isBlank()) s.executeUpdate(part);
          s.executeUpdate("INSERT INTO schema_versions VALUES(" + version + ")");
          c.commit();
        } catch (Exception e) {
          c.rollback();
          throw e;
        } finally {
          c.setAutoCommit(true);
        }
      }
    }
  }
}
