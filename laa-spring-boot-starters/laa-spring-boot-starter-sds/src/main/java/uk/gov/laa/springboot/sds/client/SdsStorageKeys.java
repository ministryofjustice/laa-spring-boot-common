package uk.gov.laa.springboot.sds.client;

import java.util.Set;
import java.util.stream.Collectors;

/** Validates and splits storage keys and filenames according to SDS rules. */
final class SdsStorageKeys {

  private static final char SEPARATOR = '/';
  private static final char DELETE = 127;
  private static final char FIRST_EXTENDED_NON_PRINTABLE = 128;
  private static final char LAST_EXTENDED_NON_PRINTABLE = 173;
  private static final Set<Character> DISALLOWED_FILENAME_CHARACTERS =
      "\\{}[]<>:\"|^%`#&$@=;+?,*~"
          .chars()
          .mapToObj(c -> (char) c)
          .collect(Collectors.toUnmodifiableSet());

  private SdsStorageKeys() {}

  static void validateReference(String reference) {
    if (reference == null || reference.isBlank()) {
      throw new IllegalArgumentException("Storage reference must not be blank");
    }
    if (reference.chars().anyMatch(Character::isISOControl)) {
      throw new IllegalArgumentException("Storage reference must not contain control characters");
    }
  }

  static void validateUploadKey(String key) {
    validateReference(key);
    if (key.startsWith("/") || key.endsWith("/") || key.contains("//")) {
      throw new IllegalArgumentException(
          "Storage key must not start or end with '/' or contain empty segments");
    }
  }

  static void validateFilename(String filename) {
    if (filename.indexOf(SEPARATOR) >= 0
        || filename.chars().anyMatch(SdsStorageKeys::isDisallowedFilenameCharacter)) {
      throw new IllegalArgumentException("Filename contains characters that are not allowed");
    }
  }

  static String folderOf(String key) {
    int separator = key.lastIndexOf(SEPARATOR);
    return separator < 0 ? "" : key.substring(0, separator);
  }

  static String filenameOf(String key) {
    return key.substring(key.lastIndexOf(SEPARATOR) + 1);
  }

  private static boolean isDisallowedFilenameCharacter(int c) {
    return c < ' '
        || c == DELETE
        || (c >= FIRST_EXTENDED_NON_PRINTABLE && c <= LAST_EXTENDED_NON_PRINTABLE)
        || DISALLOWED_FILENAME_CHARACTERS.contains((char) c);
  }
}
