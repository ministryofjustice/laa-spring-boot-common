package uk.gov.laa.springboot.sds.client;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.ObjectMapper;
import uk.gov.laa.springboot.documentstorage.DocumentBatchUploadOutcome;
import uk.gov.laa.springboot.documentstorage.DocumentScanRequest;
import uk.gov.laa.springboot.documentstorage.DocumentSearch;
import uk.gov.laa.springboot.documentstorage.DocumentSearchPage;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException.Reason;
import uk.gov.laa.springboot.documentstorage.DocumentUploadRequest;
import uk.gov.laa.springboot.documentstorage.DocumentUploadResult;
import uk.gov.laa.springboot.documentstorage.DocumentVersion;
import uk.gov.laa.springboot.documentstorage.ScanResult;
import uk.gov.laa.springboot.documentstorage.SuspiciousContentCheck;
import uk.gov.laa.springboot.documentstorage.SuspiciousContentScanRequest;

/** {@link SdsDocumentClient} backed by SDS API v1. */
final class SdsV1DocumentStorage implements SdsDocumentClient {

  private static final Logger LOG = LoggerFactory.getLogger(SdsV1DocumentStorage.class);
  private static final ParameterizedTypeReference<Map<String, Integer>> DELETE_RESULTS =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<Map<String, SdsV1Messages.BulkUploadFileResult>>
      BULK_UPLOAD_RESULTS = new ParameterizedTypeReference<>() {};
  private static final Set<HttpStatus> REJECTED_CONTENT_STATUSES =
      EnumSet.of(
          HttpStatus.BAD_REQUEST,
          HttpStatus.LENGTH_REQUIRED,
          HttpStatus.CONTENT_TOO_LARGE,
          HttpStatus.UNSUPPORTED_MEDIA_TYPE,
          HttpStatus.UNPROCESSABLE_CONTENT);
  private static final Set<HttpStatus> REJECTED_SCAN_STATUSES =
      EnumSet.of(
          HttpStatus.LENGTH_REQUIRED,
          HttpStatus.CONTENT_TOO_LARGE,
          HttpStatus.UNSUPPORTED_MEDIA_TYPE,
          HttpStatus.UNPROCESSABLE_CONTENT);
  private static final Set<HttpStatus> CONFIRMED_DELETE_RESULTS =
      EnumSet.of(HttpStatus.NO_CONTENT, HttpStatus.NOT_FOUND);
  private static final Map<SuspiciousContentCheck, String> SCAN_TYPES =
      Map.of(
          SuspiciousContentCheck.SQL_INJECTION, "sql_injection_check",
          SuspiciousContentCheck.HTML_TAGS, "html_tag_check",
          SuspiciousContentCheck.JAVASCRIPT_URLS, "javascript_url_check",
          SuspiciousContentCheck.SPREADSHEET_FORMULA_CHARACTERS, "excel_char_check");

  private final RestClient client;
  private final ObjectMapper objectMapper;

  SdsV1DocumentStorage(RestClient client, ObjectMapper objectMapper) {
    this.client = client;
    this.objectMapper = objectMapper;
  }

  @Override
  public DocumentUploadResult uploadDocument(DocumentUploadRequest request) {
    String key = request.storageKey();
    SdsStorageKeys.validateUploadKey(key);
    SdsV1Messages.UploadResponse response = saveFile(toUploadBody(request));
    requireNewlyStored(response);
    return toUploadResult(key, response);
  }

  @Override
  public DocumentUploadResult uploadOrReplaceDocument(DocumentUploadRequest request) {
    String key = request.storageKey();
    SdsStorageKeys.validateUploadKey(key);
    UploadExchange exchange = saveOrUpdateFile(toUploadBody(request));
    requireStoredOrReplaced(exchange);
    return toUploadResult(key, exchange.response());
  }

