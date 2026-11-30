---
goal: Integrate the LAA OAuth2 starter into the Claims Data API without interrupting API key callers
version: 1.0
date_created: 2026-11-26
status: 'Planned'
tags: [feature, oauth2, migration, claims-api]
---

# Introduction

![Status: Planned](https://img.shields.io/badge/status-Planned-blue)

This plan describes a phased migration of `laa-data-claims-api` from API keys to OAuth2
bearer access tokens. It does not authorise implementing production permissions until the
owners have supplied the caller inventory, Entra registration details and endpoint access
matrix. Paths beginning `claims-data/` refer to the sibling repository
`/Users/siddharth.shroff/LAA/laa-data-claims-api`; paths beginning
`laa-spring-boot-starters/` refer to this repository.

## 1. Requirements & Constraints

- **REQ-001**: Preserve existing endpoint URLs and API-key access during migration; use
  OAuth2 and API-key chains on the same routes.
- **REQ-002**: Validate JWT signature, issuer, expiration and audience using the
  starter's trusted-tenant configuration. Do not rely on token decoding alone.
- **REQ-003**: Map approved Entra application roles and, only where needed, delegated
  scopes to explicit HTTP methods and paths. Default unmapped requests to denied.
- **REQ-004**: Preserve health checks, API documentation, `/exports` and both non-web
  scheduled jobs, subject to their existing access requirements.
- **SEC-001**: The starter performs endpoint-level authorisation only. Delegated users
  additionally require application-level checks for access to specific claims,
  submissions and organisations.
- **SEC-002**: Role and scope mappings are alternatives, not an AND condition. The
  starter does not establish that a token with a role is app-only. Where an endpoint
  must exclude delegated callers, implement and test an explicit token-type policy.
- **SEC-003**: Keep credentials and real bearer tokens out of source, logs and plans.
  Keep the existing API-key secret unchanged until its consumers have migrated.
- **SEC-004**: Do not activate `StubJwtDecoder` or `StubJwtToken` in deployed profiles.
  Stub-based tests do not prove signature, issuer or audience validation.
- **CON-001**: The claims service already uses Gradle plugin `4.1.1` and imports the
  matching common-library BOM. The local `v4.1.1` tag contains both starters and their
  bearer/API-key routing; verify the resolved artifacts before using them.
- **CON-002**: The starter requires at least one role or scope mapping and, unless a
  decoder or resolver is supplied, at least one trusted issuer with an audience.
- **CON-003**: The two chains identify bearer requests by the exact `Bearer ` prefix
  on `Authorization`. Keep the API-key header as `Authorization` during coexistence.
- **GUD-001**: Default to one tenant. Add further issuers only when explicitly approved.
- **PAT-001**: Keep the current `main` and `preview` environment overrides and use the
  established deployment configuration mechanism rather than committing secrets.

## 2. Implementation Steps

### Implementation Phase 1

- GOAL-001: Establish the identity, access and deployment prerequisites.
- Completion criteria: the API owner has approved an endpoint/caller matrix and the
  identity owner has verified test access tokens and issuer/audience values.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-001 | Inventory callers, API keys, endpoint paths and HTTP methods using `claims-data/api/open-api-specification.yml`, `claims-data/service/src/main/resources/application-main.yaml`, `application-preview.yaml` and the deployment-owned `AUTHORIZED_CLIENTS` and `AUTHORIZED_ROLES` values. Include `/exports`, generated and non-OpenAPI endpoints. Record each caller's migration owner and required access without recording credentials. | | |
| TASK-002 | Obtain approval for a matrix of caller, environment, role or scope, method, path and required record-level checks. Use app roles for machine-to-machine callers; add delegated scopes only for confirmed user-delegated callers. Do not infer access from the existing local `ALL` role. | | |
| TASK-003 | Have the identity owner configure the Claims API Entra app registration, approved app roles, any delegated scopes, client assignments and consent. Record each environment's exact token `iss`, `aud`, `roles` and, where applicable, `scp` claim names and values. Confirm the application ID URI used by clients to request the API; do not assume it equals the JWT audience. | | |
| TASK-004 | Locate the deployment repository or mechanism that supplies environment variables, and verify how it provides `AUTHORIZED_CLIENTS`, `AUTHORIZED_ROLES` and `UNPROTECTED_URIS`. Confirm outbound access to the trusted issuer's discovery and signing-key endpoints. Do not add a dependency on an unidentified deployment path. | | |
| TASK-005 | Run `./gradlew :claims-data:service:dependencyInsight --dependency laa-spring-boot-starter-auth --configuration runtimeClasspath` in the claims repository. After TASK-006, run the same command for `laa-spring-boot-starter-oauth2`. Confirm both resolve to compatible artifacts with the chain-routing behaviour in the `v4.1.1` source. Stop if artifacts cannot be resolved or differ. | | |

### Implementation Phase 2

- GOAL-002: Add both security chains and environment-specific configuration.
- Dependencies: TASK-001 to TASK-004. TASK-005's OAuth2 resolution check follows TASK-006.
- Completion criteria: web and non-web application contexts start in every supported
  profile, and no existing API-key permission or public endpoint is unintentionally changed.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-006 | Add `implementation 'uk.gov.justice.service.laa:laa-spring-boot-starter-oauth2'` alongside the existing auth dependency in `claims-data/service/build.gradle`. Retain the existing `4.1.1` plugin and BOM unless TASK-005 identifies a verified incompatibility. | | |
| TASK-007 | Configure `laa.springboot.starter.oauth2.resourceserver.jwt.tenants` and `authorized-roles` and/or `authorized-scopes` in `claims-data/service/src/main/resources/application-main.yaml` and `application-preview.yaml`. Bind issuer, audience and JSON mappings to separately named deployment variables `OAUTH2_ISSUER_URI`, `OAUTH2_AUDIENCE`, `OAUTH2_AUTHORIZED_ROLES` and `OAUTH2_AUTHORIZED_SCOPES`; supply actual approved values through the mechanism identified by TASK-004. Use `[]` for a deliberately unused mapping type, never for both. Preserve existing `auth` values. | | |
| TASK-008 | Set `laa.springboot.starter.oauth2.scopes-claim-path: scp` for Entra delegated tokens after TASK-003 confirms that claim. Supply the same approved unprotected paths to both starters, including the health and documentation paths currently supplied through `UNPROTECTED_URIS`. Check both with and without a bearer header. | | |
| TASK-009 | Provide a safe local and test configuration: use a test-only `JwtDecoder` bean and deterministic role/scope mappings in dedicated test configuration; ensure existing integration, BDD and Pact contexts still start. Never put test decoders on the main runtime classpath as active beans or substitute test issuer values in deployed profiles. | | |
| TASK-010 | Update `claims-data/service/src/main/java/uk/gov/justice/laa/dstew/payments/claimsdata/config/NullSecurityConfig.java` and its cron-job configuration so both OAuth2 security auto-configurations, including the tenant resolver and endpoint manager, are excluded for `replication-summary-cronjob` and `draft-submission-expiry-cronjob`. Verify both jobs start as non-web applications without OAuth2 tenant settings. | | |
| TASK-011 | Inspect the generated `/v3/api-docs` and Swagger UI with both starters enabled. If their default OpenAPI beans conflict or omit a supported scheme, add an application-owned `OpenAPI` bean documenting API-key and bearer authentication as alternatives; preserve anonymous documentation access. Do not assume the documented scheme controls runtime authorisation. | | |

### Implementation Phase 3

- GOAL-003: Prove authentication, authorisation and operational compatibility.
- Dependencies: Phase 2.
- Completion criteria: all tests in section 6 pass, including real signature and issuer
  validation, both cron profiles and an environment smoke test.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-012 | Add integration tests under `claims-data/service/src/integrationTest/java/uk/gov/justice/laa/dstew/payments/claimsdata/` for the two real chains: API key success, bearer success, invalid credentials, denied role/scope, method and path restrictions, and public endpoints. Use representative claims, submissions and exports paths from the approved matrix. | | |
| TASK-013 | Add tests using locally signed JWTs and a controlled issuer/JWK endpoint, or an equivalent isolated real decoder setup, to verify invalid signature, unknown issuer, incorrect audience and expired token are rejected. Keep separate stub tests for claim conversion and routing. | | |
| TASK-014 | Add tests for both cron profiles and for context startup with no mappings, no tenant, and malformed mappings. Run `./gradlew :claims-data:service:test :claims-data:service:integrationTest` and `./gradlew :claims-data:service:bddTest -Dcucumber.filter.tags='@Regression'`; run `:claims-data:service:pactTest` when its broker and credentials are available. Record exact outcomes. Docker and configured package access are prerequisites where required. | | |
| TASK-015 | In a non-production environment, obtain an Entra token using an approved client credential flow and call an approved route. Verify actual issuer, audience, role or `scp`, successful authorised access, denied unauthorised access, API-key continuity, health checks and both job starts. Do not record the token. | | |

### Implementation Phase 4

- GOAL-004: Migrate consumers and retire API keys only after explicit acceptance.
- Dependencies: Phase 3.
- Completion criteria: each inventoried consumer has switched, the rollback window has
  closed and API keys no longer authenticate.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-016 | Migrate each caller in the approved inventory, first in non-production and then production. Machine callers request an access token for the API's configured application ID URI with `/.default`, then send `Authorization: Bearer <access-token>`. Delegated callers use their approved delegated flow and scope; the starter is not an on-behalf-of client. | | |
| TASK-017 | Monitor authentication outcomes and caller migration status without logging credentials. Keep the prior image, API-key configuration and secrets available for an agreed rollback window. Revert to the previously verified image and configuration if critical callers fail; confirm API-key and health checks after rollback. | | |
| TASK-018 | After every caller is confirmed migrated and the rollback window has closed, remove the auth starter, API-key configuration and obsolete deployment secrets; remove only the API-key-specific exclusion from `NullSecurityConfig`. Update affected integration, BDD, Pact and Bruno callers, rerun the tests, and explicitly verify old API keys fail. Revoke credentials through the owning secret system. | | |

### Configuration example

This illustrates structure only; `Claims.Read` is an example, not an approved permission.
Replace it with the authorised mapping from TASK-002. Environment variables must be
supplied by the deployment mechanism; do not use this sample as a production policy.

```yaml
laa:
  springboot.starter:
    oauth2:
      resourceserver:
        jwt:
          tenants:
            - issuer-uri: ${OAUTH2_ISSUER_URI}
              audiences:
                - ${OAUTH2_AUDIENCE}
      authorized-roles: ${OAUTH2_AUTHORIZED_ROLES}
      authorized-scopes: ${OAUTH2_AUTHORIZED_SCOPES:[]}
      scopes-claim-path: scp
      unprotected-uris: ${UNPROTECTED_URIS}
```

For example, the value of `OAUTH2_AUTHORIZED_ROLES` could be the JSON string
`[{"name":"Claims.Read","uris":[{"method":["GET"],"uri":"/api/v2/claims"}]}]`.
That single example does not cover the claims API. JSON mappings, issuer and audience
must come from the approved environment-specific matrix and identity configuration.

## 3. Alternatives

- **ALT-001**: Replace the API-key starter immediately. Rejected because existing clients
  and tests still send API keys.
- **ALT-002**: Create separate versioned OAuth2 endpoints. Rejected because authentication
  can migrate independently of the API contract.
- **ALT-003**: Use only mock tokens. Rejected because mocks do not validate signing keys,
  issuer, expiration or audience.

## 4. Dependencies

- **DEP-001**: Available, compatible `4.1.1` common-library artifacts and Gradle plugin.
- **DEP-002**: Entra API registration, trusted tenant, correct audience and approved
  application assignments or delegated consent.
- **DEP-003**: Deployment configuration owner, non-production test client and client owners.
- **DEP-004**: Docker for integration/BDD tests and package access for Gradle resolution.

## 5. Files

- **FILE-001**: `claims-data/service/build.gradle` and `settings.gradle`: dependency and
  existing plugin/BOM version.
- **FILE-002**: `claims-data/service/src/main/resources/application.yml`,
  `application-main.yaml` and `application-preview.yaml`: existing and new configuration.
- **FILE-003**: `claims-data/service/src/main/java/uk/gov/justice/laa/dstew/payments/claimsdata/config/NullSecurityConfig.java`:
  non-web profile exclusions.
- **FILE-004**: `claims-data/service/src/integrationTest/`, `src/test/`, `src/bddTest/`
  and `src/pactTest/`: tests and test configuration.
- **FILE-005**: `claims-data/api/open-api-specification.yml` and the runtime OpenAPI
  configuration: endpoint inventory and authentication documentation.
- **FILE-006**: Deployment-owned environment configuration and `bruno/`: exact deployment
  paths require discovery in TASK-004; migrate request collections when callers switch.

## 6. Testing

- **TEST-001**: For each approved role/scope and path/method, assert allow and deny cases;
  include an unmapped endpoint and a token without the required authority.
- **TEST-002**: Assert valid and invalid API keys, valid bearer tokens, missing credentials,
  malformed bearer tokens and no cross-chain fallback.
- **TEST-003**: With actual JWT verification, reject expired tokens, incorrect signatures,
  untrusted issuers and incorrect audiences. Test signing-key discovery and rotation.
- **TEST-004**: Assert `scp` conversion for delegated tokens and enforce any required
  app-only versus delegated policy and record-level checks.
- **TEST-005**: Verify both public and protected endpoints, Swagger's documented schemes,
  `/exports`, management port health and each non-web cron profile.
- **TEST-006**: Run the commands in TASK-014 and the environment checks in TASK-015.

## 7. Risks & Assumptions

- **RISK-001**: The production caller list, roles, scopes and Entra identifiers are not
  available in the checked-in source; Phase 1 is a mandatory gate.
- **RISK-002**: The starter reads `scope` by default, whereas Entra delegated tokens
  commonly use `scp`; configure and test the actual issued claim.
- **RISK-003**: The starter matches any configured role OR scope, and does not by itself
  distinguish app-only from delegated tokens or enforce claim ownership.
- **RISK-004**: `EndpointAccessManager` normalises authority prefixes without filtering by
  type. Avoid role/scope names beginning with `ROLE_` or `SCOPE_`, and test cross-type
  authorisation before relying on role/scope separation.
- **RISK-005**: `NullSecurityConfig` currently excludes only API-key security; adding the
  OAuth2 starter without addressing both OAuth2 auto-configurations may break cron jobs.
- **RISK-006**: A shared path configured as unprotected on only one chain is not passed
  through to the other chain; each chain must be configured independently.
- **ASSUMPTION-001**: Existing API-key values remain valid for the migration and rollback
  window; confirm with the service owner before rollout.
- **ASSUMPTION-002**: A signed token in the intended environment contains the expected
  issuer, audience and claim values; confirm rather than deriving them from examples.

## 8. Related Specifications / Further Reading

- [OAuth2 starter README](../laa-spring-boot-starters/laa-spring-boot-starter-oauth2/README.md)
- [API-key migration guide](../laa-spring-boot-starters/laa-spring-boot-starter-oauth2/MIGRATION_GUIDE.md)
- [Spring Security OAuth2 resource server JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)
- [Microsoft identity platform access-token claims](https://learn.microsoft.com/en-us/entra/identity-platform/access-token-claims-reference)
