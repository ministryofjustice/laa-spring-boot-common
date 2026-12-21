# LAA SpringBoot OAuth2 Starter

Provides OAuth2 resource-server authentication with endpoint authorization driven by
role and scope mappings.

## Prerequisites

Before implementing this starter, make sure the required Microsoft Entra app registrations, app
roles and delegated scopes have already been created. The starter can only validate and authorize
roles and scopes that Entra is configured to issue in access tokens.

## Usage

```groovy
dependencies {
    implementation 'uk.gov.justice.service.laa:laa-spring-boot-starter-oauth2'
}
```

Configure the starter to accept JWTs from trusted tenants. Use the same `tenants` list for both
single-tenant and multi-tenant services:

```yaml
laa:
  springboot.starter:
    oauth2:
      resourceserver:
        jwt:
          tenants:
            - issuer-uri: https://issuer-one.example
              audiences:
                - api://example-audience
            - issuer-uri: https://issuer-two.example
              audiences:
                - api://example-audience
```

The starter uses Spring Security's servlet `JwtIssuerAuthenticationManagerResolver` to select the
tenant by JWT issuer, then validates the tenant's issuer, signature and accepted audiences.

Services can still provide standard Spring resource-server configuration or a custom `JwtDecoder`
when they need to override the starter's tenant resolver, but the starter-owned tenant config is the
recommended path.

## Choosing an example

The `examples` directory contains starter configurations for the common migration shapes:

- `scopes-only.yml` - use when only a UI calls your API, and the UI uses delegated access. In this
  model the access token contains scopes, and endpoint authorization is configured with
  `authorized-scopes`.
- `roles-only.yml` - use for application M2M access, where a backend service, queue consumer,
  scheduled job or Lambda-style workload calls your API without a signed-in user. In this model the
  access token contains app roles, and endpoint authorization is configured with `authorized-roles`.
  Some teams may temporarily use roles for a UI calling an API while delegated authorization support
  is being added to the application.
- `roles-and-scopes.yml` - use when both a UI and backend services call your API. Configure UI
  delegated permissions under `authorized-scopes`, and backend application permissions under
  `authorized-roles`.
- `multi-tenant.yml` - use only when your API must accept tokens from more than one Entra tenant.
  For example, this may be needed when an application from an external MOJ tenant needs to call your
  API. Single-tenant configuration should remain the default unless there is a clear cross-tenant
  requirement.

## Migrating from auth to oauth2 starter

See the [migration guide](MIGRATION_GUIDE.md) for guidance on migrating an existing API from
`laa-spring-boot-starter-auth` API key authentication to OAuth2. During migration, both starters can
protect the same endpoint paths. Bearer-token requests are handled by the OAuth2 starter, and
non-bearer authentication-header values continue to be handled by the API key starter.

Configure endpoint authorization mappings:

```yaml
laa.springboot.starter.oauth2:
  authorized-roles: '[
      {
          "name": "GROUP1",
          "uris": [
              "/resource1/requires-group1-role/**"
          ]
      }
  ]'
  authorized-scopes: '[
      {
          "name": "claims:read",
          "uris": [
              {
                  "method": ["GET"],
                  "uri": "/resource1/scope-only/**"
              }
          ]
      }
  ]'
  unprotected-uris: ["/actuator/**"]
```

Any configured roles and scopes must also be defined on the corresponding Microsoft Entra app
registration. The starter authorizes requests from the `roles` and scope claims in the access token;
Entra will only include those claims when the app registration exposes the roles/scopes and the
calling application has been assigned or granted them.

Keep the roles and scopes configured in each application's YAML or AWS Secrets Manager values in
line with the roles and scopes created in Entra. If Entra issues a valid token containing a role or
scope that is not configured for the requested endpoint, the token can still authenticate
successfully, but endpoint authorization will fail with access denied.

These mappings only apply endpoint-level authorization: they decide whether a caller can access a
URI and HTTP method. For scope-based delegated user access, any additional business-level
authorization, such as checking whether the signed-in user can access a specific record, library,
author or book, must be implemented separately in the application. For app-only M2M access, the
role normally authorizes the calling application rather than an individual user.

## Security event metrics

The starter logs every rejected request as a structured security event: `AUTHENTICATION_FAILURE`
(outcome `FAILURE`) for a missing or invalid token, and `AUTHORIZATION_DENIED` (outcome `DENIED`)
for a token without the role or scope an endpoint needs. It can also count them, so you can alert
on a spike. Counting is off by default and needs Micrometer, which Spring Boot Actuator provides.

```yaml
laa:
  springboot:
    starter:
      oauth2:
        security-events:
          metrics:
            enabled: true
            # Optional. Prometheus exposes security.events as security_events_total.
            name: security.events
```

The counter is tagged with `event_type` and `outcome`, and both series start at zero, so the first
event shows as an increase. To count your own security events in the same metric, inject the
recorder and fall back to a no-op when counting is off:

```java
public MySecurityEventLogger(ObjectProvider<SecurityEventRecorder> recorder) {
  this.recorder = recorder.getIfAvailable(() -> SecurityEventRecorder.NONE);
  this.recorder.register("INPUT_REJECTED", "DENIED");
}
```

## Mocking auth in tests

The starter includes `StubJwtDecoder` and `StubJwtToken` test helpers under:
`uk.gov.laa.springboot.oauth2.testsupport`.

Example test configuration:

```java
@TestConfiguration
class TestJwtConfig {
  @Bean
  JwtDecoder jwtDecoder() {
    return StubJwtDecoder.of(
        new StubJwtToken("token-group1", "client-a", new String[]{"GROUP1"}, null, Map.of()),
        new StubJwtToken("token-scope", "client-b", null,
            new String[]{"claims:read"}, Map.of()));
  }
}
```
