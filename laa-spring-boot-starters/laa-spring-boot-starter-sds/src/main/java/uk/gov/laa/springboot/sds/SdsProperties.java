package uk.gov.laa.springboot.sds;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import uk.gov.laa.springboot.sds.client.SdsApiVersion;

/**
 * SDS connection settings, validated when the starter is enabled.
 *
 * @param apiVersion the SDS API version to use
 * @param url the SDS base URL
 * @param clientRegistrationId the OAuth2 client registration identifier
 * @param principalName the service principal name used for token caching
 * @param connectTimeout the maximum time to establish a connection
 * @param readTimeout the maximum time to wait for a response
 * @param oauth2 client-credentials settings; optional when a custom token provider is supplied
 */
@Validated
@ConfigurationProperties("laa.springboot.starter.sds")
public record SdsProperties(
    @NotNull @DefaultValue("V1") SdsApiVersion apiVersion,
    @NotBlank String url,
    @NotBlank @DefaultValue("sds") String clientRegistrationId,
    @NotBlank @DefaultValue("laa-sds-client") String principalName,
    @NotNull @DefaultValue("5s") Duration connectTimeout,
    @NotNull @DefaultValue("30s") Duration readTimeout,
    @Valid Oauth2 oauth2) {

  /**
   * Client-credentials configuration for the SDS service identity.
   *
   * @param clientId the OAuth2 client identifier
   * @param clientSecret the OAuth2 client secret
   * @param scope the SDS scope
   * @param tokenUri the token endpoint
   */
  public record Oauth2(
      @NotBlank String clientId,
      @NotBlank String clientSecret,
      @NotBlank String scope,
      @NotBlank String tokenUri) {

    @Override
    public String toString() {
      return "Oauth2[credentials redacted]";
    }
  }
}
