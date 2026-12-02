package uk.gov.laa.springboot.documentstorage;

import java.time.Instant;

/**
 * One stored version of a document.
 *
 * @param versionId the storage version identifier
 * @param latest whether this is the current version
 * @param sizeInBytes the size of this version
 * @param lastModified when this version was stored
 */
public record DocumentVersion(
    String versionId, boolean latest, long sizeInBytes, Instant lastModified) {}
