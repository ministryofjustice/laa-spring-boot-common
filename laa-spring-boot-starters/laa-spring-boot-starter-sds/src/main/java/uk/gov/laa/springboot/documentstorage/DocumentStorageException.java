package uk.gov.laa.springboot.documentstorage;

/** Sanitized failure from a document storage operation. */
public class DocumentStorageException extends RuntimeException {

  /** Safe failure categories that do not expose upstream response details. */
  public enum Reason {
    REJECTED,
    CONFLICT,
    UNAVAILABLE,
    NOT_FOUND
  }

  private final Reason reason;

  /** Creates a storage failure without exposing provider response details. */
  public DocumentStorageException(Reason reason) {
    this(reason, null);
  }

  /**
   * Creates a storage failure that preserves its underlying cause for diagnostics.
   *
   * <p>The message stays sanitised; inspect the cause only in internal logs.
   *
   * @param reason the safe failure category
   * @param cause the underlying failure, or {@code null} if there is none
   */
  public DocumentStorageException(Reason reason, Throwable cause) {
    super(messageFor(reason), cause);
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }

  private static String messageFor(Reason reason) {
    return switch (reason) {
      case REJECTED -> "Document storage rejected the upload.";
      case CONFLICT -> "The document already exists in storage.";
      case UNAVAILABLE -> "Document storage is unavailable.";
      case NOT_FOUND -> "The document was not found in storage.";
    };
  }
}
