package uk.gov.laa.springboot.oauth2;

/**
 * Counts security events, alongside the structured log line written for each.
 *
 * <p>A bean of this type exists only when
 * {@code laa.springboot.starter.oauth2.security-events.metrics.enabled} is {@code true}.
 * Applications that record their own events should fall back to {@link #NONE}.
 */
public interface SecurityEventRecorder {

  /** Records nothing. */
  SecurityEventRecorder NONE = new SecurityEventRecorder() {
    @Override
    public void register(String eventType, String outcome) {
    }

    @Override
    public void record(String eventType, String outcome) {
    }
  };

  /**
   * Starts the count for an event type and outcome at zero, so the first occurrence shows as an
   * increase.
   *
   * @param eventType the {@code event_type} logged with the event
   * @param outcome the {@code outcome} logged with the event
   */
  void register(String eventType, String outcome);

  /**
   * Counts one occurrence of an event.
   *
   * @param eventType the {@code event_type} logged with the event
   * @param outcome the {@code outcome} logged with the event
   */
  void record(String eventType, String outcome);
}
