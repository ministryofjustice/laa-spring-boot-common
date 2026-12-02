package uk.gov.laa.springboot.documentstorage;

import java.util.List;

/** Stores several documents in one request. */
public interface DocumentBatchStorage {

  /**
   * Stores documents, replacing any existing documents with the same keys.
   *
   * <p>Each document succeeds or fails independently; the batch is not atomic.
   *
   * @param requests the documents to store; keys must be unique and share the same folder
   * @return one outcome per request, in request order
   * @throws IllegalArgumentException if the batch is empty, a key is invalid or repeated, or keys
   *     are in different folders
   * @throws DocumentStorageException with {@code REJECTED} if storage rejects the whole batch, or
   *     {@code UNAVAILABLE} if the batch could not be processed
   */
  List<DocumentBatchUploadOutcome> uploadOrReplaceDocuments(List<DocumentUploadRequest> requests);
}
