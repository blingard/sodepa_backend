package com.sodepa.erp.ged.core.courrier;

import com.sodepa.erp.ged.core.config.GedProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Activation conditionnelle de l'extension Service Courrier (GEC) pilotée par {@code ged.courrier.enabled}.
 */
@Configuration
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GedCourrierFeatureConfiguration {

    @Bean
    public GedCourrierModuleStatus gedCourrierModuleStatus(GedProperties properties) {
        return new GedCourrierModuleStatus(
                true,
                properties.getCourrier().getUniteCourrierCode(),
                properties.getCourrier().getSlaDefautJours(),
                properties.getCourrier().getRelanceAvantEcheanceJours()
        );
    }

    public record GedCourrierModuleStatus(
            boolean enabled,
            String uniteCourrierCode,
            int slaDefautJours,
            int relanceAvantEcheanceJours
    ) {
    }
}
