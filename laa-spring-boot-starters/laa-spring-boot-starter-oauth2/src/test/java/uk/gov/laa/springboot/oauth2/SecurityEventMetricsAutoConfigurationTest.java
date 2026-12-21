package uk.gov.laa.springboot.oauth2;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SecurityEventMetricsAutoConfigurationTest {

  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
      .withConfiguration(AutoConfigurations.of(SecurityEventMetricsAutoConfiguration.class));

  @Test
  void isOffByDefault() {
    contextRunner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .run(context -> assertThat(context).doesNotHaveBean(SecurityEventRecorder.class));
  }

  @Test
  void countsEventsWhenEnabled() {
    contextRunner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues("laa.springboot.starter.oauth2.security-events.metrics.enabled=true")
        .run(context -> {
          context.getBean(SecurityEventRecorder.class).record("AUTHORIZATION_DENIED", "DENIED");

          assertThat(context.getBean(MeterRegistry.class).get("security.events")
              .tag("event_type", "AUTHORIZATION_DENIED")
              .tag("outcome", "DENIED")
              .counter().count()).isEqualTo(1.0);
        });
  }

  @Test
  void usesTheConfiguredName() {
    contextRunner
        .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
        .withPropertyValues(
            "laa.springboot.starter.oauth2.security-events.metrics.enabled=true",
            "laa.springboot.starter.oauth2.security-events.metrics.name=pui.security.events")
        .run(context -> {
          context.getBean(SecurityEventRecorder.class).record("INPUT_REJECTED", "DENIED");

          assertThat(context.getBean(MeterRegistry.class).find("pui.security.events").counter())
              .isNotNull();
        });
  }

  @Test
  void needsAMeterRegistry() {
    contextRunner
        .withPropertyValues("laa.springboot.starter.oauth2.security-events.metrics.enabled=true")
        .run(context -> assertThat(context).doesNotHaveBean(SecurityEventRecorder.class));
  }
}
