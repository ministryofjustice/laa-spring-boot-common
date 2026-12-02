package uk.gov.laa.springboot.documentstorage;

import java.util.List;

/** Read-only queries about stored documents, for audit, retention and reconciliation. */
public interface DocumentCatalogue {

  /**
   * Returns every stored version of a document, as ordered by the storage service.
   *
   * @param storageReference the reference returned when the document was uploaded
   * @return the versions of the document; never empty
   * @throws IllegalArgumentException if the storage reference is invalid
   * @throws DocumentStorageException with {@code NOT_FOUND} if the document does not exist, or
   *     {@code UNAVAILABLE} on any other failure
   */
  List<DocumentVersion> getVersionHistory(String storageReference);

  /**
   * Returns one page of storage references whose keys start with the search prefix.
   *
   * @param search the prefix, page size and position
   * @return the matching references and, if there are more, how to fetch the next page
   * @throws DocumentStorageException with {@code UNAVAILABLE} if the search fails
   */
  DocumentSearchPage findDocuments(DocumentSearch search);
}
