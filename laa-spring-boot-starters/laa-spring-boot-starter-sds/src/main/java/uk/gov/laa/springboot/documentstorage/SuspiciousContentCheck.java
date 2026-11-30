package uk.gov.laa.springboot.documentstorage;

/** Types of potentially malicious content a scan can look for. */
public enum SuspiciousContentCheck {
  SQL_INJECTION,
  HTML_TAGS,
  JAVASCRIPT_URLS,
  SPREADSHEET_FORMULA_CHARACTERS
}
