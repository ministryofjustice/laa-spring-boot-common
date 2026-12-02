package uk.gov.laa.springboot.sds;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;

@DisplayName("Spring document uploads")
class SpringDocumentUploadsTest {

  @Test
  @DisplayName("creates an upload request from a multipart file")
  void createsRequestFromMultipartFile() throws IOException {
    var file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] {1, 2, 3});

    var request = SpringDocumentUploads.fromMultipartFile("case/a.pdf", file);

    assertThat(request.storageKey()).isEqualTo("case/a.pdf");
    assertThat(request.contentLength()).isEqualTo(3);
    assertThat(request.content().openStream().readAllBytes()).containsExactly(1, 2, 3);
  }

  @Test
  @DisplayName("creates an upload request from a resource")
  void createsRequestFromResource() throws IOException {
    var request =
        SpringDocumentUploads.fromResource("a.pdf", new ByteArrayResource(new byte[] {4, 5}));

    assertThat(request.contentLength()).isEqualTo(2);
    assertThat(request.content().openStream().readAllBytes()).containsExactly(4, 5);
  }
}
