package uk.gov.laa.springboot.documentstorage;

import java.util.Objects;
import java.util.Set;

/**
 * A request to scan a CSV or XML document for suspicious content.
 *
 * @param document the document to scan
 * @param delimiter the field delimiter for delimited text; ignored for XML
 * @param checks the checks to run; empty runs the storage service's defaults for the format
 */
public record SuspiciousContentScanRequest(
    DocumentScanRequest document, char delimiter, Set<SuspiciousContentCheck> checks) {

  /** Validates the request and copies the checks so they cannot change. */
  public SuspiciousContentScanRequest {
    Objects.requireNonNull(document, "document must not be null");
    if (Character.isISOControl(delimiter) && delimiter != '\t') {
      throw new IllegalArgumentException("delimiter must be a printable character or tab");
    }
    checks = Set.copyOf(checks);
  }

  /**
   * Creates a request that runs the default checks on comma-separated or XML content.
   *
   * @param document the document to scan
   * @return the scan request
   */
  public static SuspiciousContentScanRequest withDefaultChecks(DocumentScanRequest document) {
    return new SuspiciousContentScanRequest(document, ',', Set.of());
  }
}
