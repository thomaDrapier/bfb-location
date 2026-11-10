package fr.bfb.location;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * L'architecture hexagonale n'est pas qu'un schéma : ses règles sont vérifiées à chaque
 * lancement des tests. Si quelqu'un ajoute par mégarde un import Spring dans le domaine,
 * ou fait appeler la base de données par un contrôleur, le build échoue.
 *
 * <pre>
 *   infrastructure ──▶ application ──▶ domain
 *   (Spring, JPA, REST)   (cas d'usage, ports)   (règles métier, Java pur)
 * </pre>
 */
class ArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void chargerLesClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("fr.bfb.location");
    }

    @Test
    void le_domaine_ne_depend_que_de_lui_meme_et_du_langage_java() {
        classes().that().resideInAPackage("..domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("..domain..", "java..")
                .because("le domaine porte les règles métier : il ne doit connaître ni Spring, ni JPA, ni HTTP")
                .check(classes);
    }

    @Test
    void l_application_ne_depend_que_du_domaine_et_du_langage_java() {
        classes().that().resideInAPackage("..application..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("..application..", "..domain..", "java..")
                .because("les cas d'usage orchestrent le domaine à travers des ports, sans aucune technologie")
                .check(classes);
    }

    @Test
    void rien_ne_depend_de_l_infrastructure_sauf_elle_meme() {
        noClasses().that().resideOutsideOfPackage("..infrastructure..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .because("les dépendances pointent toujours vers l'intérieur de l'hexagone")
                .check(classes);
    }

    @Test
    void les_adaptateurs_d_entree_passent_par_les_ports_et_non_par_les_services() {
        noClasses().that().resideInAnyPackage("..infrastructure.web..", "..infrastructure.planification..",
                        "..infrastructure.demo..")
                .should().dependOnClassesThat().resideInAPackage("..application.service..")
                .because("un contrôleur ne connaît que l'interface du cas d'usage, pas sa réalisation")
                .check(classes);
    }

    @Test
    void l_api_rest_ne_touche_jamais_directement_a_la_base_de_donnees() {
        noClasses().that().resideInAnyPackage("..infrastructure.web..", "..infrastructure.planification..",
                        "..infrastructure.demo..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure.persistence..",
                        "jakarta.persistence..", "org.springframework.data..")
                .because("toute lecture ou écriture passe par un cas d'usage")
                .check(classes);
    }

    @Test
    void la_persistance_ignore_tout_du_web() {
        noClasses().that().resideInAPackage("..infrastructure.persistence..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure.web..",
                        "org.springframework.web..", "org.springframework.http..")
                .because("deux adaptateurs ne se connaissent pas : ils ne se parlent qu'à travers l'hexagone")
                .check(classes);
    }

    @Test
    void seule_la_configuration_instancie_les_services_applicatifs() {
        noClasses().that().resideInAPackage("..infrastructure..")
                .and().resideOutsideOfPackage("..infrastructure.config..")
                .should().dependOnClassesThat().resideInAPackage("..application.service..")
                .because("l'assemblage (et l'ajout des transactions) se fait en un seul endroit")
                .check(classes);
    }
}
