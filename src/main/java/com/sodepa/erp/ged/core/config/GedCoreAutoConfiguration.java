package com.sodepa.erp.ged.core.config;

import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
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
}
