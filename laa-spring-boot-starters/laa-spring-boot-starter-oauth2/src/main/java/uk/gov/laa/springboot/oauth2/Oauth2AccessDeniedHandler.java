package uk.gov.laa.springboot.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

/**
 * Writes a JSON response for authorization failures.
 */
@Slf4j
public class Oauth2AccessDeniedHandler implements AccessDeniedHandler {

  static final String EVENT_TYPE = "AUTHORIZATION_DENIED";
  static final String OUTCOME = "DENIED";

  private final ObjectMapper objectMapper;
  private final SecurityEventRecorder recorder;

  public Oauth2AccessDeniedHandler(ObjectMapper objectMapper) {
    this(objectMapper, SecurityEventRecorder.NONE);
  }

  /**
   * Creates the handler.
   *
   * @param objectMapper writes the JSON response
   * @param recorder counts each denied request
   */
  public Oauth2AccessDeniedHandler(ObjectMapper objectMapper, SecurityEventRecorder recorder) {
    this.objectMapper = objectMapper;
    this.recorder = recorder;
    recorder.register(EVENT_TYPE, OUTCOME);
  }

  @Override
  public void handle(HttpServletRequest request, HttpServletResponse response,
                     AccessDeniedException accessDeniedException) throws IOException {
    HttpStatus status = HttpStatus.FORBIDDEN;
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

    String message = accessDeniedException.getMessage();
    ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, message);
    problemDetail.setTitle(status.getReasonPhrase());
    response.getWriter().write(objectMapper.writeValueAsString(problemDetail));

    log.atInfo()
        .addKeyValue(SecurityEventFields.EVENT_TYPE, EVENT_TYPE)
        .addKeyValue(SecurityEventFields.OUTCOME, OUTCOME)
        .addKeyValue(
            SecurityEventFields.EVENT_DETAIL, request.getMethod() + " " + request.getRequestURI())
        .addKeyValue(SecurityEventFields.HTTP_METHOD, request.getMethod())
        .addKeyValue(SecurityEventFields.PATH, request.getRequestURI())
        .log(
            "Request rejected for endpoint '{} {}': {}",
            request.getMethod(),
            request.getRequestURI(),
            message);
    recorder.record(EVENT_TYPE, OUTCOME);
  }
}