  @Override
  public URI getDownloadUrl(String storageReference) {
    SdsStorageKeys.validateReference(storageReference);
    SdsV1Messages.RetrieveResponse response = getFile(storageReference);
    if (response == null || isBlank(response.fileUrl())) {
      throw unexpectedResponse("retrieve", null);
    }
    return toDownloadUri(response.fileUrl());
  }

  @Override
  public void deleteDocument(String storageReference) {
    SdsStorageKeys.validateReference(storageReference);
    Map<String, Integer> results = deleteFile(storageReference);
    Integer result = results == null ? null : results.get(storageReference);
    if (!isConfirmedDeletion(result)) {
      throw unexpectedResponse("delete", null);
    }
  }

  @Override
  public List<DocumentVersion> getVersionHistory(String storageReference) {
    SdsStorageKeys.validateReference(storageReference);
    SdsV1Messages.FileDetailsResponse response = getFileDetails(storageReference);
    if (response == null || response.versionHistory() == null) {
      throw unexpectedResponse("file details", null);
    }
    List<DocumentVersion> versions =
        response.versionHistory().stream()
            .filter(version -> version != null && storageReference.equals(version.key()))
            .map(SdsV1DocumentStorage::toDocumentVersion)
            .toList();
    if (versions.isEmpty()) {
      throw new DocumentStorageException(Reason.NOT_FOUND);
    }
    return versions;
  }

  @Override
  public DocumentSearchPage findDocuments(DocumentSearch search) {
    Objects.requireNonNull(search, "search must not be null");
    SdsV1Messages.FileSearchResponse response = searchFiles(search);
    if (response == null || response.files() == null || response.files().contains(null)) {
      throw unexpectedResponse("file search", null);
    }
    String token = isBlank(response.continuationToken()) ? null : response.continuationToken();
    return new DocumentSearchPage(response.files(), token);
  }

  @Override
  public List<DocumentBatchUploadOutcome> uploadOrReplaceDocuments(
      List<DocumentUploadRequest> requests) {
    String folder = validateBatch(requests);
    Map<String, SdsV1Messages.BulkUploadFileResult> results =
        bulkUpload(toBulkUploadBody(folder, requests));
    if (results == null) {
      throw unexpectedResponse("bulk upload", null);
    }
    return requests.stream()
        .map(DocumentUploadRequest::storageKey)
        .map(key -> toBatchOutcome(key, results.get(SdsStorageKeys.filenameOf(key))))
        .toList();
  }

  @Override
  public ScanResult scanForViruses(DocumentScanRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    return scan("virus scan", "/virus_check_file", toScanBody(request), Map.of());
  }

  @Override
  public ScanResult scanForSuspiciousContent(SuspiciousContentScanRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    MultiValueMap<String, HttpEntity<?>> body = toScanBody(request.document());
    request.checks().stream().map(SCAN_TYPES::get).sorted().forEach(type -> body.add(
        "scan_types", new HttpEntity<>(type)));
    return scan(
        "suspicious content scan",
        "/scan_for_suspicious_content?delimiter={delimiter}",
        body,
        Map.of("delimiter", String.valueOf(request.delimiter())));
  }

  private SdsV1Messages.UploadResponse saveFile(MultiValueMap<String, HttpEntity<?>> body) {
    return call(
        "upload",
        () ->
            client
                .post()
                .uri("/save_file")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .exchange(
                    (req, res) -> {
                      HttpStatusCode status = res.getStatusCode();
                      if (!status.isSameCodeAs(HttpStatus.CREATED)) {
                        throw failure("upload", status, contentFailureReason(status));
                      }
                      return res.bodyTo(SdsV1Messages.UploadResponse.class);
                    }));
  }

  private UploadExchange saveOrUpdateFile(MultiValueMap<String, HttpEntity<?>> body) {
    return call(
        "save or update",
        () ->
            client
                .put()
                .uri("/save_or_update_file")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .exchange(
                    (req, res) -> {
                      HttpStatusCode status = res.getStatusCode();
                      if (!isStoredOrReplaced(status)) {
                        throw failure("save or update", status, contentFailureReason(status));
                      }
                      return new UploadExchange(
                          status, res.bodyTo(SdsV1Messages.UploadResponse.class));
                    }));
  }

