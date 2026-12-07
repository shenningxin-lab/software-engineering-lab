package com.snx.takeaway.lab4;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.code_intelligence.jazzer.junit.FuzzTest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.snx.takeaway.auth.LoginPrincipal;
import com.snx.takeaway.cart.*;
import com.snx.takeaway.common.*;
import com.snx.takeaway.dish.DishRepository;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

/** Fuzz real CartService.replace; only persistence/transaction boundaries use deterministic doubles. */
public class CartInputFuzzTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final LoginPrincipal CUSTOMER = new LoginPrincipal(1, "fuzz", "CUSTOMER", null);
  private static final CartService CART = createCart();

  private static CartService createCart() {
    CartRepository repo = mock(CartRepository.class);
    DishRepository dishes = mock(DishRepository.class);
    SqliteTransactions tx = mock(SqliteTransactions.class);
    when(dishes.raw(anyLong())).thenReturn(Inputs.map(
        "shop_id", 1L, "on_sale", 1L, "stock", 1000000L, "tastes_json", "[]"));
    when(repo.view(anyLong())).thenReturn(List.of());
    when(tx.write(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
    return new CartService(repo, dishes, tx, new Json(JSON), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
  }

  @FuzzTest(maxDuration = "30s")
  public void cartJson(byte[] data) throws Exception {
    if (data == null || data.length > 8192) return;
    String input = new String(data, StandardCharsets.UTF_8);
    Map<String, Object> request;
    try {
      request = JSON.readValue(input, new TypeReference<Map<String, Object>>() {});
    } catch (JsonProcessingException expectedMalformedJson) {
      return;
    }
    // HTTP rejects a JSON null body before invoking CartService.
    if (request == null) return;
    try {
      CART.replace(CUSTOMER, request);
    } catch (BusinessException expectedRejection) {
      if (expectedRejection.status < 400 || expectedRejection.status >= 500)
        throw new AssertionError("Invalid input rejection must be 4xx", expectedRejection);
    }
    // ClassCastException/NPE and all other unexpected failures reach Jazzer unchanged.
  }
}
