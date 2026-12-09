package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seeder idempotent dédié à l'extension Service Courrier (GEC).
 * S'exécute après {@code SodepaGedReferentielSeeder} uniquement lorsque {@code ged.courrier.enabled=true}
 * et garantit l'existence des 4 types GEC ({@code COURRIER_ARRIVEE}, {@code COURRIER_DEPART},
 * {@code COURRIER_INTERNE}, {@code BORDEREAU_TRANS}) ainsi que du dossier {@code COURRIER}.
 */
@Component
@Order(9)
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class GecCourrierReferentielSeeder implements CommandLineRunner {

    private static final String DEFAULT_TENANT = "default";

    private final GedTypeDocumentRepository typeRepository;
    private final GedDossierRepository dossierRepository;
    private final GedProperties gedProperties;

    @Override
    @Transactional
    public void run(String... args) {
        Instant now = Instant.now();
        int createdTypes = 0;

        createdTypes += ensureTypeIfAbsent(
                "COURRIER_ARRIVEE",
                "Courrier Arrivée",
                "CA/{AAAA}/{SEQ:05d}",
                ConfidentialityLevel.RESTREINT_UNITE,
                10,
                DocumentRetentionDisposition.TRI,
                false,
                false,
                Map.of(
                        "type", "object",
                        "required", List.of("expediteur", "objet"),
                        "properties", Map.of(
                                "expediteur", Map.of("type", "string", "maxLength", 200),
                                "objet", Map.of("type", "string", "maxLength", 300),
                                "referenceExterne", Map.of("type", "string", "maxLength", 120)
                        )
                ),
                now
        );

        createdTypes += ensureTypeIfAbsent(
                "COURRIER_DEPART",
                "Courrier Départ / Missive",
                "CD/{AAAA}/{UNITE}/{SEQ:05d}",
                ConfidentialityLevel.RESTREINT_UNITE,
                10,
                DocumentRetentionDisposition.CONSERVATION_DEFINITIVE,
                true,
                true,
                Map.of(
                        "type", "object",
                        "required", List.of("destinataire", "objet"),
                        "properties", Map.of(
                                "destinataire", Map.of("type", "string", "maxLength", 200),
                                "objet", Map.of("type", "string", "maxLength", 300)
                        )
                ),
                now
        );

        createdTypes += ensureTypeIfAbsent(
                "COURRIER_INTERNE",
                "Courrier Interne / Liaison",
                "CI/{UNITE}/{AAAA}/{SEQ:04d}",
                ConfidentialityLevel.PUBLIC_INTERNE,
                5,
                DocumentRetentionDisposition.TRI,
                false,
                false,
                Map.of(
                        "type", "object",
                        "required", List.of("objet"),
                        "properties", Map.of(
                                "objet", Map.of("type", "string", "maxLength", 300),
                                "uniteOrigine", Map.of("type", "string", "maxLength", 60),
                                "uniteDestinataire", Map.of("type", "string", "maxLength", 60)
                        )
                ),
                now
        );

        createdTypes += ensureTypeIfAbsent(
                "BORDEREAU_TRANS",
                "Bordereau de Transmission GEC",
                "BT/{AAAA}/{SEQ:04d}",
                ConfidentialityLevel.PUBLIC_INTERNE,
                10,
                DocumentRetentionDisposition.CONSERVATION_DEFINITIVE,
                false,
                true,
                Map.of(
                        "type", "object",
                        "required", List.of("numeroBordereau"),
                        "properties", Map.of(
                                "numeroBordereau", Map.of("type", "string", "maxLength", 80),
                                "uniteDestinataire", Map.of("type", "string", "maxLength", 60),
                                "nombreCourriers", Map.of("type", "integer", "minimum", 1)
                        )
                ),
                now
        );

        boolean folderCreated = ensureCourrierFolderIfAbsent(now);
        if (createdTypes > 0 || folderCreated) {
            log.info("Référentiel GEC Courrier initialisé ({} type(s) créé(s), dossier COURRIER={}).",
                    createdTypes, folderCreated ? "créé" : "existant");
        }
    }

    private int ensureTypeIfAbsent(
            String code,
            String libelle,
            String patternChrono,
            ConfidentialityLevel confidentialite,
            int duaAnnees,
            DocumentRetentionDisposition sortFinal,
            boolean signatureRequise,
            boolean pdfaObligatoire,
            Map<String, Object> metadataSchema,
            Instant now
    ) {
        if (typeRepository.findByCodeIgnoreCase(code).isPresent()) {
            return 0;
        }
        GedTypeDocumentEntity entity = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle(libelle)
                .famille("COURRIER")
                .patternChrono(patternChrono)
                .metadataSchema(metadataSchema)
                .confidentialiteDefaut(confidentialite)
                .duaAnnees(duaAnnees)
                .sortFinal(sortFinal)
                .signatureRequise(signatureRequise)
                .pdfaObligatoire(pdfaObligatoire)
                .actif(true)
                .creeLe(now)
                .build();
        typeRepository.save(entity);
        return 1;
    }

    private boolean ensureCourrierFolderIfAbsent(Instant now) {
        if (dossierRepository.findByTenantIdAndCodeIgnoreCase(DEFAULT_TENANT, "COURRIER").isPresent()) {
            return false;
        }
        GedDossierEntity root = dossierRepository.findByTenantIdAndCodeIgnoreCase(DEFAULT_TENANT, "SODEPA").orElse(null);
        String materializedPath = root != null ? root.getMaterializedPath() + "/COURRIER" : "/COURRIER";
        GedDossierEntity courrierFolder = GedDossierEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(DEFAULT_TENANT)
                .parent(root)
                .code("COURRIER")
                .nom("Service Courrier (GEC)")
                .materializedPath(materializedPath)
                .uniteProprietaireCode(gedProperties.getCourrier().getUniteCourrierCode())
                .confidentialiteDefaut(ConfidentialityLevel.RESTREINT_UNITE)
                .heriteAcl(true)
                .creeLe(now)
                .build();
        dossierRepository.save(courrierFolder);
        return true;
    }
}
