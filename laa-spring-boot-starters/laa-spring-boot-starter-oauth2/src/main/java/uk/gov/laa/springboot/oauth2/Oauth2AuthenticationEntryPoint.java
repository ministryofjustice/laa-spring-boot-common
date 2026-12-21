package uk.gov.laa.springboot.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.ObjectMapper;

/**
 * Writes a JSON response for authentication failures.
 */
@Slf4j
public class Oauth2AuthenticationEntryPoint implements AuthenticationEntryPoint {

  static final String EVENT_TYPE = "AUTHENTICATION_FAILURE";
  static final String OUTCOME = "FAILURE";
  private static final String UNAUTHORIZED_MESSAGE = "Unauthorized";

  private final ObjectMapper objectMapper;
  private final SecurityEventRecorder recorder;
  private final BearerTokenAuthenticationEntryPoint bearerChallenge =
      new BearerTokenAuthenticationEntryPoint();

  public Oauth2AuthenticationEntryPoint(ObjectMapper objectMapper) {
    this(objectMapper, SecurityEventRecorder.NONE);
  }

  /**
   * Creates the entry point.
   *
   * @param objectMapper writes the JSON response
   * @param recorder counts each authentication failure
   */
  public Oauth2AuthenticationEntryPoint(ObjectMapper objectMapper, SecurityEventRecorder recorder) {
    this.objectMapper = objectMapper;
    this.recorder = recorder;
    recorder.register(EVENT_TYPE, OUTCOME);
  }

  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response,
                       AuthenticationException authException) throws IOException {
    bearerChallenge.commence(request, response, authException);
    HttpStatus status = HttpStatus.valueOf(response.getStatus());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

    ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, UNAUTHORIZED_MESSAGE);
    problemDetail.setTitle(status.getReasonPhrase());
    response.getWriter().write(objectMapper.writeValueAsString(problemDetail));

    log.atInfo()
        .addKeyValue(SecurityEventFields.EVENT_TYPE, EVENT_TYPE)
        .addKeyValue(SecurityEventFields.OUTCOME, OUTCOME)
        .addKeyValue(SecurityEventFields.EVENT_DETAIL, failureDetail(authException))
        .addKeyValue(SecurityEventFields.HTTP_METHOD, request.getMethod())
        .addKeyValue(SecurityEventFields.PATH, request.getRequestURI())
        .log(
            "Request rejected for endpoint '{} {}': {}",
            request.getMethod(),
            request.getRequestURI(),
            authException.getMessage());
    recorder.record(EVENT_TYPE, OUTCOME);
  }

  private static String failureDetail(AuthenticationException authException) {
    if (authException instanceof OAuth2AuthenticationException oauth2Exception) {
      return oauth2Exception.getError().getErrorCode();
    }
    return authException.getClass().getSimpleName();
  }
}
