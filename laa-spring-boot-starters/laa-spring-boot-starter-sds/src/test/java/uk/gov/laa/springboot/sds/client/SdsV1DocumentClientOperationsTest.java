package uk.gov.laa.springboot.sds.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;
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

@DisplayName("SDS v1 document client operations")
class SdsV1DocumentClientOperationsTest {

  private static final String BASE = "https://sds.example";
  private static final byte[] PDF = "%PDF-1.7".getBytes(StandardCharsets.UTF_8);
  private static final byte[] CSV = "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8);

  private MockRestServiceServer server;
  private SdsDocumentClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client =
        SdsDocumentStorageFactory.create(
            SdsApiVersion.V1, BASE, builder, () -> "token-123", new ObjectMapper());
  }

  private static DocumentUploadRequest upload(String key) {
    return new DocumentUploadRequest(key, () -> new ByteArrayInputStream(PDF), PDF.length);
  }

  private static DocumentScanRequest csv(String filename) {
    return new DocumentScanRequest(
        filename, "text/csv", () -> new ByteArrayInputStream(CSV), CSV.length);
  }

  private static RequestMatcher bodyContains(String... values) {
    return request ->
        assertThat(((MockClientHttpRequest) request).getBodyAsString()).contains(values);
  }

  private static void assertFailure(ThrowingCallable call, Reason reason) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(reason);
              assertThat(e.getMessage()).doesNotContain("upstream");
            });
  }

  @Nested
  @DisplayName("upload or replace")
  class UploadOrReplace {

    @ParameterizedTest(name = "HTTP {0} with file_already_existed={1}")
    @DisplayName("reports whether an existing document was replaced")
    @CsvSource({"201, false", "200, true"})
    void reportsReplacement(int status, boolean existed) {
      server
          .expect(requestTo(BASE + "/save_or_update_file"))
          .andExpect(method(HttpMethod.PUT))
          .andExpect(
              bodyContains(
                  "name=\"file\"; filename=\"evidence.pdf\"", "\"folder\":\"case/123\""))
          .andExpect(
              request ->
                  assertThat(((MockClientHttpRequest) request).getBodyAsString())
                      .doesNotContain("replacement_filename"))
          .andRespond(
              withStatus(HttpStatus.valueOf(status))
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(
                      "{\"success\":\"Saved\",\"checksum\":\"abc\",\"version_id\":\"v2\","
                          + "\"file_already_existed\":"
                          + existed
                          + "}"));

      DocumentUploadResult result = client.uploadOrReplaceDocument(upload("case/123/evidence.pdf"));

      assertThat(result)
          .isEqualTo(new DocumentUploadResult("case/123/evidence.pdf", "abc", "v2", existed));
      server.verify();
    }

    @Test
    @DisplayName("returns no version ID when SDS versioning is not enabled")
    void mapsVersioningNotEnabledToNull() {
      server
          .expect(requestTo(BASE + "/save_or_update_file"))
          .andRespond(
              withStatus(HttpStatus.CREATED)
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(
                      "{\"success\":\"Saved\",\"checksum\":\"abc\","
                          + "\"version_id\":\"Versioning not enabled\","
                          + "\"file_already_existed\":false}"));

      assertThat(client.uploadOrReplaceDocument(upload("a.pdf")).versionId()).isNull();
    }

    @ParameterizedTest
    @DisplayName("treats a status that contradicts the response body as unavailable")
    @CsvSource({"201, true", "200, false"})
    void rejectsContradictoryResponse(int status, boolean existed) {
      server
          .expect(requestTo(BASE + "/save_or_update_file"))
          .andRespond(
              withStatus(HttpStatus.valueOf(status))
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(
                      "{\"success\":\"Saved\",\"checksum\":\"abc\",\"file_already_existed\":"
                          + existed
                          + "}"));

      assertFailure(() -> client.uploadOrReplaceDocument(upload("a.pdf")), Reason.UNAVAILABLE);
    }

    @ParameterizedTest
    @DisplayName("maps SDS HTTP failures to storage failure reasons")
    @CsvSource({"400, REJECTED", "411, REJECTED", "422, REJECTED", "500, UNAVAILABLE"})
    void mapsFailures(int status, Reason reason) {
      server
          .expect(requestTo(BASE + "/save_or_update_file"))
          .andRespond(withStatus(HttpStatus.valueOf(status)).body("upstream detail"));

      assertFailure(() -> client.uploadOrReplaceDocument(upload("a.pdf")), reason);
    }

    @Test
    @DisplayName("rejects a malformed storage key before calling SDS")
    void rejectsInvalidKey() {
      assertThatThrownBy(() -> client.uploadOrReplaceDocument(upload("/a.pdf")))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("version history")
  class VersionHistory {

    @Test
    @DisplayName("returns only the versions of the exact document requested")
    void returnsVersionsForExactKey() {
      server
          .expect(requestTo(BASE + "/get_file_details?file_key=case%2Fa.pdf"))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {"version_history":[
                    {"Key":"case/a.pdf","VersionId":"v2","IsLatest":true,"Size":320,
                     "LastModified":"2026-04-24T13:39:38+00:00"},
                    {"Key":"case/a.pdf.bak","VersionId":"x1","IsLatest":true,"Size":1,
                     "LastModified":"2026-04-24T13:39:38+00:00"},
                    {"Key":"case/a.pdf","VersionId":"v1","IsLatest":false,"Size":260,
                     "LastModified":"2026-04-23T08:51:26+01:00"}
                  ]}
                  """,
                  MediaType.APPLICATION_JSON));

      assertThat(client.getVersionHistory("case/a.pdf"))
          .containsExactly(
              new DocumentVersion("v2", true, 320, Instant.parse("2026-04-24T13:39:38Z")),
              new DocumentVersion("v1", false, 260, Instant.parse("2026-04-23T07:51:26Z")));
      server.verify();
    }

    @ParameterizedTest
    @DisplayName("maps a missing document to not found")
    @ValueSource(
        strings = {
          "",
          "{\"version_history\":[{\"Key\":\"case/a.pdf.bak\",\"VersionId\":\"x\","
              + "\"IsLatest\":true,\"Size\":1,\"LastModified\":\"2026-04-24T13:39:38+00:00\"}]}"
        })
    void mapsMissingDocumentToNotFound(String body) {
      var response =
          body.isEmpty()
              ? withStatus(HttpStatus.NOT_FOUND)
              : withSuccess(body, MediaType.APPLICATION_JSON);
      server
          .expect(requestTo(BASE + "/get_file_details?file_key=case%2Fa.pdf"))
          .andRespond(response);

      assertFailure(() -> client.getVersionHistory("case/a.pdf"), Reason.NOT_FOUND);
    }

    @ParameterizedTest
    @DisplayName("treats an incomplete version history as unavailable")
    @ValueSource(
        strings = {
          "{}",
          "{\"version_history\":[{\"Key\":\"a.pdf\",\"IsLatest\":true,\"Size\":1,"
              + "\"LastModified\":\"2026-04-24T13:39:38+00:00\"}]}",
          "{\"version_history\":[{\"Key\":\"a.pdf\",\"VersionId\":\"v\",\"IsLatest\":true,"
              + "\"Size\":1,\"LastModified\":\"yesterday\"}]}"
        })
    void rejectsIncompleteHistory(String body) {
      server
          .expect(requestTo(BASE + "/get_file_details?file_key=a.pdf"))
          .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

      assertFailure(() -> client.getVersionHistory("a.pdf"), Reason.UNAVAILABLE);
    }

    @Test
    @DisplayName("rejects a blank reference before calling SDS")
    void rejectsBlankReference() {
      assertThatThrownBy(() -> client.getVersionHistory(" "))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("search")
  class Search {

    @Test
    @DisplayName("returns the first page and its continuation token")
    void returnsFirstPage() {
      server
          .expect(requestTo(BASE + "/file_search?prefix=case%2F1%20%26&page_size=2"))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  "{\"files\":[\"case/1 &/a.pdf\",\"case/1 &/b.pdf\"],"
                      + "\"continuation_token\":\"t+1/=\"}",
                  MediaType.APPLICATION_JSON));

      DocumentSearchPage page = client.findDocuments(DocumentSearch.firstPage("case/1 &", 2));

      assertThat(page.storageReferences()).containsExactly("case/1 &/a.pdf", "case/1 &/b.pdf");
      assertThat(page.continuationToken()).isEqualTo("t+1/=");
      assertThat(page.hasMorePages()).isTrue();
      server.verify();
    }

    @Test
    @DisplayName("sends the continuation token for the next page and detects the last page")
    void fetchesNextPage() {
      var first = new DocumentSearchPage(List.of("a"), "t+1/=");
      server
          .expect(
              requestTo(
                  BASE + "/file_search?prefix=&page_size=1000&continuation_token=t%2B1%2F%3D"))
          .andRespond(withSuccess("{\"files\":[]}", MediaType.APPLICATION_JSON));

      DocumentSearchPage page =
          client.findDocuments(DocumentSearch.firstPage("", 1000).nextPage(first));

      assertThat(page.storageReferences()).isEmpty();
      assertThat(page.hasMorePages()).isFalse();
      server.verify();
    }

    @ParameterizedTest
    @DisplayName("treats a failed or malformed search as unavailable")
    @ValueSource(strings = {"{}", "{\"files\":[null]}", "not json"})
    void rejectsMalformedSearch(String body) {
      server
          .expect(requestTo(BASE + "/file_search?prefix=&page_size=10"))
          .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

      assertFailure(
          () -> client.findDocuments(DocumentSearch.firstPage("", 10)), Reason.UNAVAILABLE);
    }

    @Test
    @DisplayName("maps an SDS search error to unavailable")
    void mapsSearchErrorToUnavailable() {
      server
          .expect(requestTo(BASE + "/file_search?prefix=&page_size=10"))
          .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("upstream"));

      assertFailure(
          () -> client.findDocuments(DocumentSearch.firstPage("", 10)), Reason.UNAVAILABLE);
    }
  }

  @Nested
  @DisplayName("bulk upload")
  class BulkUpload {

    @Test
    @DisplayName("uploads every document in one request and returns outcomes in request order")
    void uploadsBatch() {
      server
          .expect(requestTo(BASE + "/bulk_upload"))
          .andExpect(method(HttpMethod.PUT))
          .andExpect(
              bodyContains(
                  "name=\"files\"; filename=\"a.pdf\"",
                  "name=\"files\"; filename=\"b.pdf\"",
                  "name=\"files\"; filename=\"c.pdf\"",
                  "\"folder\":\"case/1\""))
          .andRespond(
              withSuccess(
                  """
                  {"c.pdf":{"filename":"c.pdf","positions":[2],
                     "outcomes":[{"status_code":415,"detail":"upstream"}],"checksum":null},
                   "a.pdf":{"filename":"a.pdf","positions":[0],
                     "outcomes":[{"status_code":201,"detail":"saved","version_id":"v1"}],
                     "checksum":"ca"},
                   "b.pdf":{"filename":"b.pdf","positions":[1],
                     "outcomes":[{"status_code":200,"detail":"updated","version_id":"v9"}],
                     "checksum":"cb"}}
                  """,
                  MediaType.APPLICATION_JSON));

      List<DocumentBatchUploadOutcome> outcomes =
          client.uploadOrReplaceDocuments(
              List.of(upload("case/1/a.pdf"), upload("case/1/b.pdf"), upload("case/1/c.pdf")));

      assertThat(outcomes)
          .containsExactly(
              new DocumentBatchUploadOutcome.Uploaded(
                  new DocumentUploadResult("case/1/a.pdf", "ca", "v1", false)),
              new DocumentBatchUploadOutcome.Uploaded(
                  new DocumentUploadResult("case/1/b.pdf", "cb", "v9", true)),
              new DocumentBatchUploadOutcome.Failed("case/1/c.pdf", Reason.REJECTED));
      server.verify();
    }

    @ParameterizedTest
    @DisplayName("maps a per-document failure status to a failure reason")
    @CsvSource({"400, REJECTED", "409, CONFLICT", "500, UNAVAILABLE"})
    void mapsDocumentFailures(int status, Reason reason) {
      server
          .expect(requestTo(BASE + "/bulk_upload"))
          .andRespond(
              withSuccess(
                  "{\"a.pdf\":{\"filename\":\"a.pdf\",\"outcomes\":[{\"status_code\":"
                      + status
                      + "}]}}",
                  MediaType.APPLICATION_JSON));

      assertThat(client.uploadOrReplaceDocuments(List.of(upload("a.pdf"))))
          .containsExactly(new DocumentBatchUploadOutcome.Failed("a.pdf", reason));
    }

    @ParameterizedTest
    @DisplayName("treats a response missing a document's outcome as unavailable")
    @ValueSource(
        strings = {
          "{}",
          "{\"a.pdf\":{\"outcomes\":[]}}",
          "{\"a.pdf\":{\"outcomes\":[{\"detail\":\"saved\"}]}}",
          "{\"a.pdf\":{\"outcomes\":[{\"status_code\":201}],\"checksum\":null}}"
        })
    void rejectsIncompleteResponse(String body) {
      server
          .expect(requestTo(BASE + "/bulk_upload"))
          .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

      assertFailure(
          () -> client.uploadOrReplaceDocuments(List.of(upload("a.pdf"))), Reason.UNAVAILABLE);
    }

    @ParameterizedTest
    @DisplayName("maps a whole-batch HTTP failure to a failure reason")
    @CsvSource({"400, REJECTED", "413, REJECTED", "422, REJECTED", "500, UNAVAILABLE"})
    void mapsBatchFailures(int status, Reason reason) {
      server
          .expect(requestTo(BASE + "/bulk_upload"))
          .andRespond(withStatus(HttpStatus.valueOf(status)).body("upstream"));

      assertFailure(() -> client.uploadOrReplaceDocuments(List.of(upload("a.pdf"))), reason);
    }

    @Test
    @DisplayName("rejects an empty batch, repeated keys and mixed folders before calling SDS")
    void rejectsInvalidBatches() {
      assertThatThrownBy(() -> client.uploadOrReplaceDocuments(List.of()))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> client.uploadOrReplaceDocuments(List.of(upload("a.pdf"), upload("a.pdf"))))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> client.uploadOrReplaceDocuments(List.of(upload("x/a.pdf"), upload("b.pdf"))))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> client.uploadOrReplaceDocuments(List.of(upload("/a.pdf"))))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("virus scan")
  class VirusScan {

    @ParameterizedTest
    @DisplayName("maps the SDS scan status to a scan result")
    @CsvSource({"200, CLEAN", "400, FLAGGED"})
    void mapsScanResult(int status, ScanResult result) {
      server
          .expect(requestTo(BASE + "/virus_check_file"))
          .andExpect(method(HttpMethod.PUT))
          .andExpect(bodyContains("name=\"file\"; filename=\"data.csv\"", "text/csv"))
          .andRespond(withStatus(HttpStatus.valueOf(status)).body("upstream"));

      assertThat(client.scanForViruses(csv("data.csv"))).isEqualTo(result);
      server.verify();
    }

    @ParameterizedTest
    @DisplayName("maps scan failures to storage failure reasons")
    @CsvSource({"411, REJECTED", "422, REJECTED", "500, UNAVAILABLE", "401, UNAVAILABLE"})
    void mapsScanFailures(int status, Reason reason) {
      server
          .expect(requestTo(BASE + "/virus_check_file"))
          .andRespond(withStatus(HttpStatus.valueOf(status)).body("upstream"));

      assertFailure(() -> client.scanForViruses(csv("data.csv")), reason);
    }

    @ParameterizedTest
    @DisplayName("rejects filenames SDS would refuse before calling SDS")
    @ValueSource(strings = {"a/b.csv", "a#b.csv", "a\u0001b.csv", "a\u0080b.csv"})
    void rejectsInvalidFilenames(String filename) {
      assertThatThrownBy(() -> client.scanForViruses(csv(filename)))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rejects an invalid media type before calling SDS")
    void rejectsInvalidMediaType() {
      var request =
          new DocumentScanRequest(
              "a.csv", "not a type", () -> new ByteArrayInputStream(CSV), CSV.length);

      assertThatThrownBy(() -> client.scanForViruses(request))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("suspicious content scan")
  class SuspiciousContentScan {

    @Test
    @DisplayName("sends the delimiter and the chosen checks")
    void sendsDelimiterAndChecks() {
      server
          .expect(requestTo(BASE + "/scan_for_suspicious_content?delimiter=%7C"))
          .andExpect(method(HttpMethod.PUT))
          .andExpect(
              bodyContains(
                  "name=\"file\"; filename=\"data.csv\"",
                  "name=\"scan_types\"",
                  "sql_injection_check",
                  "excel_char_check"))
          .andExpect(
              request ->
                  assertThat(((MockClientHttpRequest) request).getBodyAsString())
                      .doesNotContain("html_tag_check"))
          .andRespond(withSuccess());

      var request =
          new SuspiciousContentScanRequest(
              csv("data.csv"),
              '|',
              EnumSet.of(
                  SuspiciousContentCheck.SQL_INJECTION,
                  SuspiciousContentCheck.SPREADSHEET_FORMULA_CHARACTERS));

      assertThat(client.scanForSuspiciousContent(request)).isEqualTo(ScanResult.CLEAN);
      server.verify();
    }

    @Test
    @DisplayName("sends no checks so SDS runs its defaults, and reports flagged content")
    void usesDefaultChecks() {
      server
          .expect(requestTo(BASE + "/scan_for_suspicious_content?delimiter=%2C"))
          .andExpect(
              request ->
                  assertThat(((MockClientHttpRequest) request).getBodyAsString())
                      .doesNotContain("scan_types"))
          .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("upstream"));

      var request = SuspiciousContentScanRequest.withDefaultChecks(csv("data.csv"));

      assertThat(client.scanForSuspiciousContent(request)).isEqualTo(ScanResult.FLAGGED);
    }

    @Test
    @DisplayName("maps an SDS scan error to unavailable")
    void mapsScanErrorToUnavailable() {
      server
          .expect(requestTo(BASE + "/scan_for_suspicious_content?delimiter=%2C"))
          .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("upstream"));

      var request =
          new SuspiciousContentScanRequest(csv("data.csv"), ',', Set.of());

      assertFailure(() -> client.scanForSuspiciousContent(request), Reason.UNAVAILABLE);
    }
  }
}
