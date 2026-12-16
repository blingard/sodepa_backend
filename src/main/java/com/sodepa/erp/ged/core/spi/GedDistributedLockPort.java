package com.sodepa.erp.ged.core.spi;

import java.time.Duration;
import java.util.UUID;

/**
 * Port SPI de verrouillage distribué rapide pour accélérer les contrôles Check-Out / Check-In.
 * <p>
 * PostgreSQL ({@code ged_verrou}) demeure la source de vérité transactionnelle ; ce port permet
 * au projet hôte de brancher un verrou distribué Redis sans couplage du noyau GED.
 * </p>
 */
public interface GedDistributedLockPort {

    boolean tryAcquire(UUID documentId, String lockToken, Duration ttl);

    boolean refresh(UUID documentId, String lockToken, Duration ttl);

    boolean release(UUID documentId, String lockToken);

    void forceRelease(UUID documentId);
}
