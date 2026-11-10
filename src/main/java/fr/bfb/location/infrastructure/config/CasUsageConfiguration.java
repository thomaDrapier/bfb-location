package fr.bfb.location.infrastructure.config;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase;
import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.application.port.sortie.ClientRepository;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.application.service.ActualisationContratsService;
import fr.bfb.location.application.service.ClientService;
import fr.bfb.location.application.service.ContratService;
import fr.bfb.location.application.service.VehiculeService;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.MatchAlwaysTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/**
 * Assemblage de l'application : c'est ici, et seulement ici, que l'on branche les cas d'usage
 * (Java pur) sur leurs adaptateurs (base de données, horloge) et que l'on ajoute les transactions.
 *
 * <p>Les services applicatifs ne portent aucune annotation Spring. Pour qu'ils soient malgré
 * tout transactionnels, chacun est enveloppé dans un <em>proxy</em> : un objet intermédiaire qui
 * ouvre une transaction avant chaque appel, la valide si tout s'est bien passé, et l'annule
 * entièrement si une exception est levée. Un cas d'usage est donc « tout ou rien » :
 * par exemple, une panne met à jour le véhicule ET ses contrats, ou alors ne change rien.</p>
 */
@Configuration
public class CasUsageConfiguration {

    @Bean
    ClientUseCases clientUseCases(ClientRepository clients, ContratRepository contrats, Horloge horloge,
                                  PlatformTransactionManager transactions) {
        return transactionnel(ClientUseCases.class, new ClientService(clients, contrats, horloge), transactions);
    }

    @Bean
    VehiculeUseCases vehiculeUseCases(VehiculeRepository vehicules, ContratRepository contrats, Horloge horloge,
                                      PlatformTransactionManager transactions) {
        return transactionnel(VehiculeUseCases.class, new VehiculeService(vehicules, contrats, horloge), transactions);
    }

    @Bean
    ContratUseCases contratUseCases(ContratRepository contrats, ClientRepository clients,
                                    VehiculeRepository vehicules, Horloge horloge,
                                    PlatformTransactionManager transactions) {
        return transactionnel(ContratUseCases.class,
                new ContratService(contrats, clients, vehicules, horloge), transactions);
    }

    @Bean
    ActualisationContratsUseCase actualisationContratsUseCase(ContratRepository contrats,
                                                              VehiculeRepository vehicules, Horloge horloge,
                                                              PlatformTransactionManager transactions) {
        return transactionnel(ActualisationContratsUseCase.class,
                new ActualisationContratsService(contrats, vehicules, horloge), transactions);
    }

    /**
     * Enveloppe un cas d'usage dans un proxy transactionnel.
     *
     * @param port    l'interface (port d'entrée) que le reste de l'application utilisera
     * @param service l'implémentation réelle, en Java pur
     */
    private static <T> T transactionnel(Class<T> port, T service, PlatformTransactionManager transactions) {
        ProxyFactory fabrique = new ProxyFactory(service);
        fabrique.setInterfaces(port);
        // « MatchAlways » : toutes les méthodes du port s'exécutent dans une transaction.
        fabrique.addAdvice(new TransactionInterceptor(transactions, new MatchAlwaysTransactionAttributeSource()));
        return port.cast(fabrique.getProxy());
    }
}
