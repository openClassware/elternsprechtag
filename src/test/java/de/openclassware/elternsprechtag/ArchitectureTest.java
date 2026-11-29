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
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.MainLayout;
import de.openclassware.elternsprechtag.sprechtag.adapter.in.web.layouts.PageLayout;
import de.openclassware.elternsprechtag.sprechtag.domain.AggregateRoot;
import de.openclassware.elternsprechtag.sprechtag.domain.Buchung;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Die Architekturregeln aus ADR 0003 als Test, nicht als Absichtserklärung.
 *
 * <p>Der Grund steht in der ADR: Regeln, die niemand prüfen kann, driften — die Findings F1–F9 sind
 * der Beleg, und zwar bei deutlich einfacheren Regeln als diesen. Fragen wie „kennt dieser View ein
 * Aggregat?" sind im Review nicht zuverlässig zu beantworten, im Test schon.
 *
 * <p>Geprüft wird das gesamte Projekt: Seit der letzten Scheibe des Umbaus liegt aller fachliche
 * Code in einem der beiden Kontexte, Oberfläche und Versand eingeschlossen. Außerhalb stehen nur
 * noch {@code config} (Spring- und Vaadin-Verdrahtung) und {@code security} (die eine Rolle).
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
          .as("Die Domäne ist technologiefrei: kein Spring, kein Lombok, keine Persistenz, kein Vaadin")
          .check(classes);
    }
  }

  @Test
  void noViewKnowsAnAggregate() {
    noClasses()
        .that()
        .resideInAPackage(SPRECHTAG + ".adapter.in..")
        .should()
        .dependOnClassesThat()
        .areAssignableTo(AggregateRoot.class)
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName(Buchung.class.getName())
        .as("Über die Presenter-Grenze gehen ausschließlich Records, nie ein Aggregat")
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
        .as("Über eine Aggregat-Grenze führt eine typisierte Id, keine Objektnavigation")
        .check(classes);
  }

  /**
   * Ein Adapter ist ein Verzeichnis unterhalb von {@code in}/{@code out} samt allem darin — nicht
   * jedes einzelne Unterpaket. Deshalb {@code (*).(*)..} und nicht {@code (**)}: Sonst wären
   * {@code in.web} und {@code in.web.components} zwei Scheiben, und ein View, der eine seiner
   * eigenen Komponenten benutzt, gälte als Verstoß.
   *
   * <p>Was direkt in {@code adapter} liegt, fällt bewusst aus dem Muster: Dort steht, was sich
   * mehrere Adapter teilen dürfen (heute {@code Formats}, die eine Datums-Formatierung, die
   * Oberfläche und Mailtext gemeinsam benutzen).
   */
  @Test
  void adaptersDoNotKnowEachOther() {
    for (String context : new String[] {SPRECHTAG, SCHULORGANISATION}) {
      slices()
          .matching(context + ".adapter.(*).(*)..")
          .should()
          .notDependOnEachOther()
          .as("Ein Adapter erfüllt einen Port; ein zweiter Adapter ist ihm gleichgültig")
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
          .as("Die Abhängigkeit zeigt nach innen: Adapter kennen Ports, nicht umgekehrt")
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
          .as("Der Kern weiß nichts von dem, was ihn benutzt")
          .check(classes);
    }
  }

  // --- Die Kontextgrenze (Issue #140) -----------------------------------------------------------

  /**
   * Die Abhängigkeit ist <b>einseitig</b>: Der Sprechtag liest Stammdaten, die Schulorganisation
   * weiß von Sprechtagen nichts.
   *
   * <p>Das ist die Regel, ohne die der zweite Kontext keiner wäre. Ein einziger Import in die
   * Gegenrichtung — und sei es nur eine {@code KlasseId}, die sich bequem wiederverwenden ließe —
   * macht aus zwei Kontexten ein Paket mit zwei Unterordnern.
   */
  @Test
  void schulorganisationDoesNotKnowTheSprechtag() {
    noClasses()
        .that()
        .resideInAPackage(SCHULORGANISATION + "..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(SPRECHTAG + "..")
        .as("Die Schulorganisation weiß nichts vom Sprechtag — die Abhängigkeit ist einseitig")
        .check(classes);
  }

  /**
   * Und in der erlaubten Richtung geht es nur durch die Tür: über {@code port/in}, nicht an den
   * Aggregaten, Ports out oder Persistenzmodellen des anderen Kontexts vorbei.
   *
   * <p>Die Regel gilt für <b>alles außerhalb</b> der Schulorganisation, nicht nur für den
   * Sprechtag-Kontext — auch für die Verdrahtung unter {@code config} und für alles, was später
   * danebentritt. Ein Presenter mit einem {@code Lehrkraft}-Aggregat in der Hand ist genau der
   * Fehler, den diese Regel verhindern soll, und dafür muss sie überall gelten.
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
        .as("In einen fremden Kontext führt genau ein Weg: sein port/in")
        .check(classes);
  }

  /**
   * Die Schulorganisation hat <b>keinen Web-Adapter</b>. Alle Anwendungsfälle mit Oberfläche gehören
   * dem Sprechtag; entstünde hier eine zweite Eingangstür, gäbe es zwei Orte, an denen dieselbe
   * Frage beantwortet wird.
   */
  @Test
  void schulorganisationHasNoWebAdapter() {
    noClasses()
        .should()
        .resideInAPackage(SCHULORGANISATION + ".adapter.in..")
        .as("Die Schulorganisation hat keine Oberfläche — ihre Use Cases ruft der Sprechtag")
        .check(classes);
  }

  // --- Sichtbarkeit (Issue #141) ---------------------------------------------------------------

  /**
   * Die Ports sind die Außenfläche des Kontexts. Was sie erfüllt — Adapter, Mapper,
   * Persistenzmodelle — ist Innenleben und gehört hinter den Paketdeckel: Ein
   * {@code SprechtagRow} oder ein Mail-Sender, den man von außen importieren kann, ist eine
   * zweite Außenfläche, die niemand beschlossen hat.
   *
   * <p>Geprüft werden nur Top-Level-Klassen. Ein Record in einem Interface ist implizit
   * {@code public} — das ist keine Entscheidung, sondern Java.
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
          .as("Outbound-Adapter, Mapper und Persistenzmodelle sind package-private")
          .check(classes);
    }
  }

  /**
   * Dasselbe eine Schicht weiter innen: Nach außen gilt der Use-Case-Port, nicht die Klasse, die
   * ihn erfüllt. Wäre der Service sichtbar, ließe sich der Port umgehen, ohne dass es auffällt.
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
          .as("Nach außen gilt der Port, nicht seine Implementierung")
          .check(classes);
    }
  }

  /**
   * Im Web-Adapter gilt dieselbe Regel nur für die Presenter: Die View-Klassen müssen
   * {@code public} bleiben (Vaadin konstruiert sie über die Route, und die Navigation verweist
   * paketübergreifend auf {@code X.ROUTE}). Ihr Presenter dagegen geht niemanden außer sie selbst
   * etwas an.
   */
  @Test
  void presentersArePackagePrivate() {
    noClasses()
        .that()
        .resideInAPackage(SPRECHTAG + ".adapter.in.web..")
        .and()
        .haveSimpleNameEndingWith("Presenter")
        .should()
        .bePublic()
        .as("Ein Presenter gehört seinem View — nicht dem Projekt")
        .check(classes);
  }

  /**
   * Impressum und Datenschutzerklärung stehen im Footer jeder Web-View (Issue #230). Den Footer
   * trägt das {@link PageLayout}; jede Route muss deshalb — direkt oder über ihr Layout — darin
   * hängen. Eine neue View mit {@code autoLayout = false} oder eigenem Layout fiele sonst still
   * aus dem Footer.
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

    assertThat(withoutFooter).as("Routen außerhalb des Seitenlayouts").isEmpty();
  }

  private static Class<?> outermostLayout(Class<?> view) {
    Route route = view.getAnnotation(Route.class);
    Class<?> layout = route.layout();
    if (layout == UI.class && route.autoLayout()) {
      // Ohne ausdrückliches Layout greift das @Layout der Anwendung — das MainLayout.
      layout = MainLayout.class;
    }
    while (layout.isAnnotationPresent(ParentLayout.class)) {
      layout = layout.getAnnotation(ParentLayout.class).value();
    }
    return layout;
  }
}
