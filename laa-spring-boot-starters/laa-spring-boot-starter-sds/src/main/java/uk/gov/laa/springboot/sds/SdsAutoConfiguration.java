package uk.gov.laa.springboot.sds;

import java.net.http.HttpClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;
import uk.gov.laa.springboot.documentstorage.DocumentStorage;
import uk.gov.laa.springboot.sds.client.SdsAccessTokenProvider;
import uk.gov.laa.springboot.sds.client.SdsDocumentClient;
import uk.gov.laa.springboot.sds.client.SdsDocumentStorageFactory;

/** Configures an SDS-backed {@link DocumentStorage} when explicitly enabled. */
@AutoConfiguration
@ConditionalOnProperty(
    prefix = "laa.springboot.starter.sds", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(SdsProperties.class)
public class SdsAutoConfiguration {

  /**
   * Creates the SDS document client unless the application provides its own document storage.
   *
   * <p>The bean is typed {@link SdsDocumentClient}, so it can be injected as any of the
   * document storage contract interfaces.
   *
   * @param builder the application RestClient builder; cloned, not modified
   * @param tokenProvider supplies SDS access tokens
   * @param objectMapper the JSON mapper
   * @param properties SDS settings
   * @return the SDS-backed document client
   */
  @Bean
  @ConditionalOnMissingBean(DocumentStorage.class)
  public SdsDocumentClient sdsDocumentStorage(
      RestClient.Builder builder,
      SdsAccessTokenProvider tokenProvider,
      ObjectMapper objectMapper,
      SdsProperties properties) {
    var requestFactory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
    requestFactory.setReadTimeout(properties.readTimeout());
    return SdsDocumentStorageFactory.create(
        properties.apiVersion(),
        properties.url(),
        builder.clone().requestFactory(requestFactory),
        tokenProvider,
        objectMapper);
  }

  /** Configures OAuth2 client-credentials tokens unless the application supplies its own. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnMissingBean(SdsAccessTokenProvider.class)
  static class Oauth2TokenConfiguration {

    @Bean
    SdsAccessTokenProvider sdsAccessTokenProvider(
        @Qualifier("sdsOauth2AuthorizedClientManager") OAuth2AuthorizedClientManager manager,
        SdsProperties properties) {
      return new Oauth2SdsAccessTokenProvider(
          manager, properties.clientRegistrationId(), properties.principalName());
    }

    @Bean("sdsOauth2AuthorizedClientManager")
    @ConditionalOnMissingBean(name = "sdsOauth2AuthorizedClientManager")
    OAuth2AuthorizedClientManager sdsOauth2AuthorizedClientManager(SdsProperties properties) {
      SdsProperties.Oauth2 oauth2 = properties.oauth2();
      if (oauth2 == null) {
        throw new IllegalStateException(
            "laa.springboot.starter.sds.oauth2 must be configured unless an "
                + "SdsAccessTokenProvider bean is provided");
      }
      ClientRegistration registration =
          ClientRegistration.withRegistrationId(properties.clientRegistrationId())
              .clientId(oauth2.clientId())
              .clientSecret(oauth2.clientSecret())
              .scope(oauth2.scope())
              .tokenUri(oauth2.tokenUri())
              .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
              .build();
      var registrations = new InMemoryClientRegistrationRepository(registration);
      var clients = new InMemoryOAuth2AuthorizedClientService(registrations);
      var manager =
          new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
      manager.setAuthorizedClientProvider(
          OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
      return manager;
    }
  }
}
