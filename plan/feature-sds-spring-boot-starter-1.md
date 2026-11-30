---
goal: Extract SDS document storage as a reusable Spring Boot starter
version: 1.0
date_created: 2026-11-18
last_updated: 2026-11-18
owner: LAA Data Claims
status: 'Completed'
tags: [feature, architecture, spring-boot, sds]
---

# Introduction

![Status: Completed](https://img.shields.io/badge/status-Completed-brightgreen)

Create a Spring Boot starter in `laa-spring-boot-common` that provides SDS document upload and
cleanup behind a provider-neutral storage contract. The claims API will not be wired to the starter
until the artifact is published.

## 1. Requirements & Constraints

- **REQ-001**: Add `laa-spring-boot-starter-sds` under `laa-spring-boot-starters`.
- **REQ-002**: Expose a provider-neutral `DocumentStorage` contract for upload and compensating cleanup.
- **REQ-003**: Keep SDS HTTP, multipart, OAuth client-credentials, and SDS response handling inside the starter.
- **REQ-004**: Enable auto-configuration only when `laa.springboot.starter.sds.enabled=true`.
- **REQ-005**: Keep the claims API-specific `EvidenceFileStorage` adapter outside the shared starter.
- **CON-001**: Do not modify or wire the claims API repository in this change.
- **CON-002**: Match the Boot 4 / Jackson 3 dependencies and conventions on the common repository's current branch.
- **SEC-001**: Do not include client secrets in property string representations or logs.
- **GUD-001**: Provide a custom `DocumentStorage` bean override point.

## 2. Implementation Steps

### Implementation Phase 1

- GOAL-001: Add the reusable SDS starter and its auto-configuration.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-001 | Add the starter Gradle project, dependencies, and settings entry. | ✅ | 2026-11-18 |
| TASK-002 | Add the public storage contract, sanitized exception, SDS implementation, validated properties, OAuth client, and conditional auto-configuration. | ✅ | 2026-11-18 |

### Implementation Phase 2

- GOAL-002: Document and verify starter use and behavior.

| Task | Description | Completed | Date |
|------|-------------|-----------|------|
| TASK-003 | Add starter README usage and configuration examples; list it in the common repository README. | ✅ | 2026-11-18 |
| TASK-004 | Add tests for upload, cleanup, OAuth request setup, configuration validation, auto-configuration enablement, and custom-bean back-off. | ✅ | 2026-11-18 |
| TASK-005 | Run focused starter tests, Checkstyle, formatting, and relevant repository checks; verify the final diff. | ✅ | 2026-11-18 |

## 3. Alternatives

- **ALT-001**: Keep the SDS module in the claims API and add only a wrapper starter; rejected because it would leave the provider implementation outside the reusable artifact.
- **ALT-002**: Put the claims API's `EvidenceFileStorage` contract in the common repository; rejected because it couples a shared infrastructure starter to one application's evidence capability.

## 4. Dependencies

- **DEP-001**: Spring Boot 4.1 managed dependencies from `laa-spring-boot-dependencies`.
- **DEP-002**: Spring RestClient, Spring Security OAuth2 Client, Jakarta Validation, and Jackson 3.
- **DEP-003**: SDS upload and deletion API contracts currently implemented by the claims API SDS module.

## 5. Files

- **FILE-001**: `settings.gradle` — include the SDS starter project.
- **FILE-002**: `laa-spring-boot-starters/laa-spring-boot-starter-sds/build.gradle` — configure dependencies and publication.
- **FILE-003**: `laa-spring-boot-starters/laa-spring-boot-starter-sds/src/main/java/uk/gov/laa/springboot/sds/` — public contract, properties, auto-configuration, and SDS adapter.
- **FILE-004**: `laa-spring-boot-starters/laa-spring-boot-starter-sds/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` — register auto-configuration.
- **FILE-005**: `laa-spring-boot-starters/laa-spring-boot-starter-sds/src/test/java/uk/gov/laa/springboot/sds/` — starter tests.
- **FILE-006**: `laa-spring-boot-starters/laa-spring-boot-starter-sds/README.md` and root `README.md` — usage documentation and starter listing.

## 6. Testing

- **TEST-001**: Verify storage uploads, sanitizes provider failures, validates opaque references, and handles cleanup outcomes.
- **TEST-002**: Verify the starter is inactive by default, validates configuration when enabled, and backs off when a custom storage bean exists.
- **TEST-003**: Verify OAuth client credentials are attached only to the SDS RestClient.
- **TEST-004**: Run the starter test task, Checkstyle, formatting, and `git diff --check`.

## 7. Risks & Assumptions

- **RISK-001**: SDS endpoint behavior or payload expectations may change independently of the starter; preserve current tested wire behavior.
- **RISK-002**: A published starter requires downstream services to select a compatible released artifact version before integration.
- **ASSUMPTION-001**: The shared starter should expose `DocumentStorage`, while each consuming service retains its own application-specific adapter.
- **ASSUMPTION-002**: Starter properties use the common repository namespace `laa.springboot.starter.sds`.

## 8. Related Specifications / Further Reading

- `laa-spring-boot-starters/laa-spring-boot-starter-oauth2/README.md`
- `laa-spring-boot-starters/laa-spring-boot-starter-export/README.md`
- `laa-data-claims-certificated-api` SDS module and `EvidenceFileStorage` adapter
