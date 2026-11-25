package com.paylink.paylink_api;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class HealthControllerTest {

  @Test
  void health_Http200AndStatusUp() {
    HealthController controller = new HealthController();

    ResponseEntity<?> response = controller.health();

    assertEquals(HttpStatus.OK.value(), response.getStatusCode().value());
    Map<?, ?> body = (Map<?, ?>) response.getBody();
    assertNotNull(body);
    assertEquals("UP", body.get("status"));
  }
}