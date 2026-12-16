package com.sodepa.erp.ged.adapters.sodepa;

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
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seeder idempotent initialisant les 11 types documentaires SODEPA (dont {@code COMMUNIQUE_AO}
 * sous niveau {@code PUBLIC_EXTERNE}) et l'arborescence racine du plan de classement GED.
 * <p>
 * Ne modifie jamais les types ou dossiers déjà personnalisés en base.
 * </p>
 */
@Slf4j
@Component
@Order(8)
@RequiredArgsConstructor
public class SodepaGedReferentielSeeder implements CommandLineRunner {

    private final GedTypeDocumentRepository typeRepository;
    private final GedDossierRepository dossierRepository;
    private final GedProperties properties;

    @Override
    @Transactional
    public void run(String... args) {
        int createdTypes = seedMissingTypes();
        int createdFolders = seedMissingFolders();
        if (createdTypes > 0 || createdFolders > 0) {
            log.info("[GED-SEEDER] Référentiel initialisé : {} type(s) et {} dossier(s) créés.",
                    createdTypes, createdFolders);
        }
    }

    private int seedMissingTypes() {
        Instant now = Instant.now();
        List<GedTypeDocumentEntity> catalog = List.of(
                buildType("COMMUNIQUE_AO", "Communiqué Officiel / Avis d'Appel d'Offres", "PUBLICATION",
                        "PUB/{AAAA}/{SEQ:04d}", ConfidentialityLevel.PUBLIC_EXTERNE, 10,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true,
                        Map.of(
                                "type", "object",
                                "required", List.of("objet", "directionResponsable"),
                                "additionalProperties", false,
                                "properties", Map.of(
                                        "objet", Map.of("type", "string", "minLength", 5, "maxLength", 250),
                                        "numeroAO", Map.of("type", "string", "maxLength", 60),
                                        "dateCloture", Map.of("type", "string", "format", "date"),
                                        "directionResponsable", Map.of("type", "string", "maxLength", 60)
                                )
                        ), now),
                buildType("COURRIER_ARRIVEE", "Courrier Arrivée", "COURRIER",
                        "CA/{AAAA}/{SEQ:05d}", ConfidentialityLevel.RESTREINT_UNITE, 10,
                        DocumentRetentionDisposition.TRI, false, false,
                        Map.of(
                                "type", "object",
                                "required", List.of("expediteur", "objet"),
                                "properties", Map.of(
                                        "expediteur", Map.of("type", "string", "maxLength", 200),
                                        "objet", Map.of("type", "string", "maxLength", 300),
                                        "referenceExterne", Map.of("type", "string", "maxLength", 120)
                                )
                        ), now),
                buildType("COURRIER_DEPART", "Courrier Départ / Missive", "COURRIER",
                        "CD/{AAAA}/{UNITE}/{SEQ:05d}", ConfidentialityLevel.RESTREINT_UNITE, 10,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true,
                        Map.of(
                                "type", "object",
                                "required", List.of("destinataire", "objet"),
                                "properties", Map.of(
                                        "destinataire", Map.of("type", "string", "maxLength", 200),
                                        "objet", Map.of("type", "string", "maxLength", 300)
                                )
                        ), now),
                buildType("NOTE_SERVICE", "Note de Service", "ACTE_INTERNE",
                        "NS/{AAAA}/{UNITE}/{SEQ:04d}", ConfidentialityLevel.PUBLIC_INTERNE, 10,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true,
                        Map.of(
                                "type", "object",
                                "required", List.of("objet"),
                                "properties", Map.of(
                                        "objet", Map.of("type", "string", "maxLength", 300),
                                        "dateApplication", Map.of("type", "string", "format", "date")
                                )
                        ), now),
                buildType("CIRCULAIRE", "Circulaire", "ACTE_INTERNE",
                        "CIRC/{AAAA}/{SEQ:03d}", ConfidentialityLevel.PUBLIC_INTERNE, 15,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true, null, now),
                buildType("DECISION", "Décision / Acte DG", "ACTE_DIRECTION",
                        "DEC/{AAAA}/DG/{SEQ:04d}", ConfidentialityLevel.RESTREINT_UNITE, 30,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true, null, now),
                buildType("PV_REUNION", "Procès-Verbal / Compte Rendu", "GOUVERNANCE",
                        "PV/{AAAA}/{UNITE}/{SEQ:04d}", ConfidentialityLevel.RESTREINT_UNITE, 10,
                        DocumentRetentionDisposition.TRI, false, false, null, now),
                buildType(SodepaGedReunionsBridge.TYPE_VIDEO, "Enregistrement de réunion", "GOUVERNANCE",
                        "ENR/{AAAA}/{SEQ:05d}", ConfidentialityLevel.CONFIDENTIEL, 1,
                        DocumentRetentionDisposition.ELIMINATION, false, false, null, now),
                buildType(SodepaGedReunionsBridge.TYPE_TEXTE, "Retranscription de réunion", "GOUVERNANCE",
                        "RTR/{AAAA}/{SEQ:05d}", ConfidentialityLevel.CONFIDENTIEL, 10,
                        DocumentRetentionDisposition.TRI, false, false, null, now),
                buildType("CONTRAT_MARCHE", "Contrat / Marché Public", "JURIDIQUE_MARCHE",
                        "CTR/{AAAA}/{SEQ:04d}", ConfidentialityLevel.CONFIDENTIEL, 10,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true,
                        Map.of(
                                "type", "object",
                                "required", List.of("attributaire", "objet"),
                                "properties", Map.of(
                                        "attributaire", Map.of("type", "string", "maxLength", 200),
                                        "objet", Map.of("type", "string", "maxLength", 300),
                                        "montantFcfa", Map.of("type", "number", "minimum", 0)
                                )
                        ), now),
                buildType("PIECE_ACHAT", "Pièce Justificative Achat", "FINANCE_ACHATS",
                        "ACH/{AAAA}/{SEQ:06d}", ConfidentialityLevel.RESTREINT_UNITE, 10,
                        DocumentRetentionDisposition.ELIMINATION, false, false, null, now),
                buildType("DOSSIER_RH", "Document RH Collaborateur", "RESSOURCES_HUMAINES",
                        "RH/{AAAA}/{SEQ:05d}", ConfidentialityLevel.TRES_CONFIDENTIEL, 50,
                        DocumentRetentionDisposition.TRI, false, false, null, now),
                buildType("RAPPORT_AUDIT", "Rapport d'Audit / Contrôle", "AUDIT_CONTROLE",
                        "AUD/{AAAA}/{SEQ:03d}", ConfidentialityLevel.TRES_CONFIDENTIEL, 15,
                        DocumentRetentionDisposition.CONSERVATION_DEFINITIVE, true, true, null, now)
        );

        int count = 0;
        for (GedTypeDocumentEntity candidate : catalog) {
            if (!typeRepository.existsByCodeIgnoreCase(candidate.getCode())) {
                typeRepository.save(candidate);
                count++;
            }
        }
        return count;
    }

