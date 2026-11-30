package uk.gov.laa.springboot.documentstorage;

import java.util.Objects;

/**
 * A request for one page of documents whose keys start with a prefix.
 *
 * @param prefix the key prefix; empty matches every document. Must not start with {@code /}
 * @param pageSize the maximum number of references to return, from 1 to {@value #MAX_PAGE_SIZE}
 * @param continuationToken the token from the previous page, or {@code null} for the first page
 */
public record DocumentSearch(String prefix, int pageSize, String continuationToken) {

  /** The largest page size the storage service supports. */
  public static final int MAX_PAGE_SIZE = 1000;

  /** Validates the search. */
  public DocumentSearch {
    Objects.requireNonNull(prefix, "prefix must not be null");
    if (prefix.startsWith("/")) {
      throw new IllegalArgumentException("prefix must not start with '/'");
    }
    if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("pageSize must be between 1 and " + MAX_PAGE_SIZE);
    }
    if (continuationToken != null && continuationToken.isBlank()) {
      throw new IllegalArgumentException("continuationToken must not be blank");
    }
  }

  /**
   * Creates a search for the first page.
   *
   * @param prefix the key prefix; empty matches every document
   * @param pageSize the maximum number of references to return
   * @return the first-page search
   */
  public static DocumentSearch firstPage(String prefix, int pageSize) {
    return new DocumentSearch(prefix, pageSize, null);
  }

  /**
   * Creates the search for the page after the given one.
   *
   * @param page the page just returned for this search
   * @return the next-page search
   * @throws IllegalStateException if there are no more pages
   */
  public DocumentSearch nextPage(DocumentSearchPage page) {
    if (!page.hasMorePages()) {
      throw new IllegalStateException("There are no more pages");
    }
    return new DocumentSearch(prefix, pageSize, page.continuationToken());
  }
}
