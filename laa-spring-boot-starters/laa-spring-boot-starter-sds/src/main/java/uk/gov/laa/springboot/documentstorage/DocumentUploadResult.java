package uk.gov.laa.springboot.documentstorage;

/**
 * Result of storing a document.
 *
 * @param storageReference the reference to use for later operations on the document
 * @param checksum the SHA-256 checksum of the stored content
 * @param versionId the storage version identifier, or {@code null} if versioning is not enabled
 * @param replacedExisting whether the upload replaced an existing document with the same key
 */
public record DocumentUploadResult(
    String storageReference, String checksum, String versionId, boolean replacedExisting) {

  /** Creates the result of storing a new document. */
  public DocumentUploadResult(String storageReference, String checksum, String versionId) {
    this(storageReference, checksum, versionId, false);
  }
}
