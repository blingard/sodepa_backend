package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Évaluateur ACL GED : matrice 5 niveaux, hiérarchie, priorité DENY, expiration et immutabilité")
class GedAclEvaluatorSecurityTest {

    private GedDirectoryPort directoryPort;
    private GedAclEvaluator evaluator;

    @BeforeEach
    void setUp() {
        directoryPort = mock(GedDirectoryPort.class);
        when(directoryPort.findAncestorUnitCodes("SERV_COURRIER")).thenReturn(List.of("CA", "DG"));
        evaluator = new GedAclEvaluator(directoryPort);
    }

    private GedActor actor(String userId, String unit, String poste) {
        return new GedActor(
                userId,
                userId,
                userId,
                "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"),
                poste != null ? Set.of(poste) : Set.of(),
                unit != null ? Set.of(unit) : Set.of()
        );
    }

    private GedDocumentEntity doc(ConfidentialityLevel conf, DocumentLifecycleStatus status, String unite, String auteur, GedDossierEntity dossier) {
        return GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono("TEST/2026/0001")
                .titre("Document Test")
                .statutCycleVie(status)
                .niveauConfidentialite(conf)
                .uniteEmettriceCode(unite)
                .auteurId(auteur)
                .dossier(dossier)
                .creeLe(Instant.now())
                .build();
    }

    @Test
    @DisplayName("PUBLIC_INTERNE et PUBLIC_EXTERNE ouvrent READ aux agents authentifiés sauf DENY explicite")
    void publicLevelsAllowReadUnlessDenied() {
        GedActor reader = actor("agent.ranch", "RANCH_DUMBO", "POSTE_AGENT");
        GedDocumentEntity d = doc(ConfidentialityLevel.PUBLIC_INTERNE, DocumentLifecycleStatus.VALIDE_PUBLIE, "DG", "auteur", null);

        assertTrue(evaluator.isAllowed(reader, d, List.of(), List.of(), GedAclRight.READ, Instant.now()));
        assertTrue(evaluator.isAllowed(reader, d, List.of(), List.of(), GedAclRight.DOWNLOAD, Instant.now()));

        // WRITE interdit sur un document publié, même pour l'auteur sans BROUILLON/EN_REVISION
        GedDocumentEntity dPub = doc(ConfidentialityLevel.PUBLIC_EXTERNE, DocumentLifecycleStatus.VALIDE_PUBLIE, "DG", "agent.ranch", null);
        assertFalse(evaluator.isAllowed(reader, dPub, List.of(), List.of(), GedAclRight.WRITE, Instant.now()));

        // DENY READ explicite coupe l'accès même sur PUBLIC_INTERNE
        GedAclEntity deny = GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(GedAclTargetType.DOCUMENT)
                .cibleId(d.getId())
                .principalType(GedPrincipalType.USER)
                .principalId("agent.ranch")
                .droit(GedAclRight.READ)
                .deny(true)
                .creeLe(Instant.now())
                .build();
        assertFalse(evaluator.isAllowed(reader, d, List.of(), List.of(deny), GedAclRight.READ, Instant.now()));
    }

    @Test
    @DisplayName("RESTREINT_UNITE autorise l'unité émettrice et ses ancêtres hiérarchiques, mais refuse les autres unités")
    void restreintUniteRespectsUnitAndAncestors() {
        GedActor collegueCourrier = actor("courrier.1", "SERV_COURRIER", "POSTE_COURRIER");
        GedActor dg = actor("dg.1", "DG", "POSTE_DG");
        GedActor ranch = actor("ranch.1", "RANCH_FARO", "POSTE_CHEF_RANCH");

        GedDocumentEntity d = doc(ConfidentialityLevel.RESTREINT_UNITE, DocumentLifecycleStatus.EN_VALIDATION,
                "SERV_COURRIER", "courrier.2", null);

        assertTrue(evaluator.isAllowed(collegueCourrier, d, List.of(), List.of(), GedAclRight.READ, Instant.now()));
        assertTrue(evaluator.isAllowed(dg, d, List.of(), List.of(), GedAclRight.READ, Instant.now()));
        assertFalse(evaluator.isAllowed(ranch, d, List.of(), List.of(), GedAclRight.READ, Instant.now()));
    }

    @Test
    @DisplayName("CONFIDENTIEL exige ACL explicite, respecte heriteAcl=false et ignore les ACL expirées")
    void confidentielRespectsInheritanceAndExpiration() {
        GedDossierEntity parent = GedDossierEntity.builder()
                .id(UUID.randomUUID()).code("PARENT").heriteAcl(true).build();
        GedDossierEntity enfantNoInherit = GedDossierEntity.builder()
                .id(UUID.randomUUID()).parent(parent).code("ENFANT").heriteAcl(false).build();

        GedDocumentEntity docHeritant = doc(ConfidentialityLevel.CONFIDENTIEL, DocumentLifecycleStatus.VALIDE_PUBLIE, "DAF", "auteur", parent);
        GedDocumentEntity docBloquantHeritage = doc(ConfidentialityLevel.CONFIDENTIEL, DocumentLifecycleStatus.VALIDE_PUBLIE, "DAF", "auteur", enfantNoInherit);

        GedActor lecteur = actor("auditeur.1", "DCAI", "POSTE_AUDITEUR");
        GedAclEntity folderAcl = GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(GedAclTargetType.DOSSIER)
                .cibleId(parent.getId())
                .principalType(GedPrincipalType.UNIT)
                .principalId("DCAI")
                .droit(GedAclRight.READ)
                .deny(false)
                .creeLe(Instant.now())
                .build();

        assertTrue(evaluator.isAllowed(lecteur, docHeritant, List.of(parent), List.of(folderAcl), GedAclRight.READ, Instant.now()));
        assertFalse(evaluator.isAllowed(lecteur, docBloquantHeritage, List.of(parent, enfantNoInherit), List.of(folderAcl), GedAclRight.READ, Instant.now()));

        // ACL expirée -> ignorée
        GedAclEntity expiredAcl = GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(GedAclTargetType.DOCUMENT)
                .cibleId(docHeritant.getId())
                .principalType(GedPrincipalType.USER)
                .principalId("auditeur.1")
                .droit(GedAclRight.READ)
                .deny(false)
                .expireLe(Instant.now().minus(1, ChronoUnit.MINUTES))
                .creeLe(Instant.now())
                .build();
        assertFalse(evaluator.isAllowed(lecteur, docHeritant, List.of(), List.of(expiredAcl), GedAclRight.READ, Instant.now()));
    }

    @Test
    @DisplayName("TRES_CONFIDENTIEL refuse les ACL larges (UNIT/ROLE/dossier ancêtre) et exige une ACL nominative stricte")
    void tresConfidentielRejectsBroadAclsAndRequiresNominalGrant() {
        GedDossierEntity root = GedDossierEntity.builder().id(UUID.randomUUID()).code("ROOT").heriteAcl(true).build();
        GedDossierEntity sub = GedDossierEntity.builder().id(UUID.randomUUID()).parent(root).code("SUB").heriteAcl(true).build();
        GedDocumentEntity d = doc(ConfidentialityLevel.TRES_CONFIDENTIEL, DocumentLifecycleStatus.VALIDE_PUBLIE, "DCAI", "auteur", sub);

        GedActor collegueMemeUnite = actor("agent.dcai", "DCAI", "POSTE_DCAI");

        // Même une ACL UNIT sur le document ou USER sur un dossier grand-parent ne suffit pas
        GedAclEntity unitAclOnDoc = GedAclEntity.builder()
                .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(d.getId())
                .principalType(GedPrincipalType.UNIT).principalId("DCAI").droit(GedAclRight.READ).deny(false).creeLe(Instant.now()).build();
        GedAclEntity distantFolderAcl = GedAclEntity.builder()
                .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOSSIER).cibleId(root.getId())
                .principalType(GedPrincipalType.USER).principalId("agent.dcai").droit(GedAclRight.READ).deny(false).creeLe(Instant.now()).build();

        assertFalse(evaluator.isAllowed(collegueMemeUnite, d, List.of(root, sub), List.of(unitAclOnDoc, distantFolderAcl), GedAclRight.READ, Instant.now()));

        // ACL nominative USER directe sur le document -> autorisée
        GedAclEntity nominalUserAcl = GedAclEntity.builder()
                .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(d.getId())
                .principalType(GedPrincipalType.USER).principalId("agent.dcai").droit(GedAclRight.READ).deny(false).creeLe(Instant.now()).build();
        assertTrue(evaluator.isAllowed(collegueMemeUnite, d, List.of(root, sub), List.of(nominalUserAcl), GedAclRight.READ, Instant.now()));

        // Priorité au DENY même si ALLOW nominatif présent
        GedAclEntity denyOverride = GedAclEntity.builder()
                .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(d.getId())
                .principalType(GedPrincipalType.USER).principalId("agent.dcai").droit(GedAclRight.READ).deny(true).creeLe(Instant.now()).build();
        assertFalse(evaluator.isAllowed(collegueMemeUnite, d, List.of(root, sub), List.of(nominalUserAcl, denyOverride), GedAclRight.READ, Instant.now()));
    }
}
