package uk.gov.laa.springboot.documentstorage;

import java.net.URI;

/**
 * Technology-neutral contract for storing, retrieving and deleting documents.
 *
 * <p>Consumers depend only on this interface. The underlying storage service, its API version,
 * transport and authentication are implementation details.
 */
public interface DocumentStorage {

  /**
   * Stores a new document. Existing documents are never overwritten.
   *
   * @param request the document key, content and exact content length
   * @return the storage reference, checksum and version of the stored document
   * @throws IllegalArgumentException if the storage key is invalid
   * @throws DocumentStorageException with {@code CONFLICT} if the document already exists, {@code
   *     REJECTED} if storage rejects the content, or {@code UNAVAILABLE} on any other failure
   */
  DocumentUploadResult uploadDocument(DocumentUploadRequest request);

  /**
   * Stores a document, replacing any existing document with the same key.
   *
   * <p>Where storage keeps versions, the replaced content remains available as an earlier version.
   *
   * @param request the document key, content and exact content length
   * @return the storage reference, checksum and version, and whether an existing document was
   *     replaced
   * @throws IllegalArgumentException if the storage key is invalid
   * @throws DocumentStorageException with {@code REJECTED} if storage rejects the content, or
   *     {@code UNAVAILABLE} on any other failure
   */
  DocumentUploadResult uploadOrReplaceDocument(DocumentUploadRequest request);

  /**
   * Returns a short-lived URL from which the document can be downloaded.
   *
   * <p>The URL grants access to the document without further authentication. Treat it as a
   * credential: do not log it, persist it or share it beyond the user who requested it.
   *
   * @param storageReference the reference returned when the document was uploaded
   * @return a temporary absolute download URL
   * @throws IllegalArgumentException if the storage reference is invalid
   * @throws DocumentStorageException with {@code NOT_FOUND} if the document does not exist, or
   *     {@code UNAVAILABLE} on any other failure
   */
  URI getDownloadUrl(String storageReference);

  /**
   * Deletes a document. Deleting a document that does not exist succeeds.
   *
   * @param storageReference the reference returned when the document was uploaded
   * @throws IllegalArgumentException if the storage reference is invalid
   * @throws DocumentStorageException with {@code UNAVAILABLE} if deletion fails
   */
  void deleteDocument(String storageReference);
}
