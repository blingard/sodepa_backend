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

    GedStoredObject archiveWithWormLock(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType,
            LocalDate retainUntilDate
    );

    InputStream openStream(String bucket, String objectKey, String versionId);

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
