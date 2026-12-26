package com.amane.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces Hexagonal Architecture boundaries on every build (ADR-008, architect.md §3).
 */
@AnalyzeClasses(packages = "com.amane", importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    @ArchTest
    static final ArchRule domainMustNotDependOnFrameworksOrAdapters = noClasses()
            .that()
            .resideInAPackage("com.amane.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "jakarta.servlet..",
                    "com.fasterxml.jackson..",
                    "io.github.resilience4j..",
                    "com.amane.application..",
                    "com.amane.infrastructure.."
            )
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule applicationMustNotDependOnInfrastructure = noClasses()
            .that()
            .resideInAPackage("com.amane.application..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.amane.infrastructure..")
            .allowEmptyShould(true);
}
