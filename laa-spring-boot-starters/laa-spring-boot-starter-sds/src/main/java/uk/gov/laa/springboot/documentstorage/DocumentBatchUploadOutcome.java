package uk.gov.laa.springboot.documentstorage;

import java.util.Objects;

/** The outcome of storing one document in a batch. */
public sealed interface DocumentBatchUploadOutcome {

  /** Returns the key of the document this outcome is for. */
  String storageKey();

  /**
   * The document was stored.
   *
   * @param result the stored document's details
   */
  record Uploaded(DocumentUploadResult result) implements DocumentBatchUploadOutcome {

    /** Validates the outcome. */
    public Uploaded {
      Objects.requireNonNull(result, "result must not be null");
    }

    @Override
    public String storageKey() {
      return result.storageReference();
    }
  }

  /**
   * The document was not stored.
   *
   * @param storageKey the key of the document
   * @param reason why storage failed
   */
  record Failed(String storageKey, DocumentStorageException.Reason reason)
      implements DocumentBatchUploadOutcome {

    /** Validates the outcome. */
    public Failed {
      Objects.requireNonNull(storageKey, "storageKey must not be null");
      Objects.requireNonNull(reason, "reason must not be null");
    }
  }
}
