package uk.gov.laa.springboot.documentstorage;

import java.util.List;

/**
 * One page of document search results.
 *
 * @param storageReferences the matching references
 * @param continuationToken the token for the next page, or {@code null} if this is the last page
 */
public record DocumentSearchPage(List<String> storageReferences, String continuationToken) {

  /** Copies the references so the page cannot change. */
  public DocumentSearchPage {
    storageReferences = List.copyOf(storageReferences);
  }

  /** Returns whether another page can be fetched with {@link DocumentSearch#nextPage}. */
  public boolean hasMorePages() {
    return continuationToken != null;
  }
}
