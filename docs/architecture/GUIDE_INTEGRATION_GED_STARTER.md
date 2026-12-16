# Guide d'Intégration du Starter GED Hexagonal (`ged-spring-boot-starter`)

Ce guide décrit comment extraire et réutiliser le noyau autonome **`com.sodepa.erp.ged.core`** (Lots 0 à 6) dans un autre projet Spring Boot 4 / Java 21 sans aucune dépendance au reste de l'ERP SODEPA.

---

## 1. Architecture hexagonale vérifiée par ArchUnit

Le package racine [`com.sodepa.erp.ged.core`](../../src/main/java/com/sodepa/erp/ged/core) est vérifié à chaque build par [GedArchUnitArchitectureTest.java](../../src/test/java/com/sodepa/erp/ged/GedArchUnitArchitectureTest.java) et [GedCoreHexagonalIsolationTest.java](../../src/test/java/com/sodepa/erp/ged/GedCoreHexagonalIsolationTest.java) :

```
com.sodepa.erp.ged.core
├── domain          ← Modèle pur & énumérations (zéro dépendance JPA / Web / hôte)
├── spi             ← 10 interfaces Ports SPI à implémenter par le projet hôte
├── config          ← GedProperties (@ConfigurationProperties("ged")) & AutoConfiguration
├── application     ← Services métiers (Chrono, ACL, Dossiers, Versions, WOPI, PAdES, OCR, Search, SAE)
├── courrier        ← Module optionnel Service Courrier GEC (@ConditionalOnProperty("ged.courrier.enabled"))
├── infrastructure  ← Entités JPA, Dépôts, adaptateurs Postgres/OpenSearch & Tika/Tesseract
└── presentation    ← Contrôleurs REST (/api/ged/**, /api/public/ged/**, /wopi/files/**)
```

---

## 2. Les 10 Ports SPI à adapter côté projet hôte

Chaque adaptateur réside côté projet hôte (équivalent de [`com.sodepa.erp.ged.adapters.sodepa`](../../src/main/java/com/sodepa/erp/ged/adapters/sodepa)) :