  private SdsV1Messages.RetrieveResponse getFile(String storageReference) {
    return call(
        "retrieve",
        () ->
            client
                .get()
                .uri("/get_file?file_key={key}", storageReference)
                .exchange(
                    (req, res) -> {
                      requireFound("retrieve", res.getStatusCode());
                      return res.bodyTo(SdsV1Messages.RetrieveResponse.class);
                    }));
  }

  private Map<String, Integer> deleteFile(String storageReference) {
    return call(
        "delete",
        () ->
            client
                .delete()
                .uri("/delete_files?file_keys={key}", storageReference)
                .exchange(
                    (req, res) -> {
                      requireOk("delete", res.getStatusCode());
                      return res.bodyTo(DELETE_RESULTS);
                    }));
  }

  private SdsV1Messages.FileDetailsResponse getFileDetails(String storageReference) {
    return call(
        "file details",
        () ->
            client
                .get()
                .uri("/get_file_details?file_key={key}", storageReference)
                .exchange(
                    (req, res) -> {
                      requireFound("file details", res.getStatusCode());
                      return res.bodyTo(SdsV1Messages.FileDetailsResponse.class);
                    }));
  }

  private SdsV1Messages.FileSearchResponse searchFiles(DocumentSearch search) {
    return call(
        "file search",
        () ->
            client
                .get()
                .uri(builder -> toSearchUri(builder, search))
                .exchange(
                    (req, res) -> {
                      requireOk("file search", res.getStatusCode());
                      return res.bodyTo(SdsV1Messages.FileSearchResponse.class);
                    }));
  }

  private Map<String, SdsV1Messages.BulkUploadFileResult> bulkUpload(
      MultiValueMap<String, HttpEntity<?>> body) {
    return call(
        "bulk upload",
        () ->
            client
                .put()
                .uri("/bulk_upload")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .exchange(
                    (req, res) -> {
                      HttpStatusCode status = res.getStatusCode();
                      if (!status.isSameCodeAs(HttpStatus.OK)) {
                        throw failure("bulk upload", status, contentFailureReason(status));
                      }
                      return res.bodyTo(BULK_UPLOAD_RESULTS);
                    }));
  }

  private ScanResult scan(
      String operation,
      String uri,
      MultiValueMap<String, HttpEntity<?>> body,
      Map<String, String> uriVariables) {
    return call(
        operation,
        () ->
            client
                .put()
                .uri(uri, uriVariables)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .exchange((req, res) -> toScanResult(operation, res.getStatusCode())));
  }

  private <T> T call(String operation, Supplier<T> request) {
    try {
      return request.get();
    } catch (DocumentStorageException e) {
      throw e;
    } catch (RuntimeException e) {
      LOG.warn("SDS {} failed: {}", operation, e.getClass().getSimpleName());
      throw new DocumentStorageException(Reason.UNAVAILABLE, e);
    }
  }

  private MultiValueMap<String, HttpEntity<?>> toUploadBody(DocumentUploadRequest request) {
    var parts = new MultipartBodyBuilder();
    addFilePart(parts, "file", request);
    addFolderPart(parts, SdsStorageKeys.folderOf(request.storageKey()));
    return parts.build();
  }

  private MultiValueMap<String, HttpEntity<?>> toBulkUploadBody(
      String folder, List<DocumentUploadRequest> requests) {
    var parts = new MultipartBodyBuilder();
    requests.forEach(request -> addFilePart(parts, "files", request));
    addFolderPart(parts, folder);
    return parts.build();
  }

  private static MultiValueMap<String, HttpEntity<?>> toScanBody(DocumentScanRequest request) {
    SdsStorageKeys.validateFilename(request.filename());
    MediaType mediaType = MediaType.parseMediaType(request.mediaType());
    var content =
        new DocumentContentResource(
            request.content(), request.contentLength(), request.filename());
    var parts = new MultipartBodyBuilder();
    parts.part("file", content).contentType(mediaType);
    return parts.build();
  }

