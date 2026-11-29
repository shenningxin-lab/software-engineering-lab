package com.snx.takeaway.user;

import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {
  private final Db db;

  public UserRepository(Db db) {
    this.db = db;
  }

  public Map<String, Object> raw(long id) {
    return db.one(
        "SELECT u.*,s.id shop_id FROM users u LEFT JOIN shops s ON s.merchant_id=u.id WHERE u.id=?",
        id);
  }

  public Map<String, Object> byName(String name) {
    return db.find("SELECT * FROM users WHERE username=?", name);
  }

  public Map<String, Object> view(long id) {
    return view(raw(id));
  }

  public Map<String, Object> view(Map<String, Object> row) {
    return Inputs.map(
        "id",
        row.get("id"),
        "username",
        row.get("username"),
        "phone",
        row.get("phone"),
        "role",
        row.get("role"),
        "status",
        row.get("status"),
        "shopId",
        row.get("shop_id"),
        "createTime",
        Times.iso(row.get("create_time")));
  }

  public long insert(String username, String hash, String phone, String role, long now) {
    return db.insert(
        "INSERT INTO users(username,password_hash,salt,phone,role,create_time)"
            + " VALUES(?,?,'',?,?,?)",
        username,
        hash,
        phone,
        role,
        now);
  }

  public void createShop(long merchant, String name, long now) {
    db.update("INSERT INTO shops(merchant_id,name,create_time) VALUES(?,?,?)", merchant, name, now);
  }

  public void status(long id, String status) {
    db.update("UPDATE users SET status=? WHERE id=?", status, id);
  }

  public void password(long id, String hash) {
    db.update(
        "UPDATE users SET password_hash=?,salt='',token_version=token_version+1 WHERE id=?",
        hash,
        id);
  }

  public Map<String, Object> page(Map<String, String> q) {
    var args = new ArrayList<Object>();
    String from = "FROM users u LEFT JOIN shops s ON s.merchant_id=u.id WHERE 1=1";
    if (q.containsKey("role")) {
      from += " AND u.role=?";
      args.add(Inputs.choice(q.get("role"), "CUSTOMER", "MERCHANT", "COURIER", "ADMIN"));
    }
    if (q.containsKey("status")) {
      from += " AND u.status=?";
      args.add(Inputs.choice(q.get("status"), "ENABLED", "DISABLED"));
    }
    if (q.containsKey("keyword") && !q.get("keyword").isBlank()) {
      from += " AND (u.username LIKE ? OR u.phone LIKE ?)";
      args.add("%" + q.get("keyword") + "%");
      args.add("%" + q.get("keyword") + "%");
    }
    var page = db.page("SELECT u.*,s.id shop_id", from, args, q, "u.id DESC");
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) page.get("items");
    page.put("items", rows.stream().map(this::view).toList());
    return page;
  }
}
