package com.snx.takeaway.lab4;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.*;
import com.snx.takeaway.common.Db;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** One business-flow group: authentication, menu, cart, order, inventory, delivery, reporting. */
@SpringBootTest(properties = {
    "app.jobs-enabled=false", "app.seed-demo=true",
    "app.token-secret=lab4-integration-test-secret-at-least-32-characters"
})
@AutoConfigureMockMvc
class FulfillmentIntegrationTest {
  private static final Path DATABASE = temporaryDatabase();
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("app.database", DATABASE::toString);
  }
  private static Path temporaryDatabase() {
    try { return Files.createTempDirectory("lab4-integration-").resolve("test.db"); }
    catch (java.io.IOException e) { throw new ExceptionInInitializerError(e); }
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired Db db;
  private final List<Map<String, Object>> trace = new ArrayList<>();

  @AfterEach
  void saveHttpEvidence() throws Exception {
    Path directory = Path.of("target/lab4");
    Files.createDirectories(directory);
    json.writerWithDefaultPrettyPrinter().writeValue(directory.resolve("integration-http-trace.json").toFile(), trace);
  }

  @Test
  @DisplayName("I01: real HTTP handlers/security/services/SQLite fulfill one order across seven modules")
  void fullHttpFulfillmentAcrossSevenModules() throws Exception {
    String customer = login("customer_demo"), merchant = login("merchant_demo");
    String courier = login("courier_demo"), admin = login("admin_demo");
    long shop = call(get("/api/v1/me"), merchant, 200).path("shopId").asLong();
    assertTrue(shop > 0);
    JsonNode menu = call(get("/api/v1/shops/" + shop + "/dishes"), customer, 200);
    JsonNode dish = menu.path("items").get(0);
    long id = dish.path("id").asLong();
    var expectedItemsAmount = dish.path("price").decimalValue().multiply(java.math.BigDecimal.valueOf(2));
    var expectedFee = java.math.BigDecimal.valueOf(db.config("delivery_fee_cents"), 2);
    var expectedTotal = expectedItemsAmount.add(expectedFee);
    long beforeStock = db.count("SELECT stock FROM dishes WHERE id=?", id);
    assertTrue(beforeStock >= 2);
    String taste = dish.path("tastes").isEmpty() ? "" : dish.path("tastes").get(0).asText();
    var items = List.of(Map.of("dishId", id, "taste", taste, "quantity", 2));
    JsonNode cart = call(put("/api/v1/me/cart").content(json.writeValueAsString(Map.of("items", items))), customer, 200);
    assertEquals(2, cart.get(0).path("quantity").asInt());
    // Replay the exact Jazzer crash as an HTTP request: reject it and preserve the cart.
    String crashInput = new org.springframework.core.io.ClassPathResource("lab4/cart-invalid-element.json")
        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    assertEquals("INVALID_ARGUMENT", call(put("/api/v1/me/cart").content(crashInput), customer, 400).path("code").asText());
    assertEquals(cart, call(get("/api/v1/me/cart"), customer, 200));
    var request = Map.of("address", Map.of("receiverName", "实验四", "receiverPhone", "13800000000", "detail", "测试宿舍"));
    String body = json.writeValueAsString(request);
    JsonNode quote = call(post("/api/v1/orders/quote").content(body), customer, 200);
    assertEquals(0, expectedItemsAmount.compareTo(quote.path("itemsAmount").decimalValue()));
    assertEquals(0, expectedTotal.compareTo(quote.path("amountDue").decimalValue()));
    String key = UUID.randomUUID().toString();
    JsonNode order = call(post("/api/v1/orders").header("Idempotency-Key", key).content(body), customer, 201);
    String no = order.path("orderNo").asText();
    assertFalse(no.isBlank());
    assertEquals("PENDING_PAYMENT", order.path("status").asText());
    assertEquals(0, expectedTotal.compareTo(order.path("amountDue").decimalValue()));
    assertEquals(0, expectedFee.compareTo(order.path("deliveryFee").decimalValue()));
    assertEquals(1, order.path("items").size());
    assertEquals(id, order.path("items").get(0).path("dishId").asLong());
    assertEquals(2, order.path("items").get(0).path("quantity").asInt());
    assertEquals(taste, order.path("items").get(0).path("taste").asText());
    assertEquals(0, quote.path("amountDue").decimalValue().compareTo(order.path("amountDue").decimalValue()));
    assertEquals(beforeStock - 2, db.count("SELECT stock FROM dishes WHERE id=?", id));
    assertTrue(call(get("/api/v1/me/cart"), customer, 200).isEmpty());
    assertEquals(1, db.count("SELECT COUNT(*) FROM order_items WHERE order_id=?", order.path("id").asLong()));
    JsonNode replay = call(post("/api/v1/orders").header("Idempotency-Key", key).content(body), customer, 201);
    assertEquals(no, replay.path("orderNo").asText());
    assertEquals(beforeStock - 2, db.count("SELECT stock FROM dishes WHERE id=?", id));

    JsonNode paid = call(post("/api/v1/orders/" + no + "/pay"), customer, 200);
    assertEquals("PENDING_ACCEPT", paid.path("status").asText());
    assertEquals("COOKING", call(post("/api/v1/orders/" + no + "/accept"), merchant, 200).path("status").asText());
    assertEquals("PENDING_DELIVERY", call(post("/api/v1/orders/" + no + "/complete-cooking"), merchant, 200).path("status").asText());
    long rider = call(get("/api/v1/me"), courier, 200).path("id").asLong();
    JsonNode task = call(post("/api/v1/orders/" + no + "/dispatch")
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .content(json.writeValueAsString(Map.of("courierId", rider))), merchant, 201);
    long taskId = task.path("id").asLong();
    assertEquals("ASSIGNED", task.path("status").asText());
    assertEquals("DELIVERING", call(post("/api/v1/delivery-tasks/" + taskId + "/pickup"), courier, 200).path("status").asText());
    assertEquals("COMPLETED", call(post("/api/v1/delivery-tasks/" + taskId + "/deliver"), courier, 200).path("status").asText());
    assertEquals("COMPLETED", call(get("/api/v1/orders/" + no), customer, 200).path("status").asText());
    assertEquals("COMPLETED", call(get("/api/v1/orders/" + no), admin, 200).path("status").asText());
    JsonNode report = call(get("/api/v1/shops/" + shop + "/stats/turnover"), merchant, 200);
    assertEquals(1, report.path("orderCount").asInt());
    assertEquals(0, order.path("amountDue").decimalValue().compareTo(report.path("totalAmount").decimalValue()));
    assertEquals(beforeStock - 2, db.count("SELECT stock FROM dishes WHERE id=?", id));
    // Terminal state cannot be paid a second time; failure must not change stock.
    assertEquals("ORDER_STATE_CONFLICT", call(post("/api/v1/orders/" + no + "/pay"), customer, 409).path("code").asText());
    assertEquals(beforeStock - 2, db.count("SELECT stock FROM dishes WHERE id=?", id));
  }

  private String login(String username) throws Exception {
    return call(post("/api/v1/auth/login").content(json.writeValueAsString(
        Map.of("username", username, "password", "123456"))), null, 200).path("token").asText();
  }

  private JsonNode call(MockHttpServletRequestBuilder request, String token, int expected) throws Exception {
    request.contentType(MediaType.APPLICATION_JSON);
    if (token != null) request.header("Authorization", "Bearer " + token);
    var result = mvc.perform(request).andReturn();
    JsonNode response = json.readTree(result.getResponse().getContentAsByteArray());
    JsonNode evidence = response.deepCopy();
    if (evidence.isObject()) ((com.fasterxml.jackson.databind.node.ObjectNode) evidence).remove("token");
    trace.add(Map.of("method", result.getRequest().getMethod(),
        "path", result.getRequest().getRequestURI(), "expectedStatus", expected,
        "actualStatus", result.getResponse().getStatus(), "response", evidence));
    assertEquals(expected, result.getResponse().getStatus(), result.getRequest().getRequestURI() + ": " + response);
    return response;
  }
}
