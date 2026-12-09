package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedVerrouRepository;
import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Service de verrouillage exclusif Check-Out / Check-In (un seul rédacteur actif par document)
 * et gestionnaire d'état des verrous MS-WOPI pour Collabora Online.
 */
@Service
@RequiredArgsConstructor
public class GedLockService {

    private final GedVerrouRepository verrouRepository;
    private final GedDocumentRepository documentRepository;
    private final GedDossierService dossierService;
    private final GedAclRepository aclRepository;
    private final GedAclEvaluator aclEvaluator;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedDistributedLockPort distributedLockPort;
    private final GedProperties properties;

    public record LockAcquisitionResult(
            boolean acquired,
            boolean ownedByCurrentUser,
            GedVerrouEntity activeLock
    ) {
    }

    public record WopiLockResult(
            boolean conflict,
            String currentLockToken,
            GedVerrouEntity activeLock
    ) {
    }

    @Transactional
    public Optional<GedVerrouEntity> getActiveLockForActor(UUID documentId, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);
        return findAndPurgeExpiredIfRead(documentId);
    }

    @Transactional
    public LockAcquisitionResult tryAcquireOrRefreshForActor(GedActor actor, GedDocumentEntity doc, String clientIp) {
        Instant now = Instant.now();
        Duration ttl = lockTtl();
        Instant expiresAt = now.plus(ttl);

        GedVerrouEntity existing = verrouRepository.findForUpdate(doc.getId()).orElse(null);
        if (existing != null && isActive(existing, now)) {
            if (existing.getDetenteurId().equals(actor.userId())) {
                existing.setExpireLe(expiresAt);
                GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
                distributedLockPort.refresh(doc.getId(), saved.getLockToken(), ttl);
                return new LockAcquisitionResult(true, true, saved);
            }
            return new LockAcquisitionResult(false, false, existing);
        }

        if (existing != null) {
            distributedLockPort.forceRelease(doc.getId());
        }

        String token = "GED-" + UUID.randomUUID();
        if (!distributedLockPort.tryAcquire(doc.getId(), token, ttl)) {
            GedVerrouEntity concurrent = verrouRepository.findForUpdate(doc.getId()).orElse(null);
            if (concurrent != null && isActive(concurrent, now)) {
                boolean own = concurrent.getDetenteurId().equals(actor.userId());
                return new LockAcquisitionResult(own, own, concurrent);
            }
            return new LockAcquisitionResult(false, false, concurrent);
        }

        GedVerrouEntity entity = existing != null ? existing : new GedVerrouEntity();
        entity.setDocumentId(doc.getId());
        entity.setLockToken(token);
        entity.setDetenteurId(actor.userId());
        entity.setDetenteurNom(resolveActorDisplayName(actor));
        entity.setAcquisLe(now);
        entity.setExpireLe(expiresAt);
        GedVerrouEntity saved = verrouRepository.saveAndFlush(entity);

        return new LockAcquisitionResult(true, true, saved);
    }

    @Transactional
    public GedVerrouEntity checkOut(UUID documentId, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (!doc.getStatutCycleVie().allowsEditing()) {
            throw new GedValidationException("Document non éditable dans l'état : " + doc.getStatutCycleVie());
        }
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "LOCK_CHECKOUT_DENIED", clientIp);

        LockAcquisitionResult res = tryAcquireOrRefreshForActor(actor, doc, clientIp);
        if (!res.acquired()) {
            String holder = res.activeLock() != null ? res.activeLock().getDetenteurNom() : "un autre utilisateur";
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document verrouillé en édition par " + holder + ".");
        }

        GedVerrouEntity lock = res.activeLock();
        auditChainService.record(
                tenantId, doc.getId(), doc.getVersionCouranteId(), "LOCK_ACQUIRED",
                actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of("detenteurNom", lock.getDetenteurNom(), "expireLe", lock.getExpireLe().toString())
        );
        return lock;
    }

    @Transactional
    public GedVerrouEntity heartbeat(UUID documentId, String lockToken, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (!doc.getStatutCycleVie().allowsEditing()) {
            throw new GedValidationException("Document verrouillé en lecture seule : " + doc.getStatutCycleVie());
        }
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "LOCK_HEARTBEAT_DENIED", clientIp);

        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(doc.getId()).orElse(null);
        if (existing == null || !isActive(existing, now)) {
            purgeIfExpired(doc.getId(), existing, now);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Aucun verrou actif à renouveler.");
        }
        if (!existing.getDetenteurId().equals(actor.userId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Verrou détenu par un autre utilisateur : " + existing.getDetenteurNom() + ".");
        }
        if (lockToken != null && !lockToken.isBlank() && !existing.getLockToken().equals(lockToken.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Jeton de verrou incohérent.");
        }

        Duration ttl = lockTtl();
        existing.setExpireLe(now.plus(ttl));
        GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
        distributedLockPort.refresh(doc.getId(), saved.getLockToken(), ttl);
        return saved;
    }

    @Transactional
    public void checkIn(UUID documentId, String lockToken, String commentaire, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "LOCK_CHECKIN_DENIED", clientIp);

        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(doc.getId()).orElse(null);
        if (existing == null) {
            distributedLockPort.forceRelease(doc.getId());
            return;
        }
        if (!isActive(existing, now)) {
            purgeIfExpired(doc.getId(), existing, now);
            return;
        }
        if (!existing.getDetenteurId().equals(actor.userId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Impossible de libérer le verrou détenu par " + existing.getDetenteurNom() + ".");
        }
        if (lockToken != null && !lockToken.isBlank() && !existing.getLockToken().equals(lockToken.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Jeton de verrou invalide pour le Check-In.");
        }

        String releasedToken = existing.getLockToken();
        verrouRepository.delete(existing);
        verrouRepository.flush();
        distributedLockPort.release(doc.getId(), releasedToken);

        auditChainService.record(
                tenantId, doc.getId(), doc.getVersionCouranteId(), "LOCK_RELEASED",
                actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of("commentaire", commentaire == null ? "" : commentaire.trim())
        );
    }

    @Transactional
    public void forceUnlock(UUID documentId, String motif, String clientIp) {
        identityPort.requirePermission("FORCE_UNLOCK_GED");
        GedActor actor = identityPort.requireCurrentActor();
        if (motif == null || motif.trim().length() < 5) {
            throw new GedValidationException("Un motif d'au moins 5 caractères est obligatoire pour forcer la libération.");
        }
        String tenantId = resolveTenant(actor);
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);

        GedVerrouEntity existing = verrouRepository.findForUpdate(doc.getId()).orElse(null);
        String oldHolderId = existing != null ? existing.getDetenteurId() : "";
        String oldHolderName = existing != null ? existing.getDetenteurNom() : "";

        if (existing != null) {
            verrouRepository.delete(existing);
            verrouRepository.flush();
        }
        distributedLockPort.forceRelease(doc.getId());

        auditChainService.record(
                tenantId, doc.getId(), doc.getVersionCouranteId(), "LOCK_FORCE_UNLOCKED",
                actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of(
                        "ancienDetenteurId", oldHolderId,
                        "ancienDetenteurNom", oldHolderName,
                        "motif", motif.trim()
                )
        );
    }

    @Transactional
    public String wopiGetLock(UUID documentId) {
        return findAndPurgeExpiredIfRead(documentId)
                .map(GedVerrouEntity::getLockToken)
                .orElse("");
    }

    @Transactional
    public WopiLockResult wopiLock(
            UUID documentId,
            String requestedLock,
            String oldLockOrNull,
            String actorId,
            String actorName,
            String sessionLockTokenOrNull,
            String clientIp
    ) {
        if (requestedLock == null || requestedLock.isBlank() || requestedLock.length() > 120) {
            throw new GedValidationException("En-tête X-WOPI-Lock invalide ou manquant (1..120 caractères).");
        }
        if (oldLockOrNull != null && !oldLockOrNull.isBlank()) {
            return wopiUnlockAndRelock(documentId, oldLockOrNull, requestedLock, actorId, actorName);
        }

        Instant now = Instant.now();
        Duration ttl = lockTtl();
        Instant expiresAt = now.plus(ttl);

        GedVerrouEntity existing = verrouRepository.findForUpdate(documentId).orElse(null);
        if (existing != null && isActive(existing, now)) {
            if (existing.getLockToken().equals(requestedLock)) {
                existing.setExpireLe(expiresAt);
                GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
                distributedLockPort.refresh(documentId, saved.getLockToken(), ttl);
                return new WopiLockResult(false, saved.getLockToken(), saved);
            }
            // Promotion transparente du verrou de pré-session vers le verrou émis par Collabora pour le même rédacteur.
            if (existing.getDetenteurId().equals(actorId)
                    && sessionLockTokenOrNull != null
                    && !sessionLockTokenOrNull.isBlank()
                    && existing.getLockToken().equals(sessionLockTokenOrNull)) {
                existing.setLockToken(requestedLock);
                existing.setExpireLe(expiresAt);
                GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
                distributedLockPort.forceRelease(documentId);
                distributedLockPort.tryAcquire(documentId, requestedLock, ttl);
                return new WopiLockResult(false, saved.getLockToken(), saved);
            }
            return new WopiLockResult(true, existing.getLockToken(), existing);
        }

        if (existing != null) {
            distributedLockPort.forceRelease(documentId);
        }

        if (!distributedLockPort.tryAcquire(documentId, requestedLock, ttl)) {
            GedVerrouEntity concurrent = verrouRepository.findForUpdate(documentId).orElse(null);
            if (concurrent != null && isActive(concurrent, now)) {
                return new WopiLockResult(!concurrent.getLockToken().equals(requestedLock), concurrent.getLockToken(), concurrent);
            }
            return new WopiLockResult(true, "", null);
        }

        GedVerrouEntity entity = existing != null ? existing : new GedVerrouEntity();
        entity.setDocumentId(documentId);
        entity.setLockToken(requestedLock);
        entity.setDetenteurId(actorId);
        entity.setDetenteurNom(actorName != null && !actorName.isBlank() ? actorName : actorId);
        entity.setAcquisLe(now);
        entity.setExpireLe(expiresAt);
        GedVerrouEntity saved = verrouRepository.saveAndFlush(entity);

        return new WopiLockResult(false, saved.getLockToken(), saved);
    }

    @Transactional
    public WopiLockResult wopiRefreshLock(UUID documentId, String requestedLock) {
        if (requestedLock == null || requestedLock.isBlank() || requestedLock.length() > 120) {
            return new WopiLockResult(true, wopiGetLock(documentId), null);
        }
        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(documentId).orElse(null);
        if (existing == null || !isActive(existing, now)) {
            purgeIfExpired(documentId, existing, now);
            return new WopiLockResult(true, "", null);
        }
        if (!existing.getLockToken().equals(requestedLock)) {
            return new WopiLockResult(true, existing.getLockToken(), existing);
        }
        Duration ttl = lockTtl();
        existing.setExpireLe(now.plus(ttl));
        GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
        distributedLockPort.refresh(documentId, saved.getLockToken(), ttl);
        return new WopiLockResult(false, saved.getLockToken(), saved);
    }

    @Transactional
    public WopiLockResult wopiUnlockAndRelock(
            UUID documentId,
            String oldLock,
            String newLock,
            String actorId,
            String actorName
    ) {
        if (oldLock == null || oldLock.isBlank() || newLock == null || newLock.isBlank() || newLock.length() > 120) {
            return new WopiLockResult(true, wopiGetLock(documentId), null);
        }
        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(documentId).orElse(null);
        if (existing == null || !isActive(existing, now)) {
            purgeIfExpired(documentId, existing, now);
            return new WopiLockResult(true, "", null);
        }
        if (!existing.getLockToken().equals(oldLock)) {
            return new WopiLockResult(true, existing.getLockToken(), existing);
        }
        Duration ttl = lockTtl();
        existing.setLockToken(newLock);
        existing.setDetenteurId(actorId);
        existing.setDetenteurNom(actorName != null && !actorName.isBlank() ? actorName : existing.getDetenteurNom());
        existing.setExpireLe(now.plus(ttl));
        GedVerrouEntity saved = verrouRepository.saveAndFlush(existing);
        distributedLockPort.forceRelease(documentId);
        distributedLockPort.tryAcquire(documentId, newLock, ttl);
        return new WopiLockResult(false, saved.getLockToken(), saved);
    }

    @Transactional
    public WopiLockResult wopiUnlock(UUID documentId, String requestedLock, String actorId, String clientIp) {
        if (requestedLock == null || requestedLock.isBlank()) {
            return new WopiLockResult(true, wopiGetLock(documentId), null);
        }
        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(documentId).orElse(null);
        if (existing == null || !isActive(existing, now)) {
            purgeIfExpired(documentId, existing, now);
            return new WopiLockResult(true, "", null);
        }
        if (!existing.getLockToken().equals(requestedLock)) {
            return new WopiLockResult(true, existing.getLockToken(), existing);
        }

        verrouRepository.delete(existing);
        verrouRepository.flush();
        distributedLockPort.release(documentId, requestedLock);

        documentRepository.findById(documentId).ifPresent(doc -> auditChainService.record(
                doc.getTenantId(), doc.getId(), doc.getVersionCouranteId(), "LOCK_RELEASED_WOPI",
                actorId, actorId, doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of("source", "WOPI_UNLOCK")
        ));
        return new WopiLockResult(false, "", null);
    }

    @Transactional
    public WopiLockResult verifyLockForWopiWrite(
            UUID documentId,
            String headerWopiLock,
            String actorId,
            String sessionLockTokenOrNull,
            long currentFileSizeBytes
    ) {
        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(documentId).orElse(null);
        if (existing != null && !isActive(existing, now)) {
            purgeIfExpired(documentId, existing, now);
            existing = null;
        }

        if (existing != null) {
            boolean matchesHeader = headerWopiLock != null && existing.getLockToken().equals(headerWopiLock);
            boolean matchesSession = existing.getDetenteurId().equals(actorId)
                    && sessionLockTokenOrNull != null
                    && !sessionLockTokenOrNull.isBlank()
                    && existing.getLockToken().equals(sessionLockTokenOrNull);
            if (!matchesHeader && !matchesSession) {
                return new WopiLockResult(true, existing.getLockToken(), existing);
            }
            Duration ttl = lockTtl();
            existing.setExpireLe(now.plus(ttl));
            GedVerrouEntity refreshed = verrouRepository.saveAndFlush(existing);
            distributedLockPort.refresh(documentId, refreshed.getLockToken(), ttl);
            return new WopiLockResult(false, refreshed.getLockToken(), refreshed);
        }

        if (headerWopiLock != null && !headerWopiLock.isBlank()) {
            return new WopiLockResult(true, "", null);
        }

        if (properties.getEditor().isExclusiveLock() && currentFileSizeBytes > 0L) {
            return new WopiLockResult(true, "", null);
        }

        return new WopiLockResult(false, "", null);
    }

    private Optional<GedVerrouEntity> findAndPurgeExpiredIfRead(UUID documentId) {
        Instant now = Instant.now();
        Optional<GedVerrouEntity> opt = verrouRepository.findByDocumentId(documentId);
        if (opt.isPresent() && !isActive(opt.get(), now)) {
            verrouRepository.delete(opt.get());
            verrouRepository.flush();
            distributedLockPort.forceRelease(documentId);
            return Optional.empty();
        }
        return opt;
    }

    private void purgeIfExpired(UUID documentId, GedVerrouEntity existing, Instant now) {
        if (existing != null && !isActive(existing, now)) {
            verrouRepository.delete(existing);
            verrouRepository.flush();
            distributedLockPort.forceRelease(documentId);
        }
    }

    /**
     * Vérifie lors du gel documentaire (soumission en validation) qu'aucun tiers ne détient un verrou
     * actif ; si l'acteur courant le détient lui-même, le verrou est automatiquement libéré.
     */
    @Transactional
    public void ensureUnlockedOrCheckInOwn(GedActor actor, GedDocumentEntity doc, String clientIp) {
        Instant now = Instant.now();
        GedVerrouEntity existing = verrouRepository.findForUpdate(doc.getId()).orElse(null);
        if (existing == null) {
            distributedLockPort.forceRelease(doc.getId());
            return;
        }
        if (!isActive(existing, now)) {
            purgeIfExpired(doc.getId(), existing, now);
            return;
        }
        if (!existing.getDetenteurId().equals(actor.userId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Document actuellement verrouillé en édition par " + existing.getDetenteurNom()
                            + ". Libérez le verrou (Check-In) avant soumission.");
        }
        String releasedToken = existing.getLockToken();
        verrouRepository.delete(existing);
        verrouRepository.flush();
        distributedLockPort.release(doc.getId(), releasedToken);

        auditChainService.record(
                doc.getTenantId(), doc.getId(), doc.getVersionCouranteId(), "LOCK_RELEASED",
                actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of("commentaire", "Libération automatique à la soumission en validation")
        );
    }

    private boolean isActive(GedVerrouEntity lock, Instant now) {
        return lock != null && lock.getExpireLe() != null && lock.getExpireLe().isAfter(now);
    }

    private Duration lockTtl() {
        int mins = Math.max(5, Math.min(properties.getEditor().getLockTtlMinutes(), 120));
        return Duration.ofMinutes(mins);
    }

    private GedDocumentEntity loadDocumentOrThrow(String tenantId, UUID documentId) {
        return documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
    }

    private void requireDocumentAcl(
            GedActor actor,
            GedDocumentEntity doc,
            GedAclRight right,
            String deniedAction,
            String clientIp
    ) {
        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(doc.getTenantId(), doc.getDossier());
        List<GedAclEntity> acls = new ArrayList<>(aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, doc.getId()));
        if (!ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            acls.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }
        if (!aclEvaluator.isAllowed(actor, doc, ancestors, acls, right, Instant.now())) {
            auditChainService.record(
                    doc.getTenantId(), doc.getId(), doc.getVersionCouranteId(), deniedAction,
                    actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, false, clientIp,
                    Map.of("requiredRight", right.name())
            );
            throw new GedAccessDeniedException("Accès refusé sur le document GED (" + right.name() + ").");
        }
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }

    private static String resolveActorDisplayName(GedActor actor) {
        if (actor.displayName() != null && !actor.displayName().isBlank()) {
            return actor.displayName().trim();
        }
        return actor.username() != null ? actor.username() : actor.userId();
    }
}
