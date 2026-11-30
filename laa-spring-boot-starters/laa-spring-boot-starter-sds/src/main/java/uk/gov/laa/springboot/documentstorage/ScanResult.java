package uk.gov.laa.springboot.documentstorage;

/** The outcome of a content scan. */
public enum ScanResult {
  /** No threat was found. */
  CLEAN,
  /**
   * The content must not be treated as safe: a threat was found, or the content could not be
   * read in the expected format.
   */
  FLAGGED
}
