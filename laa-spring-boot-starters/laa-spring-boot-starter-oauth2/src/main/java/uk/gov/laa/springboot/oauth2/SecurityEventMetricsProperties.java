package uk.gov.laa.springboot.oauth2;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings for counting security events as a metric. */
@Getter
@Setter
@ConfigurationProperties(prefix = "laa.springboot.starter.oauth2.security-events.metrics")
public class SecurityEventMetricsProperties {

  /** Whether to count security events. Off by default. */
  private boolean enabled;

  /**
   * Metric name, in Micrometer's dotted form. Prometheus exposes {@code security.events} as
   * {@code security_events_total}.
   */
  private String name = "security.events";
}
