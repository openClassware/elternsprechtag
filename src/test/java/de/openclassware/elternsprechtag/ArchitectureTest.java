package de.openclassware.elternsprechtag;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.ParentLayout;
import com.vaadin.flow.router.Route;
import de.openclassware.elternsprechtag.schulorganisation.domain.Aggregate;
import de.openclassware.elternsprechtag.layout.MainLayout;
import de.openclassware.elternsprechtag.layout.PageLayout;
import de.openclassware.elternsprechtag.sprechtag.domain.AggregateRoot;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The architecture rules from ADR 0003 as a test, not as a declaration of intent.
 *
 * <p>The reason stands in the ADR: rules nobody can check drift — the findings F1–F9 are the proof,
 * and with considerably simpler rules than these. Questions like "does this view know an
 * aggregate?" cannot be answered reliably in a review, but can in a test.
 *
 * <p>The entire project is checked: since the last slice of the conversion all domain code lies in
 * one of the two contexts, user interface and dispatch included. Outside stand only {@code config}
 * (Spring and Vaadin wiring) and {@code security} (the one role).
 */
class ArchitectureTest {

  private static final String BASE_PACKAGE = "de.openclassware.elternsprechtag";
  private static final String SPRECHTAG = BASE_PACKAGE + ".sprechtag";
  private static final String SCHULORGANISATION = BASE_PACKAGE + ".schulorganisation";

  private final JavaClasses classes =
      new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages(BASE_PACKAGE);

