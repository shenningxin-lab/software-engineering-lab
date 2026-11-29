package com.snx.takeaway.user;

import com.snx.takeaway.audit.AuditRepository;
import com.snx.takeaway.auth.*;
import com.snx.takeaway.common.*;
import java.util.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final SqliteTransactions tx;
  private final AuditRepository audit;
  private final java.time.Clock clock;

  public UserService(
      UserRepository users,
      PasswordEncoder passwords,
      SqliteTransactions tx,
      AuditRepository audit,
      java.time.Clock clock) {
    this.users = users;
    this.passwords = passwords;
    this.tx = tx;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> create(LoginPrincipal actor, Map<String, Object> b, boolean customer) {
    if (!customer) actor.require("ADMIN");
    String name = Inputs.text(b, "username"),
        password = Inputs.text(b, "password"),
        phone = Inputs.text(b, "phone");
    BusinessException.require(
        name.length() >= 4 && name.length() <= 32, 400, "INVALID_ARGUMENT", "用户名为 4～32 字符");
    checkPassword(password);
    String role =
        customer
            ? "CUSTOMER"
            : Inputs.choice(Inputs.text(b, "role"), "CUSTOMER", "MERCHANT", "COURIER", "ADMIN");
    if (!customer && role.equals("CUSTOMER"))
      throw new BusinessException(422, "INVALID_ROLE", "顾客请自行注册");
    String shopName = role.equals("MERCHANT") ? Inputs.text(b, "shopName") : null;
    String hash = passwords.encode(password);
    return tx.write(
        () -> {
          if (users.byName(name) != null)
            throw new BusinessException(409, "DUPLICATE_USERNAME", "用户名已存在");
          long id = users.insert(name, hash, phone, role, clock.millis());
          if (shopName != null) users.createShop(id, shopName, clock.millis());
          audit.record(
              customer ? LoginPrincipal.from(users.raw(id)) : actor,
              customer ? "REGISTER" : "UPDATE_USER",
              "USER",
              id,
              "创建账号");
          return users.view(id);
        });
  }

  public Map<String, Object> update(LoginPrincipal actor, long id, Map<String, Object> b) {
    actor.require("ADMIN");
    return tx.write(
        () -> {
          users.raw(id);
          if (!b.containsKey("status") && !b.containsKey("password"))
            throw BusinessException.bad("请传入状态或密码");
          if (b.containsKey("status"))
            users.status(id, Inputs.choice(Inputs.text(b, "status"), "ENABLED", "DISABLED"));
          if (b.containsKey("password")) {
            String p = Inputs.text(b, "password");
            checkPassword(p);
            users.password(id, passwords.encode(p));
          }
          audit.record(actor, "UPDATE_USER", "USER", id, "更新账号");
          return users.view(id);
        });
  }

  public void changePassword(LoginPrincipal actor, Map<String, Object> b) {
    String old = Inputs.text(b, "oldPassword"), next = Inputs.text(b, "newPassword");
    checkPassword(next);
    tx.run(
        () -> {
          var u = users.raw(actor.id());
          if (!passwords.matches(old, (String) u.get("password_hash")))
            throw new BusinessException(401, "BAD_CREDENTIALS", "原密码不正确");
          users.password(actor.id(), passwords.encode(next));
          audit.record(actor, "UPDATE_USER", "USER", actor.id(), "修改密码");
        });
  }

  public Map<String, Object> list(LoginPrincipal actor, Map<String, String> q) {
    actor.require("ADMIN");
    return users.page(q);
  }

  private void checkPassword(String p) {
    BusinessException.require(
        p.length() >= 6 && p.length() <= 32, 400, "INVALID_ARGUMENT", "密码为 6～32 字符");
  }
}
