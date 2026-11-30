# LAA Spring Boot SDS Starter

Helps LAA services (for example Civil Apply, Manage and Decide) onboard to Secure Document
Storage (SDS). Consumers code against a technology-neutral `DocumentStorage` interface; the
starter hides the SDS HTTP API, its versioning, OAuth2 authentication, timeouts and response
handling.

## Structure

| Package | Purpose | Spring Boot dependency |
| ------- | ------- | ---------------------- |
| `uk.gov.laa.springboot.documentstorage` | Public contract: `DocumentStorage`, `DocumentCatalogue`, `DocumentBatchStorage`, `DocumentScanner` and their request, result and exception types | None |
| `uk.gov.laa.springboot.sds.client` | SDS client: `SdsDocumentClient`, `SdsDocumentStorageFactory`, `SdsApiVersion`, `SdsAccessTokenProvider`; version adapters are package-private | None (uses `spring-web` `RestClient` and Jackson) |
| `uk.gov.laa.springboot.sds` | Auto-configuration, properties, OAuth2 token provider and `SpringDocumentUploads` helpers | Yes |

The contract and client packages do not depend on Spring Boot, so they can later be extracted
into a standalone library with this starter becoming a thin wrapper.
`DocumentStorageArchitectureTest` enforces these package boundaries with ArchUnit.

## Onboarding

1. Add the dependency:

   ```groovy
   dependencies {
       implementation 'uk.gov.laa.springboot:laa-spring-boot-starter-sds:<version>'
   }
   ```

1. Configure SDS. Supply secrets through the deployment platform's secret mechanism:

   ```yaml
   laa:
     springboot:
       starter:
         sds:
           enabled: true
           url: https://sds.example
           oauth2:
             client-id: ${SDS_CLIENT_ID}
             client-secret: ${SDS_CLIENT_SECRET}
             scope: api://sds/.default
             token-uri: https://identity.example/tenant/oauth2/v2.0/token
   ```

1. Inject the narrowest contract interface you need and use it.

### Properties

All properties use the prefix `laa.springboot.starter.sds`.

| Property | Default | Description |
| -------- | ------- | ----------- |
| `enabled` | `false` | Enables the starter |
| `url` | (required) | SDS base URL |
| `api-version` | `v1` | SDS adapter version; unsupported values fail startup |
| `client-registration-id` | `sds` | OAuth2 client registration identifier |
| `principal-name` | `laa-sds-client` | Service principal used for token caching |
| `connect-timeout` | `5s` | Connection timeout |
| `read-timeout` | `30s` | Response timeout |
| `oauth2.*` | (required unless a custom token provider is defined) | Client-credentials settings |

Here `v1` identifies the starter's adapter for the current unversioned SDS API. Supporting a new
SDS API version requires a new adapter; consumers then only change `api-version`.

## Contract interfaces

The starter registers one `SdsDocumentClient` bean that implements every interface below. Inject
only the interface your code needs, so it stays independent of SDS and easy to replace in tests.

| Interface | Operations | SDS endpoints |
| --------- | ---------- | ------------- |
| `DocumentStorage` | `uploadDocument`, `uploadOrReplaceDocument`, `getDownloadUrl`, `deleteDocument` | `POST /save_file`, `PUT /save_or_update_file`, `GET /get_file`, `DELETE /delete_files` |
| `DocumentCatalogue` | `getVersionHistory`, `findDocuments` | `GET /get_file_details`, `GET /file_search` |
| `DocumentBatchStorage` | `uploadOrReplaceDocuments` | `PUT /bulk_upload` |
| `DocumentScanner` | `scanForViruses`, `scanForSuspiciousContent` | `PUT /virus_check_file`, `PUT /scan_for_suspicious_content` |

If an application defines its own `DocumentStorage` bean, the SDS client is not registered, so
the other interfaces are not available either.

## Document operations

```java
DocumentUploadResult result =
    storage.uploadDocument(SpringDocumentUploads.fromMultipartFile("case-123/report.pdf", file));
String reference = result.storageReference();
URI temporaryDownloadUrl = storage.getDownloadUrl(reference);
storage.deleteDocument(reference);
```

