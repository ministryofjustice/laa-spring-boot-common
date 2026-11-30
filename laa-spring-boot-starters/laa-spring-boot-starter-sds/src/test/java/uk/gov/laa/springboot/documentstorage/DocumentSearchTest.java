package uk.gov.laa.springboot.documentstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Document search")
class DocumentSearchTest {

  @ParameterizedTest
  @DisplayName("rejects a page size outside 1 to 1000")
  @ValueSource(ints = {0, -1, 1001})
  void rejectsInvalidPageSize(int pageSize) {
    assertThatThrownBy(() -> DocumentSearch.firstPage("", pageSize))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("rejects a prefix starting with a slash, a null prefix and a blank token")
  void rejectsInvalidPrefixAndToken() {
    assertThatThrownBy(() -> DocumentSearch.firstPage("/case", 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DocumentSearch.firstPage(null, 10))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new DocumentSearch("", 10, " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("builds the next page search from a page with a continuation token")
  void buildsNextPage() {
    DocumentSearch first = DocumentSearch.firstPage("case/", 50);

    assertThat(first.nextPage(new DocumentSearchPage(List.of("case/a"), "t1")))
        .isEqualTo(new DocumentSearch("case/", 50, "t1"));
    assertThatThrownBy(() -> first.nextPage(new DocumentSearchPage(List.of(), null)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("copies the page references so later changes do not leak in")
  void copiesReferences() {
    List<String> references = new ArrayList<>(List.of("a"));
    DocumentSearchPage page = new DocumentSearchPage(references, null);
    references.add("b");

    assertThat(page.storageReferences()).containsExactly("a");
  }
}
