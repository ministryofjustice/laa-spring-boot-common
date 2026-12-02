package uk.gov.laa.springboot.sds.client;

import java.io.IOException;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException;

/** Adds an SDS bearer token to each request. */
final class BearerTokenInterceptor implements ClientHttpRequestInterceptor {

  private final SdsAccessTokenProvider tokenProvider;

  BearerTokenInterceptor(SdsAccessTokenProvider tokenProvider) {
    this.tokenProvider = tokenProvider;
  }

  @Override
  public ClientHttpResponse intercept(
      HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
    String token;
    try {
      token = tokenProvider.getAccessToken();
    } catch (DocumentStorageException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new DocumentStorageException(DocumentStorageException.Reason.UNAVAILABLE, e);
    }
    if (token == null || token.isBlank()) {
      throw new DocumentStorageException(DocumentStorageException.Reason.UNAVAILABLE);
    }
    request.getHeaders().setBearerAuth(token);
    return execution.execute(request, body);
  }
}
