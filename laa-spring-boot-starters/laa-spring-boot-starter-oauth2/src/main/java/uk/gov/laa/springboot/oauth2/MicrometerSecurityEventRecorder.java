package uk.gov.laa.springboot.oauth2;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** Counts security events in a Micrometer counter tagged with event type and outcome. */
final class MicrometerSecurityEventRecorder implements SecurityEventRecorder {

  private final MeterRegistry registry;
  private final String name;

  MicrometerSecurityEventRecorder(MeterRegistry registry, String name) {
    this.registry = registry;
    this.name = name;
  }

  @Override
  public void register(String eventType, String outcome) {
    counter(eventType, outcome);
  }

  @Override
  public void record(String eventType, String outcome) {
    counter(eventType, outcome).increment();
  }

  private Counter counter(String eventType, String outcome) {
    return Counter.builder(name)
        .description("Security events logged, by event type and outcome")
        .tag(SecurityEventFields.EVENT_TYPE, eventType)
        .tag(SecurityEventFields.OUTCOME, outcome)
        .register(registry);
  }
}
