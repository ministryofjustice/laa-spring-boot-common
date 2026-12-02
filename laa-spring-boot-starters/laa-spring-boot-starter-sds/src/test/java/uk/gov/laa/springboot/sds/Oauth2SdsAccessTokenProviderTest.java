package uk.gov.laa.springboot.sds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2Error;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException;

@DisplayName("OAuth2 SDS access token provider")
class Oauth2SdsAccessTokenProviderTest {

  private final OAuth2AuthorizedClientManager manager = mock(OAuth2AuthorizedClientManager.class);
  private final Oauth2SdsAccessTokenProvider provider =
      new Oauth2SdsAccessTokenProvider(manager, "sds", "claims-service");

  @Test
  @DisplayName("returns the access token authorised for the service principal")
  void returnsTokenForServicePrincipal() {
    var registration =
        ClientRegistration.withRegistrationId("sds")
            .clientId("client")
            .clientSecret("secret")
            .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
            .tokenUri("https://identity.example/token")
            .build();
    var token =
        new OAuth2AccessToken(
            OAuth2AccessToken.TokenType.BEARER,
            "sds-token",
            Instant.now(),
            Instant.now().plusSeconds(300),
            Set.of());
    when(manager.authorize(any()))
        .thenReturn(new OAuth2AuthorizedClient(registration, "claims-service", token));

    assertThat(provider.getAccessToken()).isEqualTo("sds-token");
    var captor = ArgumentCaptor.forClass(OAuth2AuthorizeRequest.class);
    verify(manager).authorize(captor.capture());
    assertThat(captor.getValue().getClientRegistrationId()).isEqualTo("sds");
    assertThat(captor.getValue().getPrincipal().getName()).isEqualTo("claims-service");
  }

  @Test
  @DisplayName("maps an authorisation failure to unavailable and keeps its cause")
  void mapsAuthorisationFailureToUnavailable() {
    when(manager.authorize(any()))
        .thenThrow(new OAuth2AuthorizationException(new OAuth2Error("invalid_client")));

    assertThatThrownBy(provider::getAccessToken)
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(DocumentStorageException.Reason.UNAVAILABLE);
              assertThat(e.getMessage()).doesNotContain("invalid_client");
              assertThat(e.getCause()).isInstanceOf(OAuth2AuthorizationException.class);
            });
  }

  @Test
  @DisplayName("maps a missing authorised client to unavailable")
  void mapsMissingClientToUnavailable() {
    when(manager.authorize(any())).thenReturn(null);

    assertThatThrownBy(provider::getAccessToken).isInstanceOf(DocumentStorageException.class);
  }
}
