package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Pont rétrocompatible entre le flux historique {@code AchatsService} ({@code ged_documents})
 * et le noyau GED v2 ({@code ged_document} + {@code ged_document_lien}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SodepaGedAchatsBridge {

    private final GedTypeDocumentRepository typeRepository;
    private final GedDossierRepository dossierRepository;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedDocumentLienRepository lienRepository;
    private final GedChronoService chronoService;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;

    @Transactional
    public void enregistrerPieceAchat(
            DocumentGedEntity legacyDocument,
            UUID dossierAchatId,
            String numeroDossier,
            String actorUsername
    ) {
        if (legacyDocument == null || dossierAchatId == null) {
            return;
        }
        GedTypeDocumentEntity pieceAchatType = typeRepository.findByCodeIgnoreCase("PIECE_ACHAT").orElse(null);
        if (pieceAchatType == null) {
            log.debug("[GED-BRIDGE] Type PIECE_ACHAT non initialisé, synchronisation v2 ignorée.");
            return;
        }

        String tenantId = properties.getMultiTenant().getDefaultTenantId();
        GedDossierEntity dossierAchats = dossierRepository.findByTenantIdAndCodeIgnoreCase(tenantId, "ACHATS").orElse(null);
        String chrono = chronoService.nextChrono(tenantId, pieceAchatType, "DAF", LocalDate.now());

        UUID docId = UUID.randomUUID();
        UUID verId = UUID.randomUUID();
        Instant now = Instant.now();
        String safeActor = (actorUsername == null || actorUsername.isBlank()) ? "SYSTEM" : actorUsername;

        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(docId)
                .tenantId(tenantId)
                .numeroChrono(chrono)
                .publicSlug(null)
                .titre("Proforma - " + (numeroDossier != null ? numeroDossier : dossierAchatId))
                .description(legacyDocument.getDescription())
                .typeDocument(pieceAchatType)
                .dossier(dossierAchats)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.RESTREINT_UNITE)
                .metadonnees(Map.of("legacyDocumentGedId", legacyDocument.getId().toString()))
                .versionCouranteId(verId)
                .uniteEmettriceCode("DAF")
                .auteurId(safeActor)
                .publieExterneLe(null)
                .dateFinDua(LocalDate.now().plusYears(Math.max(0, pieceAchatType.getDuaAnnees())))
                .legalHold(false)
                .creeLe(now)
                .build();
        documentRepository.save(doc);

        GedDocumentVersionEntity ver = GedDocumentVersionEntity.builder()
                .id(verId)
                .document(doc)
                .numeroMajeur(0)
                .numeroMineur(1)
                .numeroAffiche("v0.1")
                .bucketS3(legacyDocument.getS3Bucket())
                .s3ObjectKey(legacyDocument.getS3Cle())
                .nomFichier(legacyDocument.getNomFichier())
                .mimeType(legacyDocument.getContentType())
                .tailleOctets(legacyDocument.getTailleOctets() != null ? legacyDocument.getTailleOctets() : 0L)
                .sha256Hash(legacyDocument.getHashSha256())
                .estPdfa(false)
                .estSignePades(false)
                .estWormVerrouille(false)
                .statutOcr("NON_REQUIS")
                .auteurId(safeActor)
                .commentaireVersion("Synchronisé depuis AchatsService")
                .creeLe(now)
                .build();
        versionRepository.save(ver);

        lienRepository.save(GedDocumentLienEntity.builder()
                .id(UUID.randomUUID())
                .document(doc)
                .typeCible("MARCHE_DOSSIER")
                .cibleId(dossierAchatId.toString())
                .roleLien("PROFORMA")
                .creeLe(now)
                .build());

        auditChainService.record(
                tenantId,
                doc.getId(),
                ver.getId(),
                "ACHATS_BRIDGE_SYNCED",
                safeActor,
                safeActor,
                "DAF",
                ConfidentialityLevel.RESTREINT_UNITE,
                DocumentLifecycleStatus.BROUILLON,
                false,
                true,
                null,
                Map.of("legacyId", legacyDocument.getId().toString(), "dossierAchatId", dossierAchatId.toString())
        );
    }
}
