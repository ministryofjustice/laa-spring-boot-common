package uk.gov.laa.springboot.oauth2;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** Counts security events in Micrometer when enabled and a meter registry is present. */
@AutoConfiguration(afterName = {
    "org.springframework.boot.micrometer.metrics.autoconfigure."
        + "CompositeMeterRegistryAutoConfiguration",
    "org.springframework.boot.micrometer.metrics.autoconfigure.export.prometheus."
        + "PrometheusMetricsExportAutoConfiguration"
})
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(
    prefix = "laa.springboot.starter.oauth2.security-events.metrics",
    name = "enabled",
    havingValue = "true")
@EnableConfigurationProperties(SecurityEventMetricsProperties.class)
public class SecurityEventMetricsAutoConfiguration {

  /**
   * Creates the recorder that counts security events.
   *
   * @param registry the application's meter registry
   * @param properties metric settings
   * @return the recorder
   */
  @Bean
  @ConditionalOnBean(MeterRegistry.class)
  @ConditionalOnMissingBean
  public SecurityEventRecorder securityEventRecorder(
      MeterRegistry registry, SecurityEventMetricsProperties properties) {
    return new MicrometerSecurityEventRecorder(registry, properties.getName());
  }
}
