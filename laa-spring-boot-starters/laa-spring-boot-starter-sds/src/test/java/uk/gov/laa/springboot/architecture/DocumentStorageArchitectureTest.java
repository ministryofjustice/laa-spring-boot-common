package uk.gov.laa.springboot.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DisplayName;

/** Keeps the contract technology-neutral so it can be extracted into a standalone library. */
@AnalyzeClasses(
    packages = {"uk.gov.laa.springboot.documentstorage", "uk.gov.laa.springboot.sds"},
    importOptions = DoNotIncludeTests.class)
@DisplayName("Document storage architecture")
class DocumentStorageArchitectureTest {

  @ArchTest
  static final ArchRule contract_depends_only_on_the_jdk =
      classes()
          .that()
          .resideInAPackage("uk.gov.laa.springboot.documentstorage..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage("java..", "uk.gov.laa.springboot.documentstorage..");

  @ArchTest
  static final ArchRule client_does_not_depend_on_spring_boot_integration =
      noClasses()
          .that()
          .resideInAPackage("uk.gov.laa.springboot.sds.client..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework.boot..",
              "org.springframework.security..",
              "jakarta.validation..")
          .orShould()
          .dependOnClassesThat()
          .resideInAPackage("uk.gov.laa.springboot.sds")
          .allowEmptyShould(false);
}
