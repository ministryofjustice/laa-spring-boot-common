package uk.gov.laa.springboot.sds;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.web.client.RestClient;
import uk.gov.laa.springboot.documentstorage.DocumentBatchStorage;
import uk.gov.laa.springboot.documentstorage.DocumentCatalogue;
import uk.gov.laa.springboot.documentstorage.DocumentScanner;
import uk.gov.laa.springboot.documentstorage.DocumentStorage;
import uk.gov.laa.springboot.documentstorage.DocumentUploadRequest;
import uk.gov.laa.springboot.documentstorage.DocumentUploadResult;
import uk.gov.laa.springboot.sds.client.SdsAccessTokenProvider;
import uk.gov.laa.springboot.sds.client.SdsApiVersion;

@DisplayName("SDS auto-configuration")
class SdsAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(SdsAutoConfiguration.class, ObjectMapperConfig.class))
          .withBean(RestClient.Builder.class, RestClient::builder);

  @Test
  @DisplayName("creates no beans unless explicitly enabled")
  void disabledByDefault() {
    runner.run(
        context -> {
          assertThat(context).hasNotFailed();
          assertThat(context).doesNotHaveBean(DocumentStorage.class);
          assertThat(context).doesNotHaveBean(SdsProperties.class);
        });
  }

  @Test
  @DisplayName("binds configured properties and applies defaults")
  void bindsConfiguredPropertiesAndDefaults() {
    configuredRunner()
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              SdsProperties properties = context.getBean(SdsProperties.class);
              assertThat(properties.apiVersion()).isEqualTo(SdsApiVersion.V1);
              assertThat(properties.url()).isEqualTo("https://sds.example");
              assertThat(properties.clientRegistrationId()).isEqualTo("sds");
              assertThat(properties.principalName()).isEqualTo("laa-sds-client");
              assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
              assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(30));
              assertThat(properties.oauth2().clientId()).isEqualTo("claims-client");
              assertThat(properties.oauth2().tokenUri())
                  .isEqualTo("https://identity.example/test-tenant/token");
            });
  }

  @Test
  @DisplayName("binds overridden properties")
  void bindsOverriddenProperties() {
    configuredRunner()
        .withPropertyValues(
            "laa.springboot.starter.sds.api-version=v1",
            "laa.springboot.starter.sds.client-registration-id=custom",
            "laa.springboot.starter.sds.principal-name=claims-service",
            "laa.springboot.starter.sds.connect-timeout=2s",
            "laa.springboot.starter.sds.read-timeout=1m")
        .run(
            context -> {
              SdsProperties properties = context.getBean(SdsProperties.class);
              assertThat(properties.clientRegistrationId()).isEqualTo("custom");
              assertThat(properties.principalName()).isEqualTo("claims-service");
              assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
              assertThat(properties.readTimeout()).isEqualTo(Duration.ofMinutes(1));
            });
  }

  @Test
  @DisplayName("creates SDS document storage with an OAuth2 token provider")
  void createsDocumentStorageAndOauth2TokenProvider() {
    configuredRunner()
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context).hasSingleBean(DocumentStorage.class);
              assertThat(context).hasSingleBean(DocumentCatalogue.class);
              assertThat(context).hasSingleBean(DocumentBatchStorage.class);
              assertThat(context).hasSingleBean(DocumentScanner.class);
              assertThat(context.getBean(SdsAccessTokenProvider.class))
                  .isInstanceOf(Oauth2SdsAccessTokenProvider.class);
              assertThat(context.getBean("sdsOauth2AuthorizedClientManager"))
                  .isInstanceOf(AuthorizedClientServiceOAuth2AuthorizedClientManager.class);
            });
  }

  @Test
  @DisplayName("fails startup when enabled without SDS configuration")
  void enabledWithoutConfigurationFailsAtStartup() {
    runner
        .withPropertyValues("laa.springboot.starter.sds.enabled=true")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  @DisplayName("fails startup without OAuth2 settings or a custom token provider")
  void missingOauth2WithoutCustomTokenProviderFailsAtStartup() {
    runner
        .withPropertyValues(
            "laa.springboot.starter.sds.enabled=true",
            "laa.springboot.starter.sds.url=https://sds.example")
        .run(
            context ->
                assertThat(context)
                    .getFailure()
                    .rootCause()
                    .hasMessageContaining("SdsAccessTokenProvider"));
  }

  @Test
  @DisplayName("uses a custom token provider without OAuth2 settings")
  void customTokenProviderDoesNotRequireOauth2() {
    runner
        .withPropertyValues(
            "laa.springboot.starter.sds.enabled=true",
            "laa.springboot.starter.sds.url=https://sds.example")
        .withBean(SdsAccessTokenProvider.class, () -> () -> "custom-token")
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context).hasSingleBean(DocumentStorage.class);
              assertThat(context).doesNotHaveBean("sdsOauth2AuthorizedClientManager");
            });
  }

  @Test
  @DisplayName("fails startup when enabled with a blank client secret")
  void enabledWithBlankSecretFailsAtStartup() {
    configuredRunner()
        .withPropertyValues("laa.springboot.starter.sds.oauth2.client-secret=")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  @DisplayName("fails startup for an unsupported SDS API version")
  void unsupportedApiVersionFailsAtStartup() {
    configuredRunner()
        .withPropertyValues("laa.springboot.starter.sds.api-version=v2")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  @DisplayName("backs off when the application defines its own document storage")
  void backsOffWhenApplicationDefinesDocumentStorage() {
    configuredRunner()
        .withBean(DocumentStorage.class, TestDocumentStorage::new)
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context.getBean(DocumentStorage.class))
                  .isInstanceOf(TestDocumentStorage.class);
            });
  }

  @Test
  @DisplayName("does not expose the client secret in properties output")
  void propertiesDoNotExposeSecret() {
    var oauth2 =
        new SdsProperties.Oauth2(
            "claims-client", "test-secret", "api://sds/.default", "https://identity.example");
    assertThat(oauth2.toString()).doesNotContain("test-secret");
  }

  private ApplicationContextRunner configuredRunner() {
    return runner.withPropertyValues(
        "laa.springboot.starter.sds.enabled=true",
        "laa.springboot.starter.sds.url=https://sds.example",
        "laa.springboot.starter.sds.oauth2.client-id=claims-client",
        "laa.springboot.starter.sds.oauth2.client-secret=test-secret",
        "laa.springboot.starter.sds.oauth2.scope=api://sds/.default",
        "laa.springboot.starter.sds.oauth2.token-uri=https://identity.example/test-tenant/token");
  }

  private static class TestDocumentStorage implements DocumentStorage {
    @Override
    public DocumentUploadResult uploadDocument(DocumentUploadRequest request) {
      return new DocumentUploadResult(request.storageKey(), "checksum", "version");
    }

    @Override
    public DocumentUploadResult uploadOrReplaceDocument(DocumentUploadRequest request) {
      return uploadDocument(request);
    }

    @Override
    public URI getDownloadUrl(String storageReference) {
      return URI.create("https://example.test/document");
    }

    @Override
    public void deleteDocument(String storageReference) {}
  }
}
