package com.example.app; // TODO: the app's base package (also in @AnalyzeClasses and the slices rule)

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture rules, checked by every `./mvnw verify`.
 * Copy to src/test/java/<base package>/ArchitectureTest.java and adapt the rules to the design.
 * When the architecture changes, a human updates these rules; the AI must not weaken them to pass.
 */
@AnalyzeClasses(packages = "com.example.app", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  /** Package by feature: features (com.example.app.<feature>..) must not depend on each other in a cycle. */
  @ArchTest
  static final ArchRule features_are_free_of_cycles =
      slices().matching("com.example.app.(*)..").should().beFreeOfCycles();

  /** Controllers go through services; they never use repositories directly. */
  @ArchTest
  static final ArchRule controllers_do_not_use_repositories =
      noClasses()
          .that().haveSimpleNameEndingWith("Controller")
          .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository");

  /** Repositories don't call back into services or controllers. */
  @ArchTest
  static final ArchRule repositories_do_not_depend_on_upper_layers =
      noClasses()
          .that().haveSimpleNameEndingWith("Repository")
          .should().dependOnClassesThat().haveSimpleNameEndingWith("Service")
          .orShould().dependOnClassesThat().haveSimpleNameEndingWith("Controller");

  @ArchTest static final ArchRule constructor_injection_only = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

  @ArchTest static final ArchRule no_generic_exceptions = NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;

  @ArchTest static final ArchRule no_java_util_logging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

  @ArchTest static final ArchRule no_system_out = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
}
