package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Lecture;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Nature;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Piece;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedPdfWatermarkService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort.GedStoredObject;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** Qui ouvre l'enregistrement d'une réunion une fois dans la GED, sur un vrai PostgreSQL. */
class SodepaGedReunionsBridgeIntegrationTest extends PostgresIntegrationTest {

    @Autowired private GedTypeDocumentRepository types;
    @Autowired private GedChronoCompteurRepository compteurs;
    @Autowired private GedDocumentRepository documents;
    @Autowired private GedDocumentVersionRepository versions;
    @Autowired private GedDocumentLienRepository liens;
    @Autowired private GedDossierRepository dossiers;
    @Autowired private GedAclRepository acces;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private EntityManager em;

    private final GedBinaryStoragePort stockage = mock(GedBinaryStoragePort.class);
    private final GedIdentityPort identite = mock(GedIdentityPort.class);
    private final GedAuditChainService audit = mock(GedAuditChainService.class);
    private final List<Object> evenements = new ArrayList<>();
    private final UUID organisateur = UUID.randomUUID();
    private final UUID invite = UUID.randomUUID();
    private final UUID enregistrement = UUID.randomUUID();
    private SodepaGedReunionsBridge pont;

    @BeforeEach
    void preparer() {
        GedProperties proprietes = new GedProperties();
        new SodepaGedReferentielSeeder(types, dossiers, proprietes).run();
        when(stockage.storeLargeWorkingVersion(any(), any(), any(), anyLong(), any())).thenAnswer(i ->
                new GedStoredObject(i.getArgument(0), i.getArgument(1), "s3v1", "ab".repeat(32), i.getArgument(3), false));
        GedDocumentCoreService noyau = new GedDocumentCoreService(documents, versions, liens, types, dossiers, acces,
                new GedDossierService(dossiers, identite, audit, proprietes), stockage, identite,
                new GedMetadataSchemaValidator(), new GedChronoService(compteurs),
                new GedAclEvaluator(mock(GedDirectoryPort.class)), audit, proprietes, new GedPdfWatermarkService());
        pont = new SodepaGedReunionsBridge(types, documents, versions, liens, acces, new GedChronoService(compteurs),
                audit, stockage, noyau, identite, proprietes, evenements::add, transactions);
    }

    private UUID ranger(Nature nature) {
        UUID document = pont.ranger(new Piece(nature, "Enregistrement — Budget", null, enregistrement,
                UUID.randomUUID(), organisateur, Set.of(invite, organisateur)), new ByteArrayInputStream(new byte[5]), 5);
        em.flush();
        em.clear();
        return document;
    }

    /** Sans aucune permission de la GED : être invité à la réunion suffit. */
    private SodepaGedReunionsBridge comme(UUID compte) {
        when(identite.requireCurrentActor()).thenReturn(
                new GedActor(compte.toString(), "u", "U", "default", Set.of(), Set.of(), Set.of("GEN")));
        return pont;
    }

    @Test
    @DisplayName("l'organisateur et les invités ouvrent la vidéo ; un autre agent, même de l'unité, ne l'ouvre pas")
    void droits() {
        UUID document = ranger(Nature.VIDEO);

        GedDocumentEntity trouve = documents.findById(document).orElseThrow();
        assertThat(trouve.getNiveauConfidentialite()).isEqualTo(ConfidentialityLevel.CONFIDENTIEL);
        assertThat(trouve.getNumeroChrono()).startsWith("ENR/");
        assertThat(acces.findAll()).extracting(a -> a.getPrincipalId() + " " + a.getDroit())
                .containsExactlyInAnyOrder(organisateur + " " + GedAclRight.WRITE, invite + " " + GedAclRight.DOWNLOAD);

        for (UUID compte : List.of(organisateur, invite)) {
            assertThat(comme(compte).ouvrir(document, null)).get().extracting(Lecture::mime).isEqualTo("video/mp4");
        }
        assertThatThrownBy(() -> comme(UUID.randomUUID()).ouvrir(document, null))
                .isInstanceOf(GedAccessDeniedException.class);

        // Retirer le droit dans la GED suffit à fermer l'accès depuis la réunion.
        acces.deleteAll(acces.findAll().stream().filter(a -> a.getPrincipalId().equals(invite.toString())).toList());
        em.flush();
        em.clear();
        assertThatThrownBy(() -> comme(invite).ouvrir(document, null)).isInstanceOf(GedAccessDeniedException.class);
    }

    @Test
    @DisplayName("repris après une coupure, le dépôt rend le même document ; seul le texte est à lire par la GED")
    void reprise() {
        UUID video = ranger(Nature.VIDEO);
        assertThat(ranger(Nature.VIDEO)).isEqualTo(video);
        UUID texte = ranger(Nature.RETRANSCRIPTION);
        assertThat(texte).isNotEqualTo(video);
        verify(stockage, times(2)).storeLargeWorkingVersion(any(), any(), any(), anyLong(), any());
        assertThat(evenements).map(e -> ((GedDocumentIndexEvent) e).runOcr()).containsExactly(false, true);
    }

    @Test
    @DisplayName("un document détruit par la GED ne s'ouvre plus")
    void detruit() {
        UUID document = ranger(Nature.VIDEO);
        GedDocumentEntity trouve = documents.findById(document).orElseThrow();
        trouve.setStatutCycleVie(DocumentLifecycleStatus.DETRUIT);
        documents.saveAndFlush(trouve);
        assertThat(pont.relire(document)).isEmpty();
    }
}
