package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import io.minio.BucketExistsArgs;
import io.minio.DisableObjectLegalHoldArgs;
import io.minio.EnableObjectLegalHoldArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketVersioningArgs;
import io.minio.messages.Retention;
import io.minio.messages.RetentionMode;
import io.minio.messages.VersioningConfiguration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HexFormat;

/**
 * Adaptateur SODEPA de stockage binaire vers MinIO S3 avec versioning objet, Object Lock WORM et Legal Hold.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MinioGedStorageAdapter implements GedBinaryStoragePort {

    private final MinioClient minioClient;
    private final GedProperties gedProperties;

    @Override
    public GedStoredObject storeWorkingVersion(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType
    ) {
        String safeBucket = requireAllowedBucket(bucket);
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        String safeMime = safeContentType(contentType);
        BufferedBinary buffered = readAndHashWithinLimit(content);

        try {
            ensureBucketReady(safeBucket, false);
            ObjectWriteResponse response = minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(safeBucket)
                            .object(safeKey)
                            .stream(new ByteArrayInputStream(buffered.bytes()), buffered.bytes().length, -1)
                            .contentType(safeMime)
                            .build()
            );
            String versionId = response != null ? response.versionId() : null;
            return new GedStoredObject(safeBucket, safeKey, versionId, buffered.sha256Hex(), buffered.bytes().length, false);
        } catch (GedValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[GED-MINIO] Échec écriture version de travail {}/{}: {}", safeBucket, safeKey, ex.getMessage());
            throw new IllegalStateException("Impossible d'enregistrer le fichier dans le stockage objet.", ex);
        }
    }

    @Override
    public GedStoredObject storeLargeWorkingVersion(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType
    ) {
        String safeBucket = requireAllowedBucket(bucket);
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        String safeMime = safeContentType(contentType);
        if (content == null || contentLength <= 0) {
            throw new GedValidationException("Le flux binaire est vide.");
        }
        try {
            ensureBucketReady(safeBucket, false);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            // Le client envoie par morceaux de quelques Mo : l'empreinte se calcule au passage.
            ObjectWriteResponse response = minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(safeBucket)
                            .object(safeKey)
                            .stream(new DigestInputStream(content, md), contentLength, -1)
                            .contentType(safeMime)
                            .build()
            );
            return new GedStoredObject(safeBucket, safeKey, response.versionId(),
                    HexFormat.of().formatHex(md.digest()), contentLength, false);
        } catch (Exception ex) {
            log.error("[GED-MINIO] Échec écriture du fichier volumineux {}/{}: {}", safeBucket, safeKey, ex.getMessage());
            throw new IllegalStateException("Impossible d'enregistrer le fichier dans le stockage objet.", ex);
        }
    }

    @Override
    public GedStoredObject archiveWithWormLock(
            String bucket,
            String objectKey,
            InputStream content,
            long contentLength,
            String contentType,
            LocalDate retainUntilDate
    ) {
        String archivesBucket = gedProperties.getStorage().getBucketArchives();
        String safeBucket = requireAllowedBucket(bucket);
        if (!safeBucket.equals(archivesBucket)) {
            throw new GedValidationException("L'archivage WORM doit cibler le bucket d'archives configuré.");
        }
        if (retainUntilDate == null || !retainUntilDate.isAfter(LocalDate.now())) {
            throw new GedValidationException("La date de rétention WORM (retainUntilDate) doit être strictement future.");
        }
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        String safeMime = safeContentType(contentType);
        BufferedBinary buffered = readAndHashWithinLimit(content);

        RetentionMode mode = gedProperties.getStorage().getWormMode() == GedProperties.WormMode.COMPLIANCE
                ? RetentionMode.COMPLIANCE
                : RetentionMode.GOVERNANCE;
        ZonedDateTime retainUntilUtc = retainUntilDate.plusDays(1).atStartOfDay(ZoneOffset.UTC);

        try {
            ensureBucketReady(safeBucket, true);
            ObjectWriteResponse response = minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(safeBucket)
                            .object(safeKey)
                            .stream(new ByteArrayInputStream(buffered.bytes()), buffered.bytes().length, -1)
                            .contentType(safeMime)
                            .retention(new Retention(mode, retainUntilUtc))
                            .build()
            );
            String versionId = response != null ? response.versionId() : null;
            return new GedStoredObject(safeBucket, safeKey, versionId, buffered.sha256Hex(), buffered.bytes().length, true);
        } catch (GedValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[GED-MINIO] Échec archivage WORM {}/{}: {}", safeBucket, safeKey, ex.getMessage());
            throw new IllegalStateException("Impossible d'archiver le document avec verrou WORM.", ex);
        }
    }

    @Override
    public InputStream openStream(String bucket, String objectKey, String versionId) {
        return open(bucket, objectKey, versionId, null, null);
    }

    @Override
    public InputStream openRange(String bucket, String objectKey, String versionId, long offset, long length) {
        return open(bucket, objectKey, versionId, offset, length);
    }

    private InputStream open(String bucket, String objectKey, String versionId, Long offset, Long length) {
        String safeBucket = requireAllowedBucket(bucket);
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        try {
            GetObjectArgs.Builder builder = GetObjectArgs.builder()
                    .bucket(safeBucket)
                    .object(safeKey);
            if (versionId != null && !versionId.isBlank()) {
                builder.versionId(versionId.trim());
            }
            if (offset != null) {
                builder.offset(offset).length(length);
            }
            return minioClient.getObject(builder.build());
        } catch (Exception ex) {
            log.error("[GED-MINIO] Échec lecture {}/{} (v={}): {}", safeBucket, safeKey, versionId, ex.getMessage());
            throw new IllegalStateException("Impossible de lire le document demandé depuis le stockage objet.", ex);
        }
    }

    @Override
    public void setLegalHold(String bucket, String objectKey, String versionId, boolean enabled) {
        String archivesBucket = gedProperties.getStorage().getBucketArchives();
        String safeBucket = requireAllowedBucket(bucket);
        if (!safeBucket.equals(archivesBucket)) {
            throw new GedValidationException("Le Legal Hold s'applique uniquement aux archives WORM.");
        }
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        try {
            if (enabled) {
                EnableObjectLegalHoldArgs.Builder builder = EnableObjectLegalHoldArgs.builder()
                        .bucket(safeBucket)
                        .object(safeKey);
                if (versionId != null && !versionId.isBlank()) {
                    builder.versionId(versionId.trim());
                }
                minioClient.enableObjectLegalHold(builder.build());
            } else {
                DisableObjectLegalHoldArgs.Builder builder = DisableObjectLegalHoldArgs.builder()
                        .bucket(safeBucket)
                        .object(safeKey);
                if (versionId != null && !versionId.isBlank()) {
                    builder.versionId(versionId.trim());
                }
                minioClient.disableObjectLegalHold(builder.build());
            }
        } catch (Exception ex) {
            log.error("[GED-MINIO] Échec Legal Hold ({}) {}/{}: {}", enabled, safeBucket, safeKey, ex.getMessage());
            throw new IllegalStateException("Impossible de modifier le Legal Hold de l'archive.", ex);
        }
    }

    @Override
    public void deleteObjectIfUnlocked(String bucket, String objectKey, String versionId) {
        String safeBucket = requireAllowedBucket(bucket);
        String safeKey = GedFileSecurityValidator.sanitizeObjectKey(objectKey);
        try {
            // Jamais de bypassGovernanceMode(true) : toute protection WORM ou Legal Hold bloque physiquement la suppression.
            RemoveObjectArgs.Builder builder = RemoveObjectArgs.builder()
                    .bucket(safeBucket)
                    .object(safeKey);
            if (versionId != null && !versionId.isBlank()) {
                builder.versionId(versionId.trim());
            }
            minioClient.removeObject(builder.build());
        } catch (Exception ex) {
            log.warn("[GED-MINIO] Suppression refusée ou impossible {}/{}: {}", safeBucket, safeKey, ex.getMessage());
            throw new IllegalStateException("Suppression impossible dans MinIO (objet peut-être protégé WORM).", ex);
        }
    }

    private void ensureBucketReady(String bucket, boolean objectLock) throws Exception {
        boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            MakeBucketArgs.Builder make = MakeBucketArgs.builder().bucket(bucket);
            if (objectLock) {
                make.objectLock(true);
            }
            minioClient.makeBucket(make.build());
            if (!objectLock) {
                minioClient.setBucketVersioning(SetBucketVersioningArgs.builder()
                        .bucket(bucket)
                        .config(new VersioningConfiguration(VersioningConfiguration.Status.ENABLED, null))
                        .build());
            }
        }
    }

    private String requireAllowedBucket(String bucket) {
        if (bucket == null || bucket.isBlank()) {
            throw new GedValidationException("Le nom du bucket MinIO GED est obligatoire.");
        }
        String trimmed = bucket.trim();
        String travail = gedProperties.getStorage().getBucketTravail();
        String archives = gedProperties.getStorage().getBucketArchives();
        if (!trimmed.equals(travail) && !trimmed.equals(archives)) {
            throw new GedValidationException("Bucket MinIO non autorisé pour le module GED : " + trimmed);
        }
        return trimmed;
    }

    private String safeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return "application/octet-stream";
        }
        String lower = contentType.trim().toLowerCase();
        if (lower.contains("html") || lower.contains("svg") || lower.contains("javascript")) {
            throw new GedValidationException("Type MIME actif interdit : " + contentType);
        }
        return contentType.trim();
    }

    private BufferedBinary readAndHashWithinLimit(InputStream content) {
        if (content == null) {
            throw new GedValidationException("Flux binaire absent.");
        }
        int maxMb = gedProperties.getStorage().getMaxFileSizeMb();
        long maxBytes = Math.max(1L, Math.min(maxMb, 50L)) * 1024L * 1024L;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            long total = 0L;
            int n;
            while ((n = content.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new GedValidationException("Taille du fichier supérieure au plafond configuré (" + maxMb + " Mo).");
                }
                md.update(buf, 0, n);
                out.write(buf, 0, n);
            }
            if (total == 0L) {
                throw new GedValidationException("Le flux binaire est vide.");
            }
            return new BufferedBinary(out.toByteArray(), HexFormat.of().formatHex(md.digest()));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        } catch (IOException ex) {
            throw new GedValidationException("Erreur de lecture du flux binaire.", ex);
        }
    }

    private record BufferedBinary(byte[] bytes, String sha256Hex) {
    }
}
