package uk.gov.laa.springboot.documentstorage;

import java.util.Objects;

/**
 * A document to store.
 *
 * @param storageKey the key to store the document under; may contain folder segments separated by
 *     {@code /}, but must not start or end with {@code /} or contain empty segments
 * @param content the document content
 * @param contentLength the exact size of the content in bytes
 */
public record DocumentUploadRequest(
    String storageKey, DocumentContent content, long contentLength) {

  /** Validates that the request is complete. */
  public DocumentUploadRequest {
    Objects.requireNonNull(storageKey, "storageKey must not be null");
    Objects.requireNonNull(content, "content must not be null");
    if (contentLength < 0) {
      throw new IllegalArgumentException("contentLength must not be negative");
    }
  }
}
