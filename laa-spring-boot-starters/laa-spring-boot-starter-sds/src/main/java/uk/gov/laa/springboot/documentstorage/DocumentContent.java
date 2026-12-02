package uk.gov.laa.springboot.documentstorage;

import java.io.IOException;
import java.io.InputStream;

/** Source of document bytes. Each call must return a new stream positioned at the start. */
@FunctionalInterface
public interface DocumentContent {

  /** Opens a new stream over the document content; the caller closes it. */
  InputStream openStream() throws IOException;
}
