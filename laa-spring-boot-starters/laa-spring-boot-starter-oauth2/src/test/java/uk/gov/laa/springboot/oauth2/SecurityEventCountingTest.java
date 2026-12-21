package uk.gov.laa.springboot.oauth2;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import tools.jackson.databind.ObjectMapper;

class SecurityEventCountingTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final SecurityEventRecorder recorder =
      new MicrometerSecurityEventRecorder(registry, "security.events");

  @Test
  void authenticationFailuresAreCountedFromZero() throws Exception {
    var entryPoint = new Oauth2AuthenticationEntryPoint(new ObjectMapper(), recorder);
    assertThat(count("AUTHENTICATION_FAILURE", "FAILURE")).isZero();

    entryPoint.commence(
        new MockHttpServletRequest("GET", "/cases"),
        new MockHttpServletResponse(),
        new InvalidBearerTokenException("expired"));

    assertThat(count("AUTHENTICATION_FAILURE", "FAILURE")).isEqualTo(1.0);
  }

  @Test
  void deniedRequestsAreCountedFromZero() throws Exception {
    var handler = new Oauth2AccessDeniedHandler(new ObjectMapper(), recorder);
    assertThat(count("AUTHORIZATION_DENIED", "DENIED")).isZero();

    handler.handle(
        new MockHttpServletRequest("GET", "/cases"),
        new MockHttpServletResponse(),
        new AccessDeniedException("Access Denied"));

    assertThat(count("AUTHORIZATION_DENIED", "DENIED")).isEqualTo(1.0);
  }

  private double count(String eventType, String outcome) {
    return registry.get("security.events")
        .tag("event_type", eventType)
        .tag("outcome", outcome)
        .counter().count();
  }
}
