package uk.gov.laa.springboot.sds.client;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.AbstractResource;
import uk.gov.laa.springboot.documentstorage.DocumentContent;

/** Streams document content with a known length so it is not read twice. */
final class DocumentContentResource extends AbstractResource {

  private final DocumentContent content;
  private final long contentLength;
  private final String filename;

  DocumentContentResource(DocumentContent content, long contentLength, String filename) {
    this.content = content;
    this.contentLength = contentLength;
    this.filename = filename;
  }

  @Override
  public InputStream getInputStream() throws IOException {
    return content.openStream();
  }

  @Override
  public long contentLength() {
    return contentLength;
  }

  @Override
  public String getFilename() {
    return filename;
  }

  @Override
  public String getDescription() {
    return "document content";
  }

  @Override
  public boolean equals(Object other) {
    return this == other;
  }

  @Override
  public int hashCode() {
    return System.identityHashCode(this);
  }
}
