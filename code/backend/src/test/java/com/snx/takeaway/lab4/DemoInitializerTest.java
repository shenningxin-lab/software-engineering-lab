package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;

import com.snx.takeaway.common.*;
import com.snx.takeaway.config.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class DemoInitializerTest {
  @TempDir java.nio.file.Path directory;

  @Test
  void freshDemoAndLegacyUpgradePreserveMerchantEditsOnRestart() throws Exception {
    var ds = new DriverManagerDataSource("jdbc:sqlite:" + directory.resolve("demo.db"));
    var schema = new SchemaInitializer(ds);
    var db = new Db(new JdbcTemplate(ds));
    var tx = new SqliteTransactions(new DataSourceTransactionManager(ds));
    var passwords = new BCryptPasswordEncoder(4);
    var demo = new DemoInitializer(db, tx, passwords, schema);
    demo.run();
    assertEquals(4, db.count("SELECT COUNT(*) FROM users"));
    assertEquals(7, db.count("SELECT COUNT(*) FROM dishes"));
    assertEquals(
        99900,
        db.count("SELECT price_cents FROM dishes WHERE image_url='/dishes/crab-platter.png'"));
    assertEquals("南京大学仙林校区第0食堂", db.one("SELECT address FROM shops").get("address"));
    assertEquals(7, db.count("SELECT COUNT(*) FROM dishes WHERE image_url LIKE '/dishes/%.png'"));
    for (var user : db.list("SELECT * FROM users"))
      assertTrue(passwords.matches("123456", (String) user.get("password_hash")));
    long dish = db.count("SELECT MIN(id) FROM dishes");
    db.update("UPDATE dishes SET name='商家自定义',stock=7,price_cents=2300,on_sale=0 WHERE id=?", dish);
    db.update(
        "UPDATE users SET password_hash=? WHERE username='customer_demo'",
        passwords.encode("Custom123!"));
    demo.run();
    assertEquals("商家自定义", db.one("SELECT name FROM dishes WHERE id=?", dish).get("name"));
    assertEquals(7, db.count("SELECT stock FROM dishes WHERE id=?", dish));
    assertEquals(2300, db.count("SELECT price_cents FROM dishes WHERE id=?", dish));
    assertEquals(0, db.count("SELECT on_sale FROM dishes WHERE id=?", dish));
    assertTrue(
        passwords.matches(
            "Custom123!",
            (String)
                db.one("SELECT password_hash FROM users WHERE username='customer_demo'")
                    .get("password_hash")));
    // Reproduce an old install's defaults, then upgrade without replacing stock or prices.
    db.update(
        "DELETE FROM system_configs WHERE config_key IN"
            + " ('demo_catalog_journals_v1','demo_campus_ui_v1')");
    db.update("UPDATE dishes SET name='宫保鸡丁饭',image_url=NULL WHERE id=?", dish);
    db.update(
        "UPDATE users SET password_hash=? WHERE username='customer_demo'",
        passwords.encode("Demo123!"));
    long oldVersion = db.count("SELECT token_version FROM users WHERE username='customer_demo'");
    demo.run();
    assertEquals("清蒸波龙", db.one("SELECT name FROM dishes WHERE id=?", dish).get("name"));
    assertEquals(7, db.count("SELECT stock FROM dishes WHERE id=?", dish));
    assertEquals(2300, db.count("SELECT price_cents FROM dishes WHERE id=?", dish));
    assertEquals(0, db.count("SELECT on_sale FROM dishes WHERE id=?", dish));
    assertEquals(7, db.count("SELECT COUNT(*) FROM dishes"));
    assertEquals(
        oldVersion + 1, db.count("SELECT token_version FROM users WHERE username='customer_demo'"));
    assertTrue(
        passwords.matches(
            "123456",
            (String)
                db.one("SELECT password_hash FROM users WHERE username='customer_demo'")
                    .get("password_hash")));
  }
}
