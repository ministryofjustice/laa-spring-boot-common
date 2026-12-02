package uk.gov.laa.springboot.documentstorage;

/**
 * Scans document content without storing it.
 *
 * <p>Uploads are scanned automatically; use this to check content before deciding to store it.
 */
public interface DocumentScanner {

  /**
   * Scans a document for known viruses.
   *
   * @param request the document to scan
   * @return {@code CLEAN}, or {@code FLAGGED} if a virus was found
   * @throws IllegalArgumentException if the filename or media type is not acceptable
   * @throws DocumentStorageException with {@code REJECTED} if the scanner cannot accept the
   *     content, or {@code UNAVAILABLE} if the scan could not be completed
   */
  ScanResult scanForViruses(DocumentScanRequest request);

  /**
   * Scans a CSV or XML document for potentially malicious content, such as HTML tags,
   * JavaScript URLs, SQL injection or spreadsheet formula characters.
   *
   * <p>Content with an XML media type is scanned as XML; anything else is scanned as delimited
   * text.
   *
   * @param request the document and the checks to run
   * @return {@code CLEAN}, or {@code FLAGGED} if suspicious content was found or the
   *     content could not be read as delimited text or XML
   * @throws IllegalArgumentException if the filename or media type is not acceptable
   * @throws DocumentStorageException with {@code REJECTED} if the scanner cannot accept the
   *     content, or {@code UNAVAILABLE} if the scan could not be completed
   */
  ScanResult scanForSuspiciousContent(SuspiciousContentScanRequest request);
}
