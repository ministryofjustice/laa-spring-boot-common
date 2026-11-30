package uk.gov.laa.springboot.documentstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Document scan requests")
class DocumentScanRequestTest {

  private static final DocumentContent CONTENT = () -> new ByteArrayInputStream(new byte[0]);

  @Test
  @DisplayName("rejects a blank filename and a negative content length")
  void rejectsIncompleteRequest() {
    assertThatThrownBy(() -> new DocumentScanRequest(" ", "text/csv", CONTENT, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new DocumentScanRequest("a.csv", "text/csv", CONTENT, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("defaults to comma-delimited content and the storage service's own checks")
  void defaultsChecks() {
    var document = new DocumentScanRequest("a.csv", "text/csv", CONTENT, 0);

    var request = SuspiciousContentScanRequest.withDefaultChecks(document);

    assertThat(request.delimiter()).isEqualTo(',');
    assertThat(request.checks()).isEmpty();
  }

  @Test
  @DisplayName("accepts tab but rejects other control characters as the delimiter")
  void validatesDelimiter() {
    var document = new DocumentScanRequest("a.csv", "text/csv", CONTENT, 0);

    assertThat(new SuspiciousContentScanRequest(document, '\t', Set.of()).delimiter())
        .isEqualTo('\t');
    assertThatThrownBy(() -> new SuspiciousContentScanRequest(document, '\n', Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
