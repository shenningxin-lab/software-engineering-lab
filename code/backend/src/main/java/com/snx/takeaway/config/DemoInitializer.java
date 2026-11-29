package com.snx.takeaway.config;

import com.snx.takeaway.common.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.seed-demo", havingValue = "true")
public class DemoInitializer implements CommandLineRunner {
  private final Db db;
  private final SqliteTransactions tx;
  private final PasswordEncoder passwords;

  public DemoInitializer(
      Db db, SqliteTransactions tx, PasswordEncoder passwords, SchemaInitializer schema) {
    this.db = db;
    this.tx = tx;
    this.passwords = passwords;
  }

  public void run(String... args) {
    tx.run(
        () -> {
          for (String role : new String[] {"ADMIN", "MERCHANT", "COURIER", "CUSTOMER"}) {
            String name = role.toLowerCase() + "_demo";
            var existing = db.find("SELECT id,password_hash FROM users WHERE username=?", name);
            if (existing == null) {
              db.update(
                  "INSERT INTO users(username,password_hash,salt,phone,role,create_time)"
                      + " VALUES(?,?,'','13800000000',?,?)",
                  name,
                  passwords.encode("123456"),
                  role,
                  System.currentTimeMillis());
            } else if (passwords.matches("Demo123!", (String) existing.get("password_hash"))) {
              db.update(
                  "UPDATE users SET password_hash=?,salt='',token_version=token_version+1 WHERE"
                      + " id=?",
                  passwords.encode("123456"),
                  existing.get("id"));
            }
          }
          long merchant = db.count("SELECT id FROM users WHERE username='merchant_demo'");
          var existingShop = db.find("SELECT id FROM shops WHERE merchant_id=?", merchant);
          long shop;
          if (existingShop == null) {
            shop =
                db.insert(
                    "INSERT INTO"
                        + " shops(merchant_id,name,address,phone,status,longitude,latitude,delivery_range_km,create_time)"
                        + " VALUES(?,'川香小馆','厦门大学思明校区餐饮街 8"
                        + " 号','0592-1234567','OPEN',118.1,24.44,3,?)",
                    merchant,
                    System.currentTimeMillis());
          } else {
            shop = Db.n(existingShop, "id");
          }
          syncDemoDishes(shop);
          upgradeCampusMenu(shop);
        });
  }

  private void syncDemoDishes(long shop) {
    if (db.find("SELECT config_key FROM system_configs WHERE config_key='demo_catalog_journals_v1'")
        != null) return;
    String[] legacyNames = {"宫保鸡丁饭", "鱼香肉丝饭", "番茄鸡蛋饭", "麻婆豆腐饭", "酸梅汤", "时蔬拼盘"};
    boolean empty = db.count("SELECT COUNT(*) FROM dishes WHERE shop_id=?", shop) == 0;
    String[] names = {"蒜香龙虾", "佛跳墙", "青瓜炒蛋", "鱼香茄子", "蟹肉拼盘", "蒜蓉烤鲍鱼", "皮蛋瘦肉粥"};
    String[] categories = {"海鲜", "汤品", "家常菜", "家常菜", "海鲜", "海鲜", "粥品"};
    int[] prices = {1800, 2200, 1600, 1800, 600, 1200, 1600};
    String[] images = {
      "/dishes/garlic-lobster.png", "/dishes/fo-tiao-qiang.png", "/dishes/cucumber-egg.png",
      "/dishes/fish-fragrant-eggplant.png", "/dishes/crab-platter.png",
          "/dishes/garlic-abalone.png",
      "/dishes/century-egg-congee.png"
    };
    String mild = "[\"微辣\",\"中辣\",\"不辣\"]";

    for (int i = 0; i < names.length; i++) {
      String tastes = i < 4 ? mild : "[]";
      if (db.find("SELECT id FROM dishes WHERE shop_id=? AND image_url=?", shop, images[i]) != null)
        continue;
      var legacy =
          i < legacyNames.length
              ? db.find(
                  "SELECT id FROM dishes WHERE shop_id=? AND name=? AND (image_url IS NULL OR"
                      + " image_url='')",
                  shop,
                  legacyNames[i])
              : null;
      if (legacy != null) {
        db.update(
            "UPDATE dishes SET category=?,name=?,image_url=?,update_time=? WHERE id=?",
            categories[i],
            names[i],
            images[i],
            System.currentTimeMillis(),
            legacy.get("id"));
      } else if (empty || i == 6) {
        db.update(
            "INSERT INTO"
                + " dishes(shop_id,category,name,price_cents,stock,tastes_json,image_url,create_time,update_time)"
                + " VALUES(?,?,?,?,100,?,?,?,?)",
            shop,
            categories[i],
            names[i],
            prices[i],
            tastes,
            images[i],
            System.currentTimeMillis(),
            System.currentTimeMillis());
      }
    }
    db.update(
        "INSERT INTO system_configs(config_key,config_value,description,update_time)"
            + " VALUES('demo_catalog_journals_v1','1','演示菜单素材升级标记',?)",
        System.currentTimeMillis());
  }

  private void upgradeCampusMenu(long shop) {
    if (db.find("SELECT config_key FROM system_configs WHERE config_key='demo_campus_ui_v1'")
        != null) return;
    db.update("UPDATE shops SET name=?,address=? WHERE id=?", "南京大学神秘私房菜", "南京大学仙林校区第0食堂", shop);
    db.update(
        "UPDATE dishes SET name=?,update_time=? WHERE shop_id=? AND image_url=?",
        "清蒸波龙",
        System.currentTimeMillis(),
        shop,
        "/dishes/garlic-lobster.png");
    db.update(
        "UPDATE dishes SET name=?,update_time=? WHERE shop_id=? AND image_url=?",
        "黄瓜炒鸡蛋",
        System.currentTimeMillis(),
        shop,
        "/dishes/cucumber-egg.png");
    db.update(
        "UPDATE dishes SET name=?,price_cents=99900,update_time=? WHERE shop_id=? AND image_url=?",
        "清蒸帝王蟹",
        System.currentTimeMillis(),
        shop,
        "/dishes/crab-platter.png");
    db.update(
        "INSERT INTO system_configs(config_key,config_value,description,update_time)"
            + " VALUES('demo_campus_ui_v1','1','校园品牌及菜单调整',?)",
        System.currentTimeMillis());
  }
}
