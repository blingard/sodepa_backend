package com.sodepa.erp.ged.core.config;

import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedWorkflowPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Configuration racine du noyau hexagonal GED (sans dépendance vers le projet hôte).
 */
@Configuration
@EnableConfigurationProperties(GedProperties.class)
public class GedCoreAutoConfiguration {

    /**
     * Implémentation de repli sans état lorsque Redis n'est pas configuré dans l'hôte ou en test unitaire.
     */
    @Bean
    @ConditionalOnMissingBean(GedDistributedLockPort.class)
    public GedDistributedLockPort noOpGedDistributedLockPort() {
        return new GedDistributedLockPort() {
            @Override
            public boolean tryAcquire(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean refresh(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean release(UUID documentId, String lockToken) {
                return true;
            }

            @Override
            public void forceRelease(UUID documentId) {
                // Repli PostgreSQL uniquement.
            }
        };
    }

    /**
     * Implémentation de repli fail-closed lorsqu'aucun moteur de workflow externe n'est branché.
     */
    @Bean
    @ConditionalOnMissingBean(GedWorkflowPort.class)
    public GedWorkflowPort noOpGedWorkflowPort() {
        return new GedWorkflowPort() {
            @Override
            public GedWorkflowInstanceRef startWorkflow(GedWorkflowStartCommand command) {
                throw new UnsupportedOperationException(
                        "Aucun moteur de workflow externe n'est configuré (GedWorkflowPort absent).");
            }

            @Override
            public Optional<GedWorkflowStatus> findWorkflowStatus(UUID workflowInstanceId) {
                return Optional.empty();
            }
        };
    }
}
