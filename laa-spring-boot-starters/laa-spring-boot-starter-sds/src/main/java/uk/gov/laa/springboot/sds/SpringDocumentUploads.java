package uk.gov.laa.springboot.sds;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;
import uk.gov.laa.springboot.documentstorage.DocumentUploadRequest;

/** Builds {@link DocumentUploadRequest} instances from common Spring types. */
public final class SpringDocumentUploads {

  private SpringDocumentUploads() {}

  /**
   * Creates an upload request from a multipart file.
   *
   * @param storageKey the key to store the document under
   * @param file the uploaded file
   * @return an upload request that streams the file content
   */
  public static DocumentUploadRequest fromMultipartFile(String storageKey, MultipartFile file) {
    return new DocumentUploadRequest(storageKey, file::getInputStream, file.getSize());
  }

  /**
   * Creates an upload request from a resource.
   *
   * @param storageKey the key to store the document under
   * @param resource the document resource
   * @return an upload request that streams the resource content
   * @throws UncheckedIOException if the resource length cannot be determined
   */
  public static DocumentUploadRequest fromResource(String storageKey, Resource resource) {
    try {
      return fromResource(storageKey, resource, resource.contentLength());
    } catch (IOException e) {
      throw new UncheckedIOException("Unable to determine resource length", e);
    }
  }

  /**
   * Creates an upload request from a resource with a known length.
   *
   * @param storageKey the key to store the document under
   * @param resource the document resource
   * @param contentLength the exact resource length in bytes
   * @return an upload request that streams the resource content
   */
  public static DocumentUploadRequest fromResource(
      String storageKey, Resource resource, long contentLength) {
    return new DocumentUploadRequest(storageKey, resource::getInputStream, contentLength);
  }
}
