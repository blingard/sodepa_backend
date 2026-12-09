package com.sodepa.erp.ged.core.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration externalisée et paramétrable du module GED / GEC / SAE.
 * <p>
 * Tous les réglages critiques adoptent des valeurs par défaut sûres (fail-closed) :
 * portail externe désactivé par défaut, verrouillage exclusif activé, filigrane actif.
 * </p>
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "ged")
public class GedProperties {

    @Valid
    @NotNull
    private MultiTenant multiTenant = new MultiTenant();

    @Valid
    @NotNull
    private Courrier courrier = new Courrier();

    @Valid
    @NotNull
    private PublicPortal publicPortal = new PublicPortal();

    @Valid
    @NotNull
    private Storage storage = new Storage();

    @Valid
    @NotNull
    private Editor editor = new Editor();

    @Valid
    @NotNull
    private Search search = new Search();

    @Valid
    @NotNull
    private Signature signature = new Signature();

    @Valid
    @NotNull
    private Analytics analytics = new Analytics();

    @Valid
    @NotNull
    private Retention retention = new Retention();

    @AssertTrue(message = "ged.storage.bucket-travail et ged.storage.bucket-archives doivent être distincts.")
    public boolean isDistinctStorageBuckets() {
        if (storage.getBucketTravail() == null || storage.getBucketArchives() == null) {
            return true;
        }
        return !storage.getBucketTravail().trim().equalsIgnoreCase(storage.getBucketArchives().trim());
    }

    @AssertTrue(message = "ged.courrier.relance-avant-echeance-jours ne peut dépasser ged.courrier.sla-defaut-jours.")
    public boolean isValidCourrierSlaWindow() {
        return courrier.getRelanceAvantEcheanceJours() <= courrier.getSlaDefautJours();
    }

    @Getter
    @Setter
    public static class MultiTenant {
        private boolean enabled = false;

        @NotBlank
        private String defaultTenantId = "default";
    }

    @Getter
    @Setter
    public static class Courrier {
        private boolean enabled = true;

        @NotBlank
        private String uniteCourrierCode = "SERV_COURRIER";

        @Min(1)
        @Max(365)
        private int slaDefautJours = 5;

        @Min(0)
        @Max(30)
        private int relanceAvantEcheanceJours = 2;

        @NotBlank
        private String slaCheckCron = "0 0/30 * * * *";
    }

    @Getter
    @Setter
    public static class PublicPortal {
        /** Désactivé par défaut (principe fail-closed). */
        private boolean enabled = false;

        @Min(1)
        @Max(600)
        private int rateLimitPerMin = 60;
    }

    @Getter
    @Setter
    public static class Storage {
        @NotNull
        private StorageProvider provider = StorageProvider.MINIO;

        @NotBlank
        private String bucketTravail = "sodepa-ged-travail";

        @NotBlank
        private String bucketArchives = "sodepa-ged-archives";

        @NotNull
        private WormMode wormMode = WormMode.GOVERNANCE;

        @Min(1)
        @Max(50)
        private int maxFileSizeMb = 20;
    }

    @Getter
    @Setter
    public static class Editor {
        @NotNull
        private EditorProvider provider = EditorProvider.COLLABORA;

        @Min(5)
        @Max(120)
        private int lockTtlMinutes = 30;

        /** Verrouillage exclusif Check-Out / Check-In : 1 seul éditeur à la fois. */
        private boolean exclusiveLock = true;

        private boolean watermarkOnView = true;

        private String collaboraPublicUrl = "";

        private String collaboraDiscoveryUrl = "";

        private String wopiBaseUrl = "";

        /** Secret HMAC-SHA256 (>= 32 octets UTF-8). Vide par défaut (fail-closed). */
        private String wopiTokenSecret = "";

        private boolean requireWopiProof = false;
    }

    @Getter
    @Setter
    public static class Search {
        @NotNull
        private SearchProvider provider = SearchProvider.OPENSEARCH;

        private boolean ocrEnabled = true;

        @NotBlank
        private String ocrLanguages = "fra+eng";

        private String opensearchUrl = "";

        @NotBlank
        private String opensearchIndex = "sodepa-ged-documents";

        private String opensearchUsername = "";

        private String opensearchPassword = "";

        private String tikaUrl = "";

        @NotBlank
        private String tesseractCommand = "tesseract";

        @Min(72)
        @Max(600)
        private int ocrDpi = 300;

        @Min(5)
        @Max(300)
        private int ocrTimeoutSeconds = 60;

        @Min(1)
        @Max(200)
        private int maxOcrPages = 50;

        @Min(1000)
        @Max(2000000)
        private int maxExtractedChars = 500000;
    }

    @Getter
    @Setter
    public static class Signature {
        @NotNull
        private SignatureProvider provider = SignatureProvider.INTERNAL_PADES;

        private String verifyBaseUrl = "";

        /** Vérification publique QR Code désactivée par défaut (fail-closed). */
        private boolean publicVerifyEnabled = false;

        /** Chemin keystore X.509 (PKCS#12 / JKS) ; vide par défaut (fail-closed tant que non configuré). */
        private String keystorePath = "";

        private String keystorePassword = "";

        @NotBlank
        private String keystoreType = "PKCS12";

        private String keyAlias = "";

        private String keyPassword = "";

        private String tsaUrl = "";
    }

    @Getter
    @Setter
    public static class Analytics {
        @NotNull
        private AnalyticsProvider provider = AnalyticsProvider.CLICKHOUSE;

        @NotBlank
        private String outboxReplayCron = "0 */1 * * * *";

        @Min(1)
        @Max(500)
        private int outboxBatchSize = 100;

        @Min(1)
        @Max(20)
        private int outboxMaxRetries = 5;

        @NotBlank
        private String storageSnapshotCron = "0 15 2 * * *";
    }

    @Getter
    @Setter
    public static class Retention {
        @NotBlank
        private String duaCheckCron = "0 30 1 * * *";
    }

    public enum StorageProvider {
        MINIO, S3
    }

    public enum WormMode {
        GOVERNANCE, COMPLIANCE
    }

    public enum EditorProvider {
        COLLABORA, ONLYOFFICE, NONE
    }

    public enum SearchProvider {
        OPENSEARCH, MEILISEARCH, POSTGRES
    }

    public enum SignatureProvider {
        INTERNAL_PADES, EXTERNAL_PKI
    }

    public enum AnalyticsProvider {
        CLICKHOUSE, POSTGRES
    }
}
