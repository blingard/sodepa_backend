package com.sodepa.erp.support;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Socle des tests d'intégration : un vrai PostgreSQL, le schéma construit par
 * les changelogs Liquibase, les dépôts Spring Data réels.
 *
 * <p>
 * Pourquoi une tranche JPA et pas un {@code @SpringBootTest} : l'application
 * complète exige Keycloak, Redis, RabbitMQ, ClickHouse, Vault et une centaine
 * de variables d'environnement. Ce qui ne se vérifie qu'avec une base réelle —
 * les migrations, les contraintes, les requêtes JPQL et natives, les règles
 * qui relisent la base — tient dans cette tranche. Chaque classe de test
 * importe les composants qu'elle exerce et double ce qui sort de la base.
 * </p>
 *
 * <p>
 * Le conteneur est démarré une fois pour toute la suite (bloc statique), et
 * Ryuk le supprime à la fin de la JVM. Les classes qui partagent la même
 * configuration partagent aussi le contexte Spring, mis en cache. Chaque test
 * s'exécute dans une transaction annulée à la fin : les données d'un test ne
 * fuient pas dans le suivant.
 * </p>
 *
 * <p>
 * {@code ddl-auto=update} reproduit le démarrage réel : Liquibase d'abord,
 * puis Hibernate complète les tables qui n'ont pas encore de changelog
 * ({@code maker_checker_requests}, voir les dettes du CLAUDE.md).
 * {@link com.sodepa.erp.budgetaire.SchemaBudgetaireLiquibaseTest} vérifie, lui,
 * que les tables budgétaires viennent toutes de Liquibase.
 * </p>
 *
 * <p>
 * Docker est requis. Sur un poste sans Docker :
 * {@code ./mvnw test -DexcludedGroups=integration}.
 * </p>
 */
@Tag("integration")
@DataJpaTest(properties = {
        // application.yml ne contient que des ${VARIABLE} : la tranche n'a
        // besoin que de celles-ci, la source de données venant du conteneur.
        "PROFILE=integration",
        "spring.jpa.hibernate.ddl-auto=update",
        "spring.jpa.show-sql=false",
        "spring.jpa.properties.hibernate.format_sql=false",
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public abstract class PostgresIntegrationTest {

    /** Même version majeure que le service {@code sodepa_bd} de docker-compose.yml. */
    @ServiceConnection
    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

    static {
        POSTGRES.start();
    }
}
