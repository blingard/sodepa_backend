package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Évaluateur déterministe des droits d'accès GED sur les 5 niveaux de confidentialité.
 * <p>
 * Applique strictement la priorité au refus explicite ({@code deny = true}), ignore
 * les ACL expirées, vérifie l'immutabilité du cycle de vie sur {@link GedAclRight#WRITE}
 * et résout la hiérarchie ascendante via {@link GedDirectoryPort}.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class GedAclEvaluator {

    private final GedDirectoryPort directoryPort;

    public boolean isAllowed(
            GedActor actor,
            GedDocumentEntity document,
            List<GedDossierEntity> ancestorDossiers,
            List<GedAclEntity> acls,
            GedAclRight requestedRight,
            Instant now
    ) {
        if (actor == null || document == null || requestedRight == null) {
            return false;
        }
        Instant checkTime = now != null ? now : Instant.now();

        if (requestedRight == GedAclRight.WRITE && !document.getStatutCycleVie().allowsEditing()) {
            return false;
        }

        List<GedAclEntity> effectiveAcls = collectEffectiveAcls(document, ancestorDossiers, acls, checkTime);

        // 1. Priorité absolue au DENY explicite (y compris DENY READ qui bloque tout accès).
        for (GedAclEntity acl : effectiveAcls) {
            if (!acl.isDeny() || !matchesPrincipal(acl, actor)) {
                continue;
            }
            if (acl.getDroit() == GedAclRight.READ || acl.getDroit() == requestedRight) {
                return false;
            }
        }

        boolean isAuthor = isAuthor(actor, document);
        ConfidentialityLevel level = document.getNiveauConfidentialite();

        // 2. Niveau TRES_CONFIDENTIEL : ACL nominative stricte (USER ou POSTE sur le document ou dossier immédiat), ou auteur en édition.
        if (level == ConfidentialityLevel.TRES_CONFIDENTIEL) {
            UUID immediateFolderId = (ancestorDossiers != null && !ancestorDossiers.isEmpty())
                    ? ancestorDossiers.get(ancestorDossiers.size() - 1).getId()
                    : null;
            if (hasStrictNominalAllow(effectiveAcls, actor, document.getId(), immediateFolderId, requestedRight)) {
                return true;
            }
            if (isAuthor && document.getStatutCycleVie().allowsEditing() && isBasicContentRight(requestedRight)) {
                return true;
            }
            return false;
        }

        // 3. ACL ALLOW explicite (sur document ou dossier hérité).
        if (hasExplicitAllow(effectiveAcls, actor, requestedRight)) {
            return true;
        }

        // 4. Règles intrinsèques des autres niveaux de confidentialité.
        return switch (level) {
            case CONFIDENTIEL -> isAuthor
                    && document.getStatutCycleVie().allowsEditing()
                    && isBasicContentRight(requestedRight);
            case RESTREINT_UNITE -> {
                if (requestedRight == GedAclRight.WRITE) {
                    yield isAuthor && document.getStatutCycleVie().allowsEditing();
                }
                if (requestedRight == GedAclRight.READ
                        || requestedRight == GedAclRight.DOWNLOAD
                        || requestedRight == GedAclRight.COMMENT) {
                    yield isAuthor || actorBelongsToEmittingOrAncestorUnit(actor, document.getUniteEmettriceCode());
                }
                yield false;
            }
            case PUBLIC_INTERNE, PUBLIC_EXTERNE -> {
                if (requestedRight == GedAclRight.READ
                        || requestedRight == GedAclRight.DOWNLOAD
                        || requestedRight == GedAclRight.COMMENT) {
                    yield true;
                }
                if (requestedRight == GedAclRight.WRITE) {
                    yield isAuthor && document.getStatutCycleVie().allowsEditing();
                }
                yield false;
            }
            case TRES_CONFIDENTIEL -> false;
        };
    }

    private List<GedAclEntity> collectEffectiveAcls(
            GedDocumentEntity document,
            List<GedDossierEntity> ancestorDossiers,
            List<GedAclEntity> allAcls,
            Instant now
    ) {
        if (allAcls == null || allAcls.isEmpty()) {
            return List.of();
        }
        Set<UUID> allowedFolderIds = new HashSet<>();
        if (ancestorDossiers != null && !ancestorDossiers.isEmpty()) {
            // Parcours du dossier immédiat vers la racine : s'arrête dès qu'un dossier désactive heriteAcl.
            for (int i = ancestorDossiers.size() - 1; i >= 0; i--) {
                GedDossierEntity folder = ancestorDossiers.get(i);
                allowedFolderIds.add(folder.getId());
                if (!folder.isHeriteAcl()) {
                    break;
                }
            }
        }
        return allAcls.stream()
                .filter(acl -> acl.getExpireLe() == null || acl.getExpireLe().isAfter(now))
                .filter(acl -> (acl.getCibleType() == GedAclTargetType.DOCUMENT && document.getId().equals(acl.getCibleId()))
                        || (acl.getCibleType() == GedAclTargetType.DOSSIER && allowedFolderIds.contains(acl.getCibleId())))
                .toList();
    }

    private boolean hasStrictNominalAllow(
            List<GedAclEntity> effectiveAcls,
            GedActor actor,
            UUID documentId,
            UUID immediateFolderId,
            GedAclRight requestedRight
    ) {
        for (GedAclEntity acl : effectiveAcls) {
            if (acl.isDeny() || !matchesPrincipal(acl, actor)) {
                continue;
            }
            boolean isDocumentScope = acl.getCibleType() == GedAclTargetType.DOCUMENT
                    && documentId.equals(acl.getCibleId());
            boolean isImmediateFolder = acl.getCibleType() == GedAclTargetType.DOSSIER
                    && immediateFolderId != null
                    && immediateFolderId.equals(acl.getCibleId());
            boolean isNominalPrincipal = acl.getPrincipalType() == GedPrincipalType.USER
                    || acl.getPrincipalType() == GedPrincipalType.POSTE;
            if (isNominalPrincipal && (isDocumentScope || isImmediateFolder) && rightGrants(acl.getDroit(), requestedRight)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasExplicitAllow(List<GedAclEntity> effectiveAcls, GedActor actor, GedAclRight requestedRight) {
        for (GedAclEntity acl : effectiveAcls) {
            if (!acl.isDeny() && matchesPrincipal(acl, actor) && rightGrants(acl.getDroit(), requestedRight)) {
                return true;
            }
        }
        return false;
    }

    private boolean rightGrants(GedAclRight granted, GedAclRight requested) {
        if (granted == requested) {
            return true;
        }
        if (granted == GedAclRight.WRITE && isBasicContentRight(requested)) {
            return true;
        }
        return granted == GedAclRight.DOWNLOAD && requested == GedAclRight.READ;
    }

    private boolean isBasicContentRight(GedAclRight right) {
        return right == GedAclRight.READ || right == GedAclRight.DOWNLOAD || right == GedAclRight.COMMENT;
    }

    private boolean matchesPrincipal(GedAclEntity acl, GedActor actor) {
        if (acl.getPrincipalId() == null) {
            return false;
        }
        String pid = acl.getPrincipalId().trim();
        return switch (acl.getPrincipalType()) {
            case USER -> pid.equalsIgnoreCase(actor.userId()) || pid.equalsIgnoreCase(actor.username());
            case ROLE -> actor.permissions().contains(pid);
            case UNIT -> actor.unitCodes().contains(pid);
            case POSTE -> actor.posteCodes().contains(pid);
        };
    }

    private boolean isAuthor(GedActor actor, GedDocumentEntity document) {
        if (document.getAuteurId() == null) {
            return false;
        }
        return document.getAuteurId().equalsIgnoreCase(actor.userId())
                || document.getAuteurId().equalsIgnoreCase(actor.username());
    }

    private boolean actorBelongsToEmittingOrAncestorUnit(GedActor actor, String emittingUnitCode) {
        if (emittingUnitCode == null || emittingUnitCode.isBlank()) {
            return false;
        }
        if (actor.unitCodes().contains(emittingUnitCode)) {
            return true;
        }
        List<String> ancestors = directoryPort.findAncestorUnitCodes(emittingUnitCode);
        if (ancestors == null || ancestors.isEmpty()) {
            return false;
        }
        for (String actorUnit : actor.unitCodes()) {
            if (ancestors.contains(actorUnit)) {
                return true;
            }
        }
        return false;
    }
}
