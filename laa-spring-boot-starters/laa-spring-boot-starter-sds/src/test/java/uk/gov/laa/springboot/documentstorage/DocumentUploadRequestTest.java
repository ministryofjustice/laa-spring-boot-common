package uk.gov.laa.springboot.documentstorage;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Document upload request")
class DocumentUploadRequestTest {

  private static final DocumentContent CONTENT = () -> new ByteArrayInputStream(new byte[0]);

  @Test
  @DisplayName("rejects a null storage key")
  void rejectsNullKey() {
    assertThatThrownBy(() -> new DocumentUploadRequest(null, CONTENT, 0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("rejects null content")
  void rejectsNullContent() {
    assertThatThrownBy(() -> new DocumentUploadRequest("a.pdf", null, 0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("rejects a negative content length")
  void rejectsNegativeLength() {
    assertThatThrownBy(() -> new DocumentUploadRequest("a.pdf", CONTENT, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
