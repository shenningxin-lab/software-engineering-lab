package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;

import com.snx.takeaway.config.SchemaInitializer;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class SchemaMigrationTest {
  @TempDir java.nio.file.Path directory;

  @Test
  void upgradesExistingV2WithoutLosingCancellationAndCanRestart() throws Exception {
    var ds = new DriverManagerDataSource("jdbc:sqlite:" + directory.resolve("legacy.db"));
    try (var c = ds.getConnection();
        var s = c.createStatement()) {
      for (String file : new String[] {"V001__create_tables.sql", "V002__insert_defaults.sql"}) {
        var sql =
            new ClassPathResource("db/migration/" + file)
                .getContentAsString(StandardCharsets.UTF_8);
        for (String part : sql.replaceAll("(?m)--[^\n]*", "").split(";"))
          if (!part.isBlank()) s.executeUpdate(part);
      }
      s.executeUpdate("CREATE TABLE schema_versions(version INTEGER PRIMARY KEY)");
      s.executeUpdate("INSERT INTO schema_versions VALUES(1),(2)");
      s.executeUpdate(
          "INSERT INTO users(id,username,password_hash,salt,phone,role,create_time)"
              + " VALUES(1,'legacy','hash','','123','CUSTOMER',1)");
      s.executeUpdate(
          "INSERT INTO shops(id,merchant_id,name,create_time) VALUES(1,1,'legacy shop',1)");
      s.executeUpdate(
          "INSERT INTO"
              + " orders(order_no,customer_id,shop_id,items_amount_cents,delivery_fee_cents,amount_due_cents,receiver_name,receiver_phone,address_detail,address_longitude,address_latitude,create_time,status,cancel_reason,cancel_time)"
              + " VALUES('old',1,1,100,0,100,'a','123','a',118,24,1,'CANCELLED','原取消原因',2)");
    }
    new SchemaInitializer(ds);
    new SchemaInitializer(ds);
    try (var c = ds.getConnection();
        var s = c.createStatement();
        var r = s.executeQuery("SELECT * FROM orders WHERE order_no='old'")) {
      assertTrue(r.next());
      assertEquals("原取消原因", r.getString("cancel_reason"));
      assertEquals("CANCELLED", r.getString("status"));
      assertNull(r.getObject("cancel_source"));
      assertNull(r.getObject("cancel_actor_id"));
      assertEquals(100, r.getLong("amount_due_cents"));
    }
    try (var c = ds.getConnection();
        var s = c.createStatement();
        var r = s.executeQuery("SELECT COUNT(*) FROM schema_versions")) {
      assertTrue(r.next());
      assertEquals(3, r.getInt(1));
    }
  }
}
