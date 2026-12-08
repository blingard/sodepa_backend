package com.sodepa.erp.ged.core.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration racine du noyau hexagonal GED (sans dépendance vers le projet hôte).
 */
@Configuration
@EnableConfigurationProperties(GedProperties.class)
public class GedCoreAutoConfiguration {
}