    private int seedMissingFolders() {
        String tenantId = properties.getMultiTenant().getDefaultTenantId();
        Instant now = Instant.now();
        int count = 0;

        GedDossierEntity root = ensureFolder(tenantId, null, "GED_SODEPA", "Référentiel GED SODEPA",
                "/GED_SODEPA/", "DG", ConfidentialityLevel.PUBLIC_INTERNE, now);
        if (root != null && root.getCreeLe().equals(now)) {
            count++;
        }

        List<FolderSpec> children = List.of(
                new FolderSpec("PUBLICATIONS", "Publications & Appels d'Offres", "CELL_COM", ConfidentialityLevel.PUBLIC_EXTERNE),
                new FolderSpec("COURRIER", "Service Courrier (GEC)", "SERV_COURRIER", ConfidentialityLevel.RESTREINT_UNITE),
                new FolderSpec("ACTES_DG", "Actes de Direction Générale", "DG", ConfidentialityLevel.RESTREINT_UNITE),
                new FolderSpec("ACHATS", "Dossiers & Pièces Achats", "DAF", ConfidentialityLevel.RESTREINT_UNITE),
                new FolderSpec("RH", "Dossiers du Personnel (SDRH)", "SD_RH", ConfidentialityLevel.TRES_CONFIDENTIEL),
                new FolderSpec("AUDIT", "Audits & Contrôle Interne", "DCAI", ConfidentialityLevel.TRES_CONFIDENTIEL)
        );
        for (FolderSpec spec : children) {
            GedDossierEntity child = ensureFolder(
                    tenantId, root, spec.code(), spec.nom(),
                    "/GED_SODEPA/" + spec.code() + "/", spec.uniteCode(), spec.confidentialite(), now);
            if (child != null && child.getCreeLe().equals(now)) {
                count++;
            }
        }
        return count;
    }

    private GedDossierEntity ensureFolder(
            String tenantId,
            GedDossierEntity parent,
            String code,
            String nom,
            String path,
            String uniteCode,
            ConfidentialityLevel confidentiality,
            Instant now
    ) {
        return dossierRepository.findByTenantIdAndCodeIgnoreCase(tenantId, code)
                .orElseGet(() -> dossierRepository.save(GedDossierEntity.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantId)
                        .parent(parent)
                        .code(code)
                        .nom(nom)
                        .materializedPath(path)
                        .uniteProprietaireCode(uniteCode)
                        .confidentialiteDefaut(confidentiality)
                        .heriteAcl(true)
                        .creeLe(now)
                        .build()));
    }

    private static GedTypeDocumentEntity buildType(
            String code,
            String libelle,
            String famille,
            String patternChrono,
            ConfidentialityLevel conf,
            int duaAnnees,
            DocumentRetentionDisposition sortFinal,
            boolean signatureRequise,
            boolean pdfaObligatoire,
            Map<String, Object> schema,
            Instant now
    ) {
        return GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle(libelle)
                .famille(famille)
                .patternChrono(patternChrono)
                .metadataSchema(schema)
                .confidentialiteDefaut(conf)
                .duaAnnees(duaAnnees)
                .sortFinal(sortFinal)
                .signatureRequise(signatureRequise)
                .pdfaObligatoire(pdfaObligatoire)
                .actif(true)
                .creeLe(now)
                .build();
    }

    private record FolderSpec(
            String code,
            String nom,
            String uniteCode,
            ConfidentialityLevel confidentialite
    ) {
    }
}
