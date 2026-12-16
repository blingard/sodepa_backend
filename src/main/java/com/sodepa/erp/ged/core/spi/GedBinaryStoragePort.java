package com.sodepa.erp.ged.core.spi;

import java.io.InputStream;
import java.time.LocalDate;

/**
 * Port SPI de stockage binaire objet (MinIO / S3 compatible) incluant versioning et WORM Object Lock.
 */
public interface GedBinaryStoragePort {

    GedStoredObject storeWorkingVersion(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType
    );

    /**
     * Dépose un fichier trop gros pour tenir en mémoire, comme une vidéo. Le plafond des dépôts ordinaires ne
     * s'applique pas : réservé aux fichiers que l'hôte produit lui-même, jamais à un fichier reçu d'un utilisateur.
     */
    default GedStoredObject storeLargeWorkingVersion(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType
    ) {
        throw new UnsupportedOperationException("Dépôt de gros fichiers non pris en charge par ce stockage.");
    }

    GedStoredObject archiveWithWormLock(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType,
            LocalDate retainUntilDate
    );

    InputStream openStream(String bucket, String objectKey, String versionId);

    /** Lit {@code length} octets à partir de {@code offset}, pour avancer dans une vidéo sans la relire en entier. */
    default InputStream openRange(String bucket, String objectKey, String versionId, long offset, long length) {
        throw new UnsupportedOperationException("Lecture partielle non prise en charge par ce stockage.");
    }

    void setLegalHold(String bucket, String objectKey, String versionId, boolean enabled);

    void deleteObjectIfUnlocked(String bucket, String objectKey, String versionId);

    record GedStoredObject(
            String bucket,
            String objectKey,
            String versionId,
            String sha256Hex,
            long sizeBytes,
            boolean wormLocked
    ) {
    }
}