  private static void addFilePart(
      MultipartBodyBuilder parts, String name, DocumentUploadRequest request) {
    var content =
        new DocumentContentResource(
            request.content(),
            request.contentLength(),
            SdsStorageKeys.filenameOf(request.storageKey()));
    parts.part(name, content).contentType(MediaType.APPLICATION_OCTET_STREAM);
  }

  private void addFolderPart(MultipartBodyBuilder parts, String folder) {
    parts.part("body", writeJson(new SdsV1Messages.UploadRequest(folder)));
  }

  private String writeJson(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (RuntimeException e) {
      throw new DocumentStorageException(Reason.UNAVAILABLE, e);
    }
  }

  private static URI toSearchUri(UriBuilder builder, DocumentSearch search) {
    builder
        .path("/file_search")
        .queryParam("prefix", "{prefix}")
        .queryParam("page_size", search.pageSize());
    if (search.continuationToken() == null) {
      return builder.build(search.prefix());
    }
    return builder
        .queryParam("continuation_token", "{token}")
        .build(search.prefix(), search.continuationToken());
  }

  private static String validateBatch(List<DocumentUploadRequest> requests) {
    if (requests == null || requests.isEmpty()) {
      throw new IllegalArgumentException("Batch must contain at least one document");
    }
    Set<String> keys = new HashSet<>();
    Set<String> folders = new HashSet<>();
    for (DocumentUploadRequest request : requests) {
      Objects.requireNonNull(request, "Batch must not contain null requests");
      SdsStorageKeys.validateUploadKey(request.storageKey());
      if (!keys.add(request.storageKey())) {
        throw new IllegalArgumentException("Batch must not contain the same key more than once");
      }
      folders.add(SdsStorageKeys.folderOf(request.storageKey()));
    }
    if (folders.size() > 1) {
      throw new IllegalArgumentException("Batch documents must all be in the same folder");
    }
    return folders.iterator().next();
  }

  private static DocumentBatchUploadOutcome toBatchOutcome(
      String key, SdsV1Messages.BulkUploadFileResult result) {
    if (result == null || result.outcomes() == null || result.outcomes().isEmpty()) {
      throw unexpectedResponse("bulk upload", null);
    }
    SdsV1Messages.BulkUploadOutcome outcome = result.outcomes().getLast();
    if (outcome == null || outcome.statusCode() == null) {
      throw unexpectedResponse("bulk upload", null);
    }
    HttpStatusCode status = HttpStatusCode.valueOf(outcome.statusCode());
    if (!isStoredOrReplaced(status)) {
      LOG.warn("SDS bulk upload of one document failed with HTTP status {}", status.value());
      return new DocumentBatchUploadOutcome.Failed(key, batchFailureReason(status));
    }
    if (isBlank(result.checksum())) {
      throw unexpectedResponse("bulk upload", null);
    }
    return new DocumentBatchUploadOutcome.Uploaded(
        new DocumentUploadResult(
            key,
            result.checksum(),
            toVersionId(outcome.versionId()),
            status.isSameCodeAs(HttpStatus.OK)));
  }

  private static DocumentVersion toDocumentVersion(SdsV1Messages.FileVersion version) {
    if (isBlank(version.versionId())
        || version.latest() == null
        || version.size() == null
        || isBlank(version.lastModified())) {
      throw unexpectedResponse("file details", null);
    }
    return new DocumentVersion(
        version.versionId(), version.latest(), version.size(), toInstant(version.lastModified()));
  }

  private static Instant toInstant(String value) {
    try {
      return OffsetDateTime.parse(value).toInstant();
    } catch (DateTimeParseException e) {
      throw unexpectedResponse("file details", e);
    }
  }

