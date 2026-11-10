package fr.bfb.location.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Présentation de la documentation interactive de l'API (Swagger UI), générée automatiquement
 * à partir des contrôleurs : http://localhost:8080/swagger-ui.html
 */
@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI documentationApi() {
        return new OpenAPI().info(new Info()
                .title("BFB – Gestion des locations automobiles")
                .version("v1")
                .description("""
                        API de gestion des clients, des véhicules et des contrats de location.

                        **Principales règles métier**
                        - un client est unique par son nom, son prénom et sa date de naissance ;
                        - deux clients ne peuvent pas avoir le même numéro de permis ;
                        - un véhicule est unique par son immatriculation ;
                        - un véhicule ne peut être loué que par un seul client sur une période donnée ;
                        - un véhicule en panne ne peut pas être loué, et ses contrats en attente sont annulés ;
                        - un contrat dont la date de fin est dépassée passe « en retard » ; si ce retard empêche \
                        le contrat suivant de démarrer, ce dernier est annulé.

                        Les erreurs sont renvoyées au format *Problem Details* (RFC 9457), avec un champ `code` stable.
                        """));
    }
}
