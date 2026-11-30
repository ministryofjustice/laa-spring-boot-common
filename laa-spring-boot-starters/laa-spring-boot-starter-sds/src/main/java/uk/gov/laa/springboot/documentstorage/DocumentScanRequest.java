package uk.gov.laa.springboot.documentstorage;

import java.util.Objects;

/**
 * A document to scan without storing it.
 *
 * @param filename the document's filename, used by the scanner for reporting
 * @param mediaType the document's media type, for example {@code text/csv}
 * @param content the document content
 * @param contentLength the exact size of the content in bytes
 */
public record DocumentScanRequest(
    String filename, String mediaType, DocumentContent content, long contentLength) {

  /** Validates that the request is complete. */
  public DocumentScanRequest {
    Objects.requireNonNull(filename, "filename must not be null");
    Objects.requireNonNull(mediaType, "mediaType must not be null");
    Objects.requireNonNull(content, "content must not be null");
    if (filename.isBlank()) {
      throw new IllegalArgumentException("filename must not be blank");
    }
    if (contentLength < 0) {
      throw new IllegalArgumentException("contentLength must not be negative");
    }
  }
}
