package uk.gov.laa.springboot.sds.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;
import uk.gov.laa.springboot.documentstorage.DocumentStorage;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException;
import uk.gov.laa.springboot.documentstorage.DocumentStorageException.Reason;
import uk.gov.laa.springboot.documentstorage.DocumentUploadRequest;
import uk.gov.laa.springboot.documentstorage.DocumentUploadResult;

@DisplayName("SDS v1 document storage")
class SdsV1DocumentStorageTest {

  private static final String BASE = "https://sds.example";
  private static final String UPLOAD_OK =
      """
      {"success":"Saved","checksum":"abc123","version_id":"v1","file_already_existed":false}
      """;
  private static final byte[] PDF = "%PDF-1.7".getBytes(StandardCharsets.UTF_8);

  private MockRestServiceServer server;
  private DocumentStorage storage;
  private SdsAccessTokenProvider tokenProvider = () -> "token-123";

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    storage =
        SdsDocumentStorageFactory.create(
            SdsApiVersion.V1, BASE, builder, () -> tokenProvider.getAccessToken(),
            new ObjectMapper());
  }

  private static DocumentUploadRequest upload(String key) {
    return new DocumentUploadRequest(key, () -> new ByteArrayInputStream(PDF), PDF.length);
  }

  @Test
  @DisplayName("uploads a document as multipart with its folder and filename")
  void uploadsDocumentAsMultipartWithFolderAndFilename() {
    server
        .expect(requestTo(BASE + "/save_file"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer token-123"))
        .andExpect(
            request -> {
              assertThat(request.getHeaders().getContentType())
                  .isNotNull()
                  .matches(type -> type.isCompatibleWith(MediaType.MULTIPART_FORM_DATA));
              String body = ((MockClientHttpRequest) request).getBodyAsString();
              assertThat(body)
                  .contains("name=\"file\"; filename=\"evidence.pdf\"")
                  .contains("%PDF-1.7")
                  .contains("name=\"body\"")
                  .contains("\"folder\":\"case/123\"")
                  .doesNotContain("replacement_filename");
            })
        .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
            .body(UPLOAD_OK));

    DocumentUploadResult result = storage.uploadDocument(upload("case/123/evidence.pdf"));

    assertThat(result)
        .isEqualTo(new DocumentUploadResult("case/123/evidence.pdf", "abc123", "v1"));
    server.verify();
  }

  @Test
  @DisplayName("uploads a document stored at the root with an empty folder")
  void uploadsDocumentWithoutFolder() {
    server
        .expect(requestTo(BASE + "/save_file"))
        .andExpect(
            request ->
                assertThat(((MockClientHttpRequest) request).getBodyAsString())
                    .contains("\"folder\":\"\""))
        .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
            .body(UPLOAD_OK));

    assertThat(storage.uploadDocument(upload("evidence.pdf")).storageReference())
        .isEqualTo("evidence.pdf");
  }

  @Test
  @DisplayName("opens the content stream only once per upload")
  void opensContentStreamOnlyOnce() {
    AtomicInteger opens = new AtomicInteger();
    server
        .expect(requestTo(BASE + "/save_file"))
        .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
            .body(UPLOAD_OK));

    storage.uploadDocument(
        new DocumentUploadRequest(
            "a.pdf",
            () -> {
              opens.incrementAndGet();
              return new ByteArrayInputStream(PDF);
            },
            PDF.length));

    assertThat(opens).hasValue(1);
  }

  @ParameterizedTest
  @DisplayName("maps SDS upload HTTP statuses to storage failure reasons")
  @CsvSource({
    "400, REJECTED",
    "411, REJECTED",
    "413, REJECTED",
    "415, REJECTED",
    "422, REJECTED",
    "409, CONFLICT",
    "401, UNAVAILABLE",
    "500, UNAVAILABLE",
    "200, UNAVAILABLE"
  })
  void mapsUploadFailures(int status, Reason reason) {
    server
        .expect(requestTo(BASE + "/save_file"))
        .andRespond(withStatus(HttpStatus.valueOf(status)).body("upstream secret detail"));

    assertThatThrownBy(() -> storage.uploadDocument(upload("a.pdf")))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(reason);
              assertThat(e.getCause()).isNull();
              assertThat(e.getMessage()).doesNotContain("upstream");
            });
  }

  @ParameterizedTest
  @DisplayName("treats an incomplete or duplicate upload response as unavailable")
  @ValueSource(
      strings = {
        "{\"success\":\"Saved\",\"checksum\":\"abc\",\"file_already_existed\":true}",
        "{\"success\":\"Saved\",\"file_already_existed\":false}",
        "{\"checksum\":\"abc\",\"file_already_existed\":false}",
        "{\"success\":\"Saved\",\"checksum\":\"abc\"}",
        "not json"
      })
  void rejectsUnexpectedUploadResponses(String body) {
    server
        .expect(requestTo(BASE + "/save_file"))
        .andRespond(
            withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(body));

    assertThatThrownBy(() -> storage.uploadDocument(upload("a.pdf")))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @Test
  @DisplayName("maps a content read failure to unavailable")
  void mapsContentReadFailureToUnavailable() {
    var request =
        new DocumentUploadRequest(
            "a.pdf",
            () -> {
              throw new IOException("disk");
            },
            1);

    assertThatThrownBy(() -> storage.uploadDocument(request))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @ParameterizedTest
  @DisplayName("rejects malformed storage keys before calling SDS")
  @ValueSource(strings = {" ", "/a.pdf", "a/", "a//b.pdf", "a\nb.pdf"})
  void rejectsInvalidUploadKeys(String key) {
    assertThatThrownBy(() -> storage.uploadDocument(upload(key)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("returns the download URL and encodes the storage key")
  void returnsDownloadUrlWithEncodedKey() {
    server
        .expect(requestTo(BASE + "/get_file?file_key=case%2Fname%20%2B%26.pdf"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header("Authorization", "Bearer token-123"))
        .andRespond(
            withSuccess(
                "{\"fileURL\":\"https://s3.example/doc?sig=1\"}", MediaType.APPLICATION_JSON));

    assertThat(storage.getDownloadUrl("case/name +&.pdf"))
        .isEqualTo(URI.create("https://s3.example/doc?sig=1"));
    server.verify();
  }

  @Test
  @DisplayName("maps a missing document to not found")
  void mapsMissingDocumentToNotFound() {
    server.expect(requestTo(BASE + "/get_file?file_key=a.pdf")).andRespond(withStatus(
        HttpStatus.NOT_FOUND));

    assertThatThrownBy(() -> storage.getDownloadUrl("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.NOT_FOUND));
  }

  @ParameterizedTest
  @DisplayName("treats a missing or non-HTTP download URL as unavailable")
  @ValueSource(
      strings = {
        "{\"fileURL\":\"/relative\"}",
        "{\"fileURL\":\"ftp://host/doc\"}",
        "{\"fileURL\":\"\"}",
        "{}",
        "{\"fileURL\":\"https://bad host\"}"
      })
  void rejectsInvalidDownloadUrls(String body) {
    server
        .expect(requestTo(BASE + "/get_file?file_key=a.pdf"))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> storage.getDownloadUrl("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @Test
  @DisplayName("maps an SDS retrieve server error to unavailable")
  void mapsRetrieveServerErrorToUnavailable() {
    server
        .expect(requestTo(BASE + "/get_file?file_key=a.pdf"))
        .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

    assertThatThrownBy(() -> storage.getDownloadUrl("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @ParameterizedTest
  @DisplayName("treats deleted and already-absent documents as successful deletions")
  @ValueSource(ints = {204, 404})
  void deletesDocument(int result) {
    server
        .expect(requestTo(BASE + "/delete_files?file_keys=case%2Fa.pdf"))
        .andExpect(method(HttpMethod.DELETE))
        .andExpect(header("Authorization", "Bearer token-123"))
        .andRespond(
            withSuccess("{\"case/a.pdf\":" + result + "}", MediaType.APPLICATION_JSON));

    storage.deleteDocument("case/a.pdf");
    server.verify();
  }

  @ParameterizedTest
  @DisplayName("treats an unconfirmed deletion as unavailable")
  @ValueSource(strings = {"{\"case/a.pdf\":500}", "{}", "{\"other\":204}"})
  void rejectsUnconfirmedDeletion(String body) {
    server
        .expect(requestTo(BASE + "/delete_files?file_keys=case%2Fa.pdf"))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> storage.deleteDocument("case/a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @Test
  @DisplayName("maps an SDS delete HTTP failure to unavailable")
  void mapsDeleteHttpFailureToUnavailable() {
    server
        .expect(requestTo(BASE + "/delete_files?file_keys=a.pdf"))
        .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

    assertThatThrownBy(() -> storage.deleteDocument("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @ParameterizedTest
  @DisplayName("rejects blank or control-character references before calling SDS")
  @ValueSource(strings = {"", " ", "a\u0000b"})
  void rejectsInvalidReferences(String reference) {
    assertThatThrownBy(() -> storage.getDownloadUrl(reference))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> storage.deleteDocument(reference))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("rejects a null storage reference before calling SDS")
  void rejectsNullReference() {
    assertThatThrownBy(() -> storage.getDownloadUrl(null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("maps a token provider failure to unavailable and keeps its cause")
  void mapsTokenProviderFailureToUnavailable() {
    tokenProvider =
        () -> {
          throw new IllegalStateException("identity provider down");
        };

    assertThatThrownBy(() -> storage.getDownloadUrl("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE);
              assertThat(e.getMessage()).doesNotContain("identity provider down");
              assertThat(e).hasRootCauseInstanceOf(IllegalStateException.class);
            });
  }

  @ParameterizedTest
  @DisplayName("treats a null or blank access token as unavailable")
  @ValueSource(strings = {"", " "})
  void rejectsBlankToken(String token) {
    tokenProvider = () -> token;

    assertThatThrownBy(() -> storage.getDownloadUrl("a.pdf"))
        .isInstanceOfSatisfying(
            DocumentStorageException.class,
            e -> assertThat(e.reason()).isEqualTo(Reason.UNAVAILABLE));
  }

  @Test
  @DisplayName("does not modify the supplied RestClient builder")
  void doesNotModifySuppliedBuilder() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer shared = MockRestServiceServer.bindTo(builder).build();
    SdsDocumentStorageFactory.create(
        SdsApiVersion.V1, BASE, builder, () -> "token", new ObjectMapper());
    shared
        .expect(requestTo("https://other.example/x"))
        .andExpect(request -> assertThat(request.getHeaders().containsHeader("Authorization"))
            .isFalse())
        .andRespond(withSuccess());

    builder.build().get().uri("https://other.example/x").retrieve().toBodilessEntity();
    shared.verify();
  }
}
