package org.atypical.carabassa.web;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import java.text.Format;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.annotation.Transactional;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;

/**
 * What each part of the backend may use. AGENTS.md says it in words.
 */
public class ArchitectureTest {

    private static final String BACKEND = "org.atypical.carabassa";

    private static final String CORE = BACKEND + ".core..";
    private static final String CORE_SERVICES = BACKEND + ".core.service..";
    private static final String INDEXER = BACKEND + ".indexer..";
    private static final String STORAGE = BACKEND + ".storage..";
    private static final String LLM = BACKEND + ".engine.llm..";
    private static final String SECURITY = BACKEND + ".security..";
    private static final String MCP = BACKEND + ".mcp..";
    /** It puts the modules together. */
    private static final String START = BACKEND + ".web..";

    private static final String CONTROLLERS = BACKEND + "..controller..";
    private static final String SERVICES = BACKEND + "..service..";
    private static final String REPOSITORIES = BACKEND + "..repository..";

    private static final String[] JPA = {
            "jakarta.persistence..", "org.springframework.data.jpa..", "org.hibernate.."
    };
    private static final String[] WEB = {
            "org.springframework.web..", "org.springframework.http..", "jakarta.servlet.."
    };

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages(BACKEND);

    /** A rule that forbids a package that does not exist never fails. */
    @ParameterizedTest
    @ValueSource(strings = {
            CORE, CORE_SERVICES, INDEXER, STORAGE, LLM, SECURITY, MCP, START, CONTROLLERS, SERVICES, REPOSITORIES
    })
    public void packagesOfTheRulesExist(String packages) {
        assertThat(CLASSES.that(resideInAPackage(packages))).as("classes in " + packages).isNotEmpty();
    }

    @Test
    public void coreUsesNoOtherModule() {
        onlyUses(CORE).check(CLASSES);
    }

    @ParameterizedTest
    @ValueSource(strings = {INDEXER, STORAGE, LLM, SECURITY, MCP})
    public void otherModulesOnlyUseCore(String module) {
        onlyUses(module, CORE).check(CLASSES);
    }

    @Test
    public void indexerAndStorageDoNotUseTheServices() {
        noClasses().that().resideInAnyPackage(INDEXER, STORAGE)
                .should().dependOnClassesThat().resideInAPackage(CORE_SERVICES)
                .because("the services use them")
                .check(CLASSES);
    }

    @ParameterizedTest
    @ValueSource(strings = {INDEXER, STORAGE})
    public void onlyTheStartKnowsThePersistence(String module) {
        noClasses().that().resideOutsideOfPackages(module, START)
                .should().dependOnClassesThat().resideInAPackage(module)
                .because("it can then be replaced")
                .check(CLASSES);
    }

    @Test
    public void onlyIndexerAndSecurityUseJpa() {
        noClasses().that().resideOutsideOfPackages(INDEXER, SECURITY)
                .should().dependOnClassesThat().resideInAnyPackage(JPA)
                .check(CLASSES);
    }

    @Test
    public void controllersDoNotUseRepositories() {
        noClasses().that().resideInAPackage(CONTROLLERS)
                .should().dependOnClassesThat().resideInAPackage(REPOSITORIES)
                .because("the services use them")
                .check(CLASSES);
    }

    @Test
    public void onlyServicesBeginTransactions() {
        assertAll(
                () -> noClasses().that().resideOutsideOfPackage(SERVICES)
                        .should().beAnnotatedWith(Transactional.class)
                        .check(CLASSES),
                () -> noMethods().that().areDeclaredInClassesThat().resideOutsideOfPackage(SERVICES)
                        .should().beAnnotatedWith(Transactional.class)
                        .check(CLASSES));
    }

    @Test
    public void transactionsAreTheOnesOfSpring() {
        String other = "jakarta.transaction.Transactional";
        assertAll(
                () -> noClasses().should().beAnnotatedWith(other).as("no classes should have @" + other).check(CLASSES),
                () -> noMethods().should().beAnnotatedWith(other).as("no methods should have @" + other).check(CLASSES));
    }

    @Test
    public void coreIndexerAndStorageDoNotUseTheWeb() {
        noClasses().that().resideInAnyPackage(CORE, INDEXER, STORAGE)
                .should().dependOnClassesThat().resideInAnyPackage(WEB)
                .check(CLASSES);
    }

    @Test
    public void noFormatIsShared() {
        noFields().that().areStatic()
                .should().haveRawType(assignableTo(Format.class))
                .because("it only works with one thread")
                .check(CLASSES);
    }

    @Test
    public void packagesHaveNoCycles() {
        slices().matching(BACKEND + ".(**)")
                .should().beFreeOfCycles()
                .check(CLASSES);
    }

    /** Of the backend: what a module uses of other libraries has its own rules. */
    private static ArchRule onlyUses(String module, String... otherModules) {
        String[] allowed = Stream.concat(Stream.of(module), Stream.of(otherModules)).toArray(String[]::new);
        return noClasses().that().resideInAPackage(module)
                .should().dependOnClassesThat(resideInAPackage(BACKEND + "..").and(resideOutsideOfPackages(allowed)));
    }

}
