package uk.gov.laa.springboot.sds.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Wire formats for SDS API v1. */
final class SdsV1Messages {

  /** Value SDS returns as the version ID when bucket versioning is off. */
  static final String VERSIONING_NOT_ENABLED = "Versioning not enabled";

  private SdsV1Messages() {}

  record UploadRequest(@JsonProperty("folder") String folder) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record UploadResponse(
      @JsonProperty("success") String success,
      @JsonProperty("checksum") String checksum,
      @JsonProperty("version_id") String versionId,
      @JsonProperty("file_already_existed") Boolean fileAlreadyExisted) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RetrieveResponse(@JsonProperty("fileURL") String fileUrl) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record FileDetailsResponse(
      @JsonProperty("version_history") List<FileVersion> versionHistory) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record FileVersion(
      @JsonProperty("Key") String key,
      @JsonProperty("VersionId") String versionId,
      @JsonProperty("IsLatest") Boolean latest,
      @JsonProperty("Size") Long size,
      @JsonProperty("LastModified") String lastModified) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record FileSearchResponse(
      @JsonProperty("files") List<String> files,
      @JsonProperty("continuation_token") String continuationToken) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record BulkUploadFileResult(
      @JsonProperty("filename") String filename,
      @JsonProperty("outcomes") List<BulkUploadOutcome> outcomes,
      @JsonProperty("checksum") String checksum) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record BulkUploadOutcome(
      @JsonProperty("status_code") Integer statusCode,
      @JsonProperty("version_id") String versionId) {}
}
