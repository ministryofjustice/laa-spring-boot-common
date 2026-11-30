package uk.gov.laa.springboot.sds.client;

/** Supplies bearer access tokens for calls to SDS. */
@FunctionalInterface
public interface SdsAccessTokenProvider {

  /**
   * Returns a valid access token for SDS.
   *
   * @return a non-blank access token, without the {@code Bearer} prefix
   */
  String getAccessToken();
}