  @Test
  void domain_importsOnlyJdk() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      noClasses()
          .that()
          .resideInAPackage(context + ".domain..")
          .should()
          .dependOnClassesThat()
          .resideOutsideOfPackages(context + ".domain..", "java..", "javax..")
          .as("The domain is free of technology: no Spring, no Lombok, no persistence, no Vaadin")
          .check(classes);
    }
  }

  @Test
  void noViewKnowsAnAggregate() {
    noClasses()
        .that()
        .resideInAnyPackage(SPRECHTAG + ".adapter.in..", SCHULORGANISATION + ".adapter.in..")
        .should()
        .dependOnClassesThat()
        .areAssignableTo(AggregateRoot.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(Aggregate.class)
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName(Buchung.class.getName())
        .as("Across the presenter boundary go exclusively records, never an aggregate")
        .check(classes);
  }

  @Test
  void aggregatesReferenceEachOtherOnlyByTypedIds() {
    noFields()
        .that()
        .areDeclaredInClassesThat()
        .areAssignableTo(AggregateRoot.class)
        .or()
        .areDeclaredInClassesThat()
        .areAssignableTo(Aggregate.class)
        .should()
        .haveRawType(assignableTo(AggregateRoot.class))
        .orShould()
        .haveRawType(assignableTo(Aggregate.class))
        .as("Across an aggregate boundary leads a typed id, no object navigation")
        .check(classes);
  }

  /**
   * An adapter is a directory below {@code in}/{@code out} together with everything in it — not
   * every single subpackage. Hence {@code (*).(*)..} and not {@code (**)}: otherwise {@code in.web}
   * and {@code in.web.components} would be two slices, and a view that uses one of its own
   * components would count as a violation.
   *
   * <p>What lies directly in {@code adapter} deliberately falls out of the pattern: there stands
   * what several adapters may share (today {@code ZugangsLink}; the date
   * formatting moved out to {@code format}, shared by both contexts).
   */
  @Test
  void adaptersDoNotKnowEachOther() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      slices()
          .matching(context + ".adapter.(*).(*)..")
          .should()
          .notDependOnEachOther()
          .as("An adapter fulfills a port; a second adapter is of no concern to it")
          .check(classes);
    }
  }

  @Test
  void applicationKnowsNoAdapter() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      noClasses()
          .that()
          .resideInAPackage(context + ".application..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage(context + ".adapter..")
          .as("The dependency points inwards: adapters know ports, not the other way round")
          .check(classes);
    }
  }

  @Test
  void domainKnowsNoApplicationAndNoAdapter() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      noClasses()
          .that()
          .resideInAPackage(context + ".domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(context + ".application..", context + ".adapter..")
          .as("The core knows nothing of what uses it")
          .check(classes);
    }
  }

  // --- The context boundary (Issue #140) --------------------------------------------------------

  /**
   * The dependency is <b>one-sided</b>: the Sprechtag reads Stammdaten, the Schulorganisation knows
   * nothing of Sprechtage.
   *
   * <p>That is the rule without which the second context would be none. A single import in the
   * opposite direction — be it only a {@code KlasseId} that could conveniently be reused — turns
   * two contexts into one package with two subfolders.
   */
  @Test
  void schulorganisationDoesNotKnowTheSprechtag() {
    noClasses()
        .that()
        .resideInAPackage(SCHULORGANISATION + "..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(SPRECHTAG + "..")
        .as("The Schulorganisation knows nothing of the Sprechtag — the dependency is one-sided")
        .check(classes);
  }

  /**
   * And in the allowed direction it only goes through the door: through {@code port/in}, not past
   * it at the aggregates, ports out or persistence models of the other context.
   *
   * <p>The rule applies to <b>everything outside</b> the Schulorganisation, not only to the
   * Sprechtag context — also to the wiring under {@code config} and to everything that joins it
   * later. A presenter with a {@code Lehrkraft} aggregate in its hand is exactly the mistake this
   * rule is meant to prevent, and for that it has to apply everywhere.
   */
  @Test
  void onlyPortInLeadsFromOutsideIntoTheSchulorganisation() {
    noClasses()
        .that()
        .resideOutsideOfPackage(SCHULORGANISATION + "..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            SCHULORGANISATION + ".domain..",
            SCHULORGANISATION + ".adapter..",
            SCHULORGANISATION + ".application.service..",
            SCHULORGANISATION + ".application.port.out..")
        .as("Into a foreign context leads exactly one way: its port/in")
        .check(classes);
  }

  /**
   * The Schulorganisation has its own web adapter (ADR 0009): the Stammdatenpflege. It is an
   * entrance door of this context and therefore knows nothing of the Sprechtag — neither a view
   * nor a component nor a type. What both web adapters share lives in {@code layout} and {@code
   * format}, outside both contexts.
   */
  @Test
  void schulorganisationWebAdapterImportsNothingFromTheSprechtag() {
    noClasses()
        .that()
        .resideInAPackage(SCHULORGANISATION + ".adapter.in..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(SPRECHTAG + "..")
        .as("The web adapter of the Schulorganisation imports nothing from the Sprechtag context")
        .allowEmptyShould(true) // the first page of the Stammdatenpflege follows with #286
        .check(classes);
  }

  /**
   * The shared layout belongs to neither context: both web adapters may use it only because it
   * knows neither of them.
   */
  @Test
  void sharedLayoutAndFormatsKnowNeitherContext() {
    noClasses()
        .that()
        .resideInAnyPackage(BASE_PACKAGE + ".layout..", BASE_PACKAGE + ".format..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(SPRECHTAG + "..", SCHULORGANISATION + "..")
        .as("The shared layout and formatting import neither of the two contexts")
        .check(classes);
  }

  // --- Visibility (Issue #141) -----------------------------------------------------------------

  /**
   * The ports are the outer surface of the context. What fulfills them — adapters, mappers,
   * persistence models — is inner life and belongs behind the lid of the package: a {@code
   * SprechtagRow} or a mail sender that can be imported from outside is a second outer surface
   * nobody has decided on.
   *
   * <p>Only top-level classes are checked. A record in an interface is implicitly {@code public} —
   * that is no decision but Java.
   */
  @Test
  void outboundAdapterInternals_stayInThePackage() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      noClasses()
          .that()
          .resideInAPackage(context + ".adapter.out..")
          .and()
          .areTopLevelClasses()
          .should()
          .bePublic()
          .as("Outbound adapters, mappers and persistence models are package-private")
          .check(classes);
    }
  }

  /**
   * The same one layer further in: to the outside the use case port holds, not the class that
   * fulfills it. If the service were visible, the port could be bypassed without anyone noticing.
   */
  @Test
  void useCaseImplementationsArePackagePrivate() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      noClasses()
          .that()
          .resideInAPackage(context + ".application.service..")
          .and()
          .areTopLevelClasses()
          .should()
          .bePublic()
          .as("To the outside the port holds, not its implementation")
          .check(classes);
    }
  }

  /**
   * In the web adapter the same rule applies only to the presenters: the view classes have to stay
   * {@code public} (Vaadin constructs them through the route, and the navigation refers to {@code
   * X.ROUTE} across packages). Their presenter, on the other hand, is nobody's business but their
   * own.
   */
  @Test
  void presentersArePackagePrivate() {
    noClasses()
        .that()
        .resideInAnyPackage(
            SPRECHTAG + ".adapter.in.web..",
            SCHULORGANISATION + ".adapter.in.web..",
            BASE_PACKAGE + ".layout..")
        .and()
        .haveSimpleNameEndingWith("Presenter")
        .should()
        .bePublic()
        .as("A presenter belongs to its view — not to the project")
        .check(classes);
  }

  /**
   * Imprint and privacy policy stand in the footer of every web view (Issue #230). The footer is
   * carried by the {@link PageLayout}; every route therefore has to hang on it — directly or
   * through its layout. A new view with {@code autoLayout = false} or a layout of its own would
   * otherwise silently drop out of the footer.
   */
  @Test
  void everyRouteHangsOnThePageLayout() {
    List<String> withoutFooter =
        classes.stream()
            .filter(type -> type.isAnnotatedWith(Route.class))
            .map(JavaClass::reflect)
            .filter(view -> outermostLayout(view) != PageLayout.class)
            .map(Class::getName)
            .toList();

    assertThat(withoutFooter).as("Routes outside the PageLayout").isEmpty();
  }

  private static Class<?> outermostLayout(Class<?> view) {
    Route route = view.getAnnotation(Route.class);
    Class<?> layout = route.layout();
    if (layout == UI.class && route.autoLayout()) {
      // Without an explicit layout the @Layout of the application applies — the MainLayout.
      layout = MainLayout.class;
    }
    while (layout.isAnnotationPresent(ParentLayout.class)) {
      layout = layout.getAnnotation(ParentLayout.class).value();
    }
    return layout;
  }
}