  private static DocumentUploadResult toUploadResult(
      String key, SdsV1Messages.UploadResponse response) {
    return new DocumentUploadResult(
        key,
        response.checksum(),
        toVersionId(response.versionId()),
        response.fileAlreadyExisted());
  }

  private static String toVersionId(String value) {
    return isBlank(value) || SdsV1Messages.VERSIONING_NOT_ENABLED.equals(value) ? null : value;
  }

  private static void requireNewlyStored(SdsV1Messages.UploadResponse response) {
    if (!isCompleteUpload(response) || response.fileAlreadyExisted()) {
      throw unexpectedResponse("upload", null);
    }
  }

  private static void requireStoredOrReplaced(UploadExchange exchange) {
    SdsV1Messages.UploadResponse response = exchange.response();
    if (!isCompleteUpload(response)
        || response.fileAlreadyExisted() != exchange.status().isSameCodeAs(HttpStatus.OK)) {
      throw unexpectedResponse("save or update", null);
    }
  }

  private static boolean isCompleteUpload(SdsV1Messages.UploadResponse response) {
    return response != null
        && !isBlank(response.success())
        && !isBlank(response.checksum())
        && response.fileAlreadyExisted() != null;
  }

  private static boolean isStoredOrReplaced(HttpStatusCode status) {
    return status.isSameCodeAs(HttpStatus.CREATED) || status.isSameCodeAs(HttpStatus.OK);
  }

  private static void requireOk(String operation, HttpStatusCode status) {
    if (!status.isSameCodeAs(HttpStatus.OK)) {
      throw failure(operation, status, Reason.UNAVAILABLE);
    }
  }

  private static void requireFound(String operation, HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.NOT_FOUND)) {
      throw new DocumentStorageException(Reason.NOT_FOUND);
    }
    requireOk(operation, status);
  }

  private static ScanResult toScanResult(String operation, HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.OK)) {
      return ScanResult.CLEAN;
    }
    if (status.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
      return ScanResult.FLAGGED;
    }
    HttpStatus knownStatus = HttpStatus.resolve(status.value());
    Reason reason =
        REJECTED_SCAN_STATUSES.contains(knownStatus) ? Reason.REJECTED : Reason.UNAVAILABLE;
    throw failure(operation, status, reason);
  }

  private static Reason contentFailureReason(HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.CONFLICT)) {
      return Reason.CONFLICT;
    }
    HttpStatus knownStatus = HttpStatus.resolve(status.value());
    return REJECTED_CONTENT_STATUSES.contains(knownStatus) ? Reason.REJECTED : Reason.UNAVAILABLE;
  }

  private static Reason batchFailureReason(HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.CONFLICT)) {
      return Reason.CONFLICT;
    }
    return status.is4xxClientError() ? Reason.REJECTED : Reason.UNAVAILABLE;
  }

  private static boolean isConfirmedDeletion(Integer result) {
    return result != null && CONFIRMED_DELETE_RESULTS.contains(HttpStatus.resolve(result));
  }

  private static URI toDownloadUri(String value) {
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      throw unexpectedResponse("retrieve", e);
    }
    if (!isAbsoluteHttpUrl(uri)) {
      throw unexpectedResponse("retrieve", null);
    }
    return uri;
  }

  private static boolean isAbsoluteHttpUrl(URI uri) {
    String scheme = uri.getScheme();
    return uri.isAbsolute()
        && ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
        && !isBlank(uri.getHost());
  }

  private static DocumentStorageException failure(
      String operation, HttpStatusCode status, Reason reason) {
    LOG.warn("SDS {} failed with HTTP status {}", operation, status.value());
    return new DocumentStorageException(reason);
  }

  private static DocumentStorageException unexpectedResponse(String operation, Throwable cause) {
    LOG.warn("SDS {} returned an unexpected response body", operation);
    return new DocumentStorageException(Reason.UNAVAILABLE, cause);
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private record UploadExchange(HttpStatusCode status, SdsV1Messages.UploadResponse response) {}
}
