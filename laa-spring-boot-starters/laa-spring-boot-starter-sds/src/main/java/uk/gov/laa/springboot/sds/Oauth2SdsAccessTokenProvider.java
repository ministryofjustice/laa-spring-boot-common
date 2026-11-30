package uk.gov.laa.springboot.sds;

import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException;
import uk.gov.laa.springboot.sds.client.SdsAccessTokenProvider;

/** Obtains SDS access tokens using the OAuth2 client-credentials grant. */
public class Oauth2SdsAccessTokenProvider implements SdsAccessTokenProvider {

  private final OAuth2AuthorizedClientManager manager;
  private final String clientRegistrationId;
  private final String principalName;

  /**
   * Creates a token provider.
   *
   * @param manager the OAuth2 authorised client manager
   * @param clientRegistrationId the client registration to authorise
   * @param principalName the service principal name
   */
  public Oauth2SdsAccessTokenProvider(
      OAuth2AuthorizedClientManager manager, String clientRegistrationId, String principalName) {
    this.manager = manager;
    this.clientRegistrationId = clientRegistrationId;
    this.principalName = principalName;
  }

  @Override
  public String getAccessToken() {
    OAuth2AuthorizedClient client;
    try {
      client =
          manager.authorize(
              OAuth2AuthorizeRequest.withClientRegistrationId(clientRegistrationId)
                  .principal(principalName)
                  .build());
    } catch (RuntimeException e) {
      throw new DocumentStorageException(DocumentStorageException.Reason.UNAVAILABLE, e);
    }
    if (client == null || client.getAccessToken() == null) {
      throw new DocumentStorageException(DocumentStorageException.Reason.UNAVAILABLE);
    }
    return client.getAccessToken().getTokenValue();
  }
}
