package uk.gov.laa.springboot.sds.client;

import java.util.Objects;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/** Creates SDS-backed {@link SdsDocumentClient} implementations without Spring Boot. */
public final class SdsDocumentStorageFactory {

  private SdsDocumentStorageFactory() {}

  /**
   * Creates a document client for the given SDS API version.
   *
   * @param version the SDS API version to use
   * @param baseUrl the SDS base URL
   * @param builder a RestClient builder; it is cloned and not modified
   * @param tokenProvider supplies SDS bearer tokens
   * @param objectMapper the JSON mapper used for SDS request bodies
   * @return a document client backed by SDS
   */
  public static SdsDocumentClient create(
      SdsApiVersion version,
      String baseUrl,
      RestClient.Builder builder,
      SdsAccessTokenProvider tokenProvider,
      ObjectMapper objectMapper) {
    Objects.requireNonNull(version, "version must not be null");
    Objects.requireNonNull(baseUrl, "baseUrl must not be null");
    Objects.requireNonNull(builder, "builder must not be null");
    Objects.requireNonNull(tokenProvider, "tokenProvider must not be null");
    Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    RestClient client =
        builder
            .clone()
            .baseUrl(baseUrl)
            .requestInterceptor(new BearerTokenInterceptor(tokenProvider))
            .build();
    return switch (version) {
      case V1 -> new SdsV1DocumentStorage(client, objectMapper);
    };
  }
}