Without Spring types, build the request directly:

```java
storage.uploadDocument(
    new DocumentUploadRequest("case-123/report.pdf", () -> Files.newInputStream(path), size));
```

- **Upload:** keys may contain folder segments but must not start or end with `/` or contain
  empty segments. Existing documents are never overwritten; a duplicate key fails with
  `CONFLICT`. Content is streamed once using the declared length.
- **Upload or replace:** stores the document whether or not the key exists. Where SDS keeps
  versions, the previous content remains as an earlier version.
  `DocumentUploadResult.replacedExisting()` reports whether a document was replaced.
- **Version ID:** `versionId()` is `null` when SDS versioning is not enabled.
- **Download URL:** returns the short-lived URL issued by SDS, not document bytes. Treat it as a
  credential: do not log or store it, and disclose it only to authorised users. Missing documents
  fail with `NOT_FOUND`.
- **Delete:** deletes all versions. Deleting a missing document succeeds.
- **Version history:** returns every version of one document, with size and last-modified time.
  Missing documents fail with `NOT_FOUND`.
- **Search:** returns one page of references whose keys start with a prefix. Pages hold 1 to
  1000 references; use `DocumentSearch.nextPage(page)` while `page.hasMorePages()` is true.
- **Bulk upload:** uploads or replaces several documents in one request. Keys must be unique and
  in the same folder. Each document succeeds or fails independently and gets its own
  `DocumentBatchUploadOutcome` (`Uploaded` or `Failed`), in request order. The batch is not
  atomic.
- **Scans:** scan content without storing it. Uploads are already virus scanned, so call these
  only to check content before deciding to store it. `scanForSuspiciousContent` checks CSV or
  XML content; XML is detected from the media type. Both return `CLEAN` or `FLAGGED`. `FLAGGED`
  means a threat was found or the content could not be read in the expected format; SDS does
  not distinguish these.
- **Failures:** `DocumentStorageException` exposes a `reason()` of `REJECTED`, `CONFLICT`,
  `UNAVAILABLE` or `NOT_FOUND`. Messages never include upstream response details; where a
  client or token failure caused the error, it is kept as the exception cause for internal
  diagnostics only. Do not return cause messages to API clients. Invalid keys, filenames,
  media types, searches and batches throw `IllegalArgumentException`.

File format policy, business metadata, document relationships, authorisation and retention
remain the consuming application's responsibility. SDS applies its own validation and scanning.

## Customisation

- Define an `SdsAccessTokenProvider` bean to supply tokens another way; `oauth2.*` is then not
  required. The provider must return a valid token without the `Bearer` prefix.
- Define a `DocumentStorage` bean to replace the SDS implementation entirely, for example with a
  test double.
- Outside Spring Boot, use `SdsDocumentStorageFactory.create(...)`.

## Upgrading from earlier snapshots

- `uploadDocument(String, Resource, long)` is replaced by `uploadDocument(DocumentUploadRequest)`;
  use `SpringDocumentUploads.fromResource(...)`.
- `retrieveDocument` is renamed `getDownloadUrl`.
- `uploadDocument(UUID, MultipartFile)` and `cleanupFailedUpload` are removed; use
  `SpringDocumentUploads.fromMultipartFile(...)` and `deleteDocument`.
- `SdsDocumentStorage`, `SdsV1DocumentStorage` and the `sdsRestClient` bean are no longer public.
- `DocumentStorage` has a new `uploadOrReplaceDocument` method; custom implementations must add
  it.
- `SdsDocumentStorageFactory.create(...)` and the auto-configured bean now return
  `SdsDocumentClient`, which still implements `DocumentStorage`.
- Uploads no longer send `replacement_filename`. SDS rejects a replacement filename that matches
  the original, so earlier snapshots failed every upload against a real SDS.

## Testing

Unit and configuration tests are included in this module. Applications can replace the
`DocumentStorage` bean with a test double when testing their own workflows. The tests use mocked
HTTP responses based on the SDS source and OpenAPI document; they have not been run against a
real SDS environment.
