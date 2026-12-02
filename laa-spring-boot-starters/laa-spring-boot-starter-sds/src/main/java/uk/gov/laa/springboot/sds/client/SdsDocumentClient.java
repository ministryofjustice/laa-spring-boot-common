package uk.gov.laa.springboot.sds.client;

import uk.gov.laa.springboot.documentstorage.DocumentBatchStorage;
import uk.gov.laa.springboot.documentstorage.DocumentCatalogue;
import uk.gov.laa.springboot.documentstorage.DocumentScanner;
import uk.gov.laa.springboot.documentstorage.DocumentStorage;

/**
 * Every document operation SDS supports.
 *
 * <p>Depend on the narrowest contract interface you need, not on this type.
 */
public interface SdsDocumentClient
    extends DocumentStorage, DocumentCatalogue, DocumentBatchStorage, DocumentScanner {}