| Port SPI (`ged.core.spi`) | Rôle | Implémentation par défaut / Repli |
| --- | --- | --- |
| `GedIdentityPort` | Fournit `GedActor` (`userId`, `tenantId`, `permissions`, `posteCodes`, `unitCodes`) et `requirePermission(...)` | Requis côté hôte (Keycloak / Spring Security) |
| `GedDirectoryPort` | Résout hiérarchie organisationnelle (`findAncestorUnitCodes`) et postes pour ACL/imputations | Requis côté hôte (ou liste vide) |
| `GedBinaryStoragePort` | Stockage objet S3/MinIO avec WORM (`GOVERNANCE`/`COMPLIANCE`), `Legal Hold` et suppression conditionnelle | Requis côté hôte (`MinioGedStorageAdapter`) |
| `GedDistributedLockPort` | Verrouillage distribué Check-Out / Check-In (Redis) | Auto-configuré NO-OP (`GedCoreAutoConfiguration`) si absent |
| `GedWorkflowPort` | Démarrage et suivi de circuits de validation multi-étapes (`DOCUMENT_GED`) | Auto-configuré fail-closed si absent |
| `GedSignaturePort` | Scellement PAdES-B / PAdES-T (`pdfbox` + PKCS#12/JKS) et vérification d'intégrité | `InternalPadesSignatureAdapter` inclus |
| `GedPdfConversionPort` | Conversion bureautique `.docx`/`.xlsx`/`.pptx` → PDF/A-2b | `CollaboraPdfConversionAdapter` inclus |
| `GedSearchIndexPort` | Indexation plein texte ACL/Public (`OpenSearchGedAdapter` `@Primary`) | `PostgresGedSearchAdapter` inclus (repli automatique) |
| `GedAuditAnalyticsPort` | Événements d'audit, KPIs courrier, snapshots stockage & Maker-Checker SAE | Outbox ClickHouse ou `PostgresGedAuditAnalyticsAdapter` |
| `GedNotificationPort` | Diffusion d'alertes d'imputation, relances SLA et échéances DUA | Journalisation locale ou WebSocket/Mail hôte |

---

## 3. Migrations Liquibase obligatoires

Inclure dans le changelog maître de l'application hôte les 4 fichiers autonomes du noyau :

1. `db/changelog/db-changelog-57.0.yaml` — Socle des 15 tables GED/GEC (`ged_type_document`, `ged_document`, `ged_document_version`, `ged_dossier`, `ged_acl`, `ged_audit_outbox`, etc.) et garde-fous SQL (`chk_ged_doc_public_externe_guard`).
2. `db/changelog/db-changelog-58.0.yaml` — Empreintes et certificats PAdES (`code_verification`, `signataire_nom`, `signe_le`, `signature_certificat_sujet`).
3. `db/changelog/db-changelog-59.0.yaml` — Extraction et statut OCR (`texte_extrait`, `ocr_erreur`, `ocr_traite_le`).
4. `db/changelog/db-changelog-60.0.yaml` — Legal Hold et bordereaux d'élimination SAE Maker-Checker (`chk_ged_elim_maker_checker_diff`).

La parité 1-à-1 JPA ↔ Liquibase est vérifiée automatiquement par [SchemaGedLiquibaseTest.java](../../src/test/java/com/sodepa/erp/ged/SchemaGedLiquibaseTest.java).

---

## 4. Configuration minimale (`application.yml`)

```yaml
ged:
  multi-tenant:
    enabled: false
    default-tenant-id: default
  courrier:
    enabled: false          # Activer true uniquement si le module Service Courrier GEC est souhaité
  public-portal:
    enabled: false          # Fail-closed par défaut : 404 sur /api/public/ged/**
  storage:
    provider: MINIO
    bucket-travail: app-ged-travail
    bucket-archives: app-ged-archives
    worm-mode: GOVERNANCE   # COMPLIANCE en production réglementée
    max-file-size-mb: 20
  editor:
    provider: COLLABORA     # COLLABORA | ONLYOFFICE | NONE
    exclusive-lock: true
    watermark-on-view: true
    wopi-token-secret: ${GED_WOPI_TOKEN_SECRET} # >= 32 octets UTF-8
  search:
    provider: OPENSEARCH    # Bascule automatiquement sur PostgreSQL si URL vide
    ocr-enabled: true
    ocr-languages: fra+eng
    opensearch-url: ${OPENSEARCH_URL:}
    tika-url: ${TIKA_URL:}
  signature:
    provider: INTERNAL_PADES
    public-verify-enabled: false
    keystore-path: ${GED_KEYSTORE_PATH:}
  analytics:
    provider: POSTGRES      # CLICKHOUSE | POSTGRES
  retention:
    dua-check-cron: "0 30 1 * * *"
```

---

## 5. Extraction en module Maven indépendant (`ged-spring-boot-starter`)

1. Copier `com.sodepa.erp.ged.core.**` ainsi que les changelogs `57.0`–`60.0` dans le module Maven du Starter.
2. Enregistrer `com.sodepa.erp.ged.core.config.GedCoreAutoConfiguration` dans `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
3. Déclarer les 4 services SPI obligatoires côté hôte (`GedIdentityPort`, `GedDirectoryPort`, `GedBinaryStoragePort`, `GedAuditAnalyticsPort`).
4. Activer `@EnableScheduling` et ShedLock dans l'application hôte pour exécuter le snapshot quotidien de stockage, l'évaluation DUA SAE (`gedDuaEligibilityDaily`) et le rejeu Outbox.
5. Ajouter l'équivalent de `GedArchUnitArchitectureTest` dans la CI du Starter pour prévenir toute régression de couplage.
