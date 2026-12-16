# Architecture, Formation, Comparatif & Plan d'Implémentation — Module GED & Service Courrier SODEPA

> **Document de cadrage technique et fonctionnel**
> **Cible** : ERP SODEPA (Spring Boot 4.1.0 / Java 21 / Angular 21) — Module GED & Service Courrier (`SERV_COURRIER`)
> **Objectif clé** : Bâtir un socle documentaire unifié (GED / GEC / SAE) **hautement paramétrable** et **réutilisable dans d'autres projets** via une architecture hexagonale à Ports SPI.

---

## Synthèse des décisions d'architecture validées

| Axe | Décision retenue |
| :--- | :--- |
| **1. Réutilisabilité & Packaging** | **Module autonome hexagonal avec 8 Ports SPI** dans le backend Spring Boot actuel (`com.sodepa.erp.ged.core` sans aucun couplage aux entités SODEPA), extractible en 1 journée vers un Starter JAR (`ged-spring-boot-starter`). |
| **2. Périmètre GED + Service Courrier** | **Socle unifié** couvrant les pièces justificatives ERP, les actes internes (missives, notes de service, circulaires…) et la **GEC / Service Courrier complet** (`SERV_COURRIER` : Arrivée / Départ / Interne, registres chrono, imputations arborescentes, parapheur, SLA/relances), **activable par feature flag** (`ged.courrier.enabled=true`). |
| **3. Édition (Collabora) & Versionnage (MinIO)** | **Double versionnage majeur/mineur** (`v0.1`, `v0.2` brouillons → `v1.0` figée + PDF/A-2b) + **MinIO Object Versioning & Object Lock WORM**, avec **verrouillage exclusif Check-Out / Check-In** (1 seul utilisateur édite un fichier à la fois dans Collabora). |
| **4. Recherche, OCR & Analytique** | **Moteur plein texte dédié** (OpenSearch ou Meilisearch derrière le SPI `GedSearchIndexPort`) + **Tesseract OCR** bilingue (`fra+eng`) via **RabbitMQ**, couplé à l'entrepôt analytique **ClickHouse** déjà présent (`ClickHouseManager` + Outbox PostgreSQL). |
| **5. Signature & Confidentialité (5 niveaux)** | **Signature cryptographique PAdES** (certificat X.509 interne + cachet visuel + QR Code de vérification) + **5 niveaux de confidentialité** (`PUBLIC_EXTERNE`, `PUBLIC_INTERNE`, `RESTREINT_UNITE`, `CONFIDENTIEL`, `TRES_CONFIDENTIEL`) + **ACL granulaires** + **filigrane dynamique**. |

---

## Partie 1 — Formation au domaine : GED, GEC et SAE

### 1.1 Ne pas confondre GED, GEC et SAE

Dans un système d'information documentaire complet, trois disciplines complémentaires se succèdent au cours de la vie d'un document :

| Discipline | Définition | Exemple concret à la SODEPA |
| :--- | :--- | :--- |
| **GED** (*Gestion Électronique des Documents*) | Créer, classer, versionner, modifier, valider, sécuriser et rechercher les documents vivants de l'entreprise. | Rédaction d'une **Note de service** par la DRH, révision par le SG, publication aux directions ; ou pièces jointes d'un dossier d'achat (`AchatsService`). |
| **GEC** (*Gestion Électronique du Courrier*) | Spécialisation métier de la GED dédiée aux **flux entrants, sortants et internes** : enregistrement chronologique, numérisation, **imputation hiérarchique**, suivi des délais (SLA), réponse liée et bordereau de transmission. | Une **missive ministérielle** (MINEPIA) arrive au `SERV_COURRIER`, reçoit un numéro chrono `CA-2026-00412`, est imputée par le **DG** à la **DAF**, qui la sous-impute au **Chef Service Budget**, puis répond via un courrier Départ `CD-2026-00188`. |
| **SAE** (*Système d'Archivage Électronique*) | Conservation **à valeur probante** sur le long terme (normes NF Z42-013 / ISO 14641, droit comptable **OHADA 10 ans**) : format figé (PDF/A), intégrité immuable (WORM), gestion des durées d'utilité administrative (**DUA**) et élimination contrôlée. | Une facture validée ou un marché signé passe en `ARCHIVE_PROBANT` : gel en **PDF/A-2b**, verrou **WORM** dans MinIO pendant 10 ans, puis **bordereau d'élimination Maker-Checker** à échéance. |

> **Règle d'or de conception** : Un courrier (GEC) **est** un document (GED) enrichi d'attributs postaux et d'imputation. Et une archive (SAE) **est** l'état final immuable de ce même document. On bâtit donc **un seul noyau GED**, complété par une extension GEC débrayable (`ged.courrier.enabled`) et une couche SAE sur MinIO WORM.

---

### 1.2 Les 10 concepts clés à maîtriser

1. **Document logique vs Version physique**
   - Un **Document** (`GED_DOCUMENT`) est l'enveloppe métier stable : référence chrono, titre, dossier, type, métadonnées, confidentialité, statut du cycle de vie.
   - Une **Version** (`GED_DOCUMENT_VERSION`) est un instantané binaire immuable stocké dans MinIO (`s3_object_key`, `s3_version_id`, empreinte `SHA-256`, taille, auteur).
   - **Versioning majeur / mineur** : `v0.1`, `v0.2` = brouillons de travail modifiables ; `v1.0` = version officielle validée et figée ; `v1.1` = révision mineure post-publication ; `v2.0` = nouvelle édition approuvée.

2. **Plan de classement arborescent (`materialized_path`)**
   - Une arborescence de dossiers typés (`GED_DOSSIER`), calquée sur l'organigramme (`/CA/DG/SERV_COURRIER/`), utilisant un chemin matérialisé (`/0001/0004/0012/`) qui permet en une seule requête SQL indexée de retrouver tous les sous-dossiers et de calculer l'héritage des droits (ACL).

3. **Typologie documentaire paramétrable (le cœur de la réutilisabilité)**
   - Au lieu de coder en dur `NoteDeService`, `Missive`, `Contrat`, chaque type est une **configuration stockée en base** (`GED_TYPE_DOCUMENT`) qui définit :
     - son **schéma de métadonnées dynamiques** (**JSON Schema** → formulaire Angular auto-généré + validation backend) ;
     - son **gabarit de numérotation chronologique** (ex. `NS/{ANNEE}/{CODE_UNITE}/{SEQ:04d}` → `NS/2026/DG/0042`) ;
     - ses **modèles bureautiques** (`.docx`, `.odt`, `.xlsx`) avec variables fusionnables (`{{chrono}}`, `{{objet}}`, `{{date}}`, `{{signataire}}`) ;
     - son **circuit de workflow par défaut** (lié au Workflow Universel) ;
     - sa **confidentialité par défaut** (parmi les 5 niveaux), sa **DUA** (ex. 10 ans OHADA) et son **sort final** (`CONSERVATION_DEFINITIVE`, `ELIMINATION`, `TRI`).

4. **Cycle de vie documentaire (*Lifecycle*)**
   - Une machine à états stricte gouverne ce qui est autorisé à chaque étape : en `BROUILLON` on peut éditer dans Collabora ; en `EN_VALIDATION` le document est gelé en lecture seule ; en `A_SIGNER` seul le parapheur peut apposer une signature PAdES ; en `VALIDE_PUBLIE` (si `PUBLIC_EXTERNE`) le document peut être exposé sur le portail public ; en `ARCHIVE_PROBANT` personne (pas même un admin applicatif) ne peut altérer le binaire.

5. **Verrouillage exclusif Check-Out / Check-In**
   - Avant d'éditer un fichier dans Collabora, l'utilisateur acquiert un **verrou exclusif** (`GED_VERROU` + verrou Redis/WOPI) avec un **TTL renouvelable** (ex. 30 min, rafraîchi tant que l'onglet est actif).
   - Tout autre utilisateur ouvrant le document pendant ce temps est automatiquement basculé en **mode lecture seule** avec un bandeau : *« En cours d'édition par Jean M. depuis 10h14 »*.
   - À la fermeture ou au clic sur *Terminer l'édition* (**Check-In**), le verrou est libéré et une version mineure `v0.x` est enregistrée. Un administrateur GED dispose d'un **déverrouillage forcé** audité (en cas de perte réseau ou d'absence prolongée).

6. **Protocole WOPI (*Web Application Open Platform Interface*)**
   - Standard ouvert inventé par Microsoft et adopté par Collabora Online.
   - **Principe clé de sécurité** : Collabora ne connaît **jamais** votre base PostgreSQL ni vos identifiants MinIO. Collabora appelle 4 endpoints REST que votre backend Spring Boot expose (`/wopi/files/{id}`), authentifiés par un **jeton court signé** (`access_token`) lié à `(userId, documentId, permission, lockId)`. Le backend reste l'unique gardien des ACL, des verrous et du versionnage MinIO.

7. **Format PDF/A-2b (ISO 19005-2)**
   - Un fichier `.docx` peut changer de mise en page selon la version de Word ou les polices installées. Un **PDF/A-2b** embarque toutes les polices, profils colorimétriques et métadonnées XMP, interdit JavaScript/macros/liens externes, et garantit une restitution visuelle identique dans 10 ou 30 ans. Collabora (basé sur LibreOffice) sait convertir nativement `.docx`/`.odt`/`.xlsx` en PDF/A-2b côté serveur.

8. **Stockage WORM (*Write Once, Read Many*) avec MinIO Object Lock**
   - Le **Versioning S3** de MinIO conserve chaque ancienne version même en cas d'écrasement ou de suppression logique (*Delete Marker*).
   - L'**Object Lock (WORM)** empêche physiquement la suppression ou la modification d'un objet jusqu'à une date `RetainUntilDate` (ex. `date_validation + 10 ans`), **même par un compte administrateur** en mode `COMPLIANCE` (ou avec privilège spécial en mode `GOVERNANCE`). Un **Legal Hold** permet en plus de suspendre toute destruction en cas de contentieux.

9. **Signature électronique PAdES (vs HMAC en base)**
   - Un HMAC stocké dans une colonne SQL ne prouve rien si le PDF est transmis hors de l'ERP (email, ministère, portail public).
   - Une signature **PAdES** (*PDF Advanced Electronic Signatures*) intègre directement dans le binaire PDF : le **hash cryptographique signé** par clé privée X.509, la chaîne de certificats, l'horodatage, un **cartouche visuel** (nom, fonction, date, tampon) et un **QR Code** pointant vers une page de vérification d'authenticité. Tout destinataire ouvrant le PDF dans Adobe Acrobat voit instantanément si le fichier est authentique et intact.

10. **Imputation arborescente, Parapheur & SLA (spécificités GEC / Service Courrier)**
    - **Imputation** : annotation officielle du DG ou d'un Directeur orientant un courrier vers un ou plusieurs services (*Pour action*, *Pour avis*, *Pour information*, *Pour suivi*) avec une échéance. Une imputation peut être **sous-imputée** en cascade (DG → DAF → Chef Service Budget), créant un arbre de responsabilités traçable.
    - **Parapheur électronique** : vue dédiée aux signataires (DG, SG, Directeurs) regroupant tous les actes `A_SIGNER` sous forme de chemise numérique (document principal + pièces jointes + historique des visas + note de présentation), avec possibilité de **signer en lot** ou de **rejeter avec motif**.

---

## Partie 2 — Diagnostic de l'existant SODEPA

L'analyse du graphe applicatif (`graphify`) et du code source révèle un socle technique déjà très riche sur lequel la nouvelle GED doit s'appuyer plutôt que de réinventer des briques existantes :

| Actif existant | Fichiers analysés | Constat & réutilisation |
| :--- | :--- | :--- |
| **GED v0 actuelle** | [DocumentGedEntity.java](../../src/main/java/com/sodepa/erp/ged/infrastructure/entities/DocumentGedEntity.java), [DocumentGedRepository.java](../../src/main/java/com/sodepa/erp/ged/infrastructure/repo/DocumentGedRepository.java), [GedService.java](../../src/main/java/com/sodepa/erp/ged/application/GedService.java), [GedRestController.java](../../src/main/java/com/sodepa/erp/ged/presentation/rest/GedRestController.java) | Table unique `ged_documents` utilisée principalement par [AchatsService.java](../../src/main/java/com/sodepa/erp/achats/application/AchatsService.java). **Limites** : duplique les métadonnées à chaque version (`document_parent_id`), impose `type_entite` et `entite_id` obligatoires (impossible de gérer une note de service autonome), catégories et statuts en texte libre, signature HMAC en base (non PAdES), ni dossiers, ni ACL, ni édition, ni OCR. **À conserver** : la garde OHADA 10 ans (`date_fin_conservation`) et la migration sans rupture des liens Achats. |
| **Stockage MinIO & Sécurité Upload** | [MinioServiceImpl.java](../../src/main/java/com/sodepa/erp/share/MinioServiceImpl.java), [FileUploadSecurityValidator.java](../../src/main/java/com/sodepa/erp/share/FileUploadSecurityValidator.java), [docker-compose.yml](../../docker-compose.yml) | MinIO `RELEASE.2024-01-18` déjà déployé (`7004:9000` / `7003:9001`). `FileUploadSecurityValidator` applique *magic bytes*, plafond `20 Mo`, SHA-256 en streaming et rejet de contenus actifs (HTML/SVG/exécutables). **À enrichir** : ajouter `.odt`, `.ods`, `.odp`, `.rtf`, `.tiff` dans `ALLOWED_EXTENSIONS`, activer **S3 Object Versioning** sur le bucket de travail et créer un bucket **Object Lock WORM** pour les archives probantes. |
| **ClickHouse, DuckDB & Audit Asynchrone** | [ClickHouseManager.java](../../src/main/java/com/sodepa/erp/audit/infrastructure/repo/ClickHouseManager.java), [AuditRabbitListener.java](../../src/main/java/com/sodepa/erp/audit/infrastructure/listener/AuditRabbitListener.java), [AuditEventListener.java](../../src/main/java/com/sodepa/erp/audit/application/usecase/AuditEventListener.java), [RabbitMqConfig.java](../../src/main/java/com/sodepa/erp/configuration/RabbitMqConfig.java), [WorkflowStateOutboxEntity.java](../../src/main/java/com/sodepa/erp/workflow/infrastructure/entities/WorkflowStateOutboxEntity.java), [TrackingUserActionsFilter.java](../../src/main/java/com/sodepa/erp/configuration/TrackingUserActionsFilter.java), [DuckDbAuditManager.java](../../src/main/java/com/sodepa/erp/audit/infrastructure/repo/DuckDbAuditManager.java) | Entrepôt analytique **ClickHouse `26.7`** déjà opérationnel (`8123` HTTP / `9010:9000`) avec pool HikariCP `sodepa-clickhouse-pool`, **circuit breaker 15 s** (`CIRCUIT_OPEN_COOLDOWN_MS`), écouteurs RabbitMQ `AFTER_COMMIT` + DLQ (`sodepa.audit.dlq`), pattern **Outbox PostgreSQL** (`workflows_states_outbox`) garantissant zéro perte quand ClickHouse est arrêté, et suivi des requêtes HTTP **y compris anonymes** (`ANONYMOUS` dans `TrackingUserActionsFilter`, précieux pour le futur niveau `PUBLIC_EXTERNE`). **À capitaliser** : étendre ce socle avec 3 tables ClickHouse dédiées GED/GEC via le SPI `GedAuditAnalyticsPort`. |
| **Workflow Universel** | [WorkflowService.java](../../src/main/java/com/sodepa/erp/workflow/application/WorkflowService.java), [WorkflowCompletionOrchestrator.java](../../src/main/java/com/sodepa/erp/workflow/application/WorkflowCompletionOrchestrator.java), [PermissionsDeDecision.java](../../src/main/java/com/sodepa/erp/workflow/application/PermissionsDeDecision.java) | Moteur de circuits déjà mature avec Studio visuel Angular et validation par postes/rôles (et tracé automatiquement dans ClickHouse). **À brancher** via `SodepaGedWorkflowAdapter` en déclarant l'objet `DOCUMENT_GED` et ses permissions associées. |
| **Service Courrier SODEPA** | [SodepaScrapedDataSeeder.java](../../src/main/java/com/sodepa/erp/organigramme/infrastructure/adapter/SodepaScrapedDataSeeder.java) | L'unité `SERV_COURRIER` (*Service du Courrier & Liaison*, chemin `/CA/DG/SERV_COURRIER/`, ligne 520) et le poste `POSTE_CHEF_COURRIER` (*Chef Service du Courrier*, ligne 767, qui possède déjà `VIEW_DOCUMENT_GED`) existent dans l'organigramme seedé. |
| **Sécurité & Routes** | [CouvertureDesRoutesTest.java](../../src/test/java/com/sodepa/erp/security/CouvertureDesRoutesTest.java) | Exige **1 permission explicite par route REST**. Toutes les nouvelles routes GED/Courrier devront avoir leur permission dédiée, tandis que les routes publiques (`PUBLIC_EXTERNE`, `/wopi/files/**` authentifié par jeton WOPI) devront être explicitement encadrées et documentées dans les tests de sécurité. |
| **Stack déjà présente** | [pom.xml](../../pom.xml) | Java 21, Spring Boot 4.1.0, PostgreSQL 15, `pdfbox 3.0.8` (PAdES + filigrane), `poi-ooxml 6.0.0` (fusion modèles `.docx`/`.xlsx`), `openpdf 3.0.7` (bordereaux), `pgvector 0.1.6` (V3 sémantique/RAG), `clickhouse-jdbc 0.6.3`, `minio 8.6.0` (attention au conflit `okhttp 4.12` signalé dans `pom.xml` : privilégier Spring `RestClient` plutôt que d'introduire `okhttp 5.x`). |

---

## Partie 3 — Tableau comparatif des éditeurs bureautiques gratuits / Open-Source

| Critère | **Collabora Online (CODE)** *(Recommandé)* | **ONLYOFFICE Docs Community** | **Nextcloud Office** | **CryptPad** | **Éditeurs Web natifs** *(TipTap / CKEditor / Quill)* |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Licence** | **MPL 2.0** (permissive, intégration ERP propre) | **AGPLv3** (contaminante si modifié) | MPL 2.0 (Collabora) + AGPLv3 (Nextcloud) | AGPLv3 | MIT (TipTap/Quill) ou GPLv2+/Commercial (CKEditor) |
| **Coût & limites version gratuite** | **100 % gratuit**, aucune limite dure de connexions simultanées (bandeau discret au-delà de 20 sessions) | Gratuit mais **plafonné à 20 connexions simultanées** en Community Edition (payant au-delà) | Gratuit, mais impose d'héberger toute la stack Nextcloud en plus de l'ERP | Gratuit, pensé comme SaaS autonome chiffré E2E | Gratuit (plugins avancés Track Changes / DOCX payants) |
| **Protocole d'intégration** | **WOPI natif** (standard propre, REST + jeton court, 4 endpoints) | API JS propriétaire (+ WOPI limité en Community) | Embarqué dans Nextcloud (lourd à intégrer dans un ERP Angular) | Pas d'API WOPI pour GED métier | Composant Angular direct (HTML/JSON) |
| **Formats supportés** | `.docx`, `.xlsx`, `.pptx`, `.odt`, `.ods`, `.odp`, `.rtf`, `.csv`, aperçu PDF | `.docx`, `.xlsx`, `.pptx`, `.odt`, `.pdf` (excellente fidélité OOXML) | Identique à Collabora | `.docx`/`.xlsx` via OnlyOffice embarqué | HTML/Markdown uniquement (perte de mise en page Word/Excel) |
| **Verrouillage exclusif (1 éditeur)** | **Natif via WOPI** (`LOCK` / `REFRESH_LOCK` / `UNLOCK`, `UserCanWrite=false` pour les autres) | Possible via logique applicative (`mode: view` vs `edit`) | Géré par Nextcloud, difficile à coupler au workflow ERP | Non adapté (temps réel collaboratif uniquement) | Facile à gérer côté ERP |
| **Sécurité & Filigrane** | **Excellent** : rendu côté serveur (tuiles/canvas), **le fichier source ne quitte jamais le serveur** ; **filigrane visuel natif** (`WatermarkText`) | Rendu côté navigateur (le document transite vers le client) ; filigrane limité en Community | Bon mais double gestion d'identités (Keycloak + Nextcloud) | Chiffrement E2E = **impossible d'indexer (OCR/OpenSearch) ou signer (PAdES) côté serveur** | HTML exposé dans le DOM |
| **Conversion PDF/A-2b** | **Native** via endpoint `/cool/convert-to/pdf` (moteur LibreOffice avec option PDF/A-2b) | Conversion PDF standard (PDF/A plus limité selon version) | Via Collabora interne | Non | Exige HTML→PDF externe (mise en page fragile) |
| **Empreinte serveur (Docker)** | Moyenne (~1 à 2 Go RAM pour 20–30 utilisateurs actifs) | Moyenne à élevée (~2 à 4 Go RAM) | Lourde (PHP + DB + Nextcloud + Collabora) | Moyenne | Très légère (navigateur uniquement) |
| **Verdict SODEPA** | **Gagnant incontesté** : WOPI standard, verrouillage exclusif natif, filigrane serveur, PDF/A-2b gratuit, licence MPL 2.0 | **Meilleur plan B** (UI proche de MS Word) si la limite de 20 sessions simultanées est acceptable | Redondant avec l'ERP et MinIO existants | Incompatible GED/GEC/SAE d'entreprise | Utile uniquement pour commentaires courts / notes d'imputation |

> **Conception anti-verrouillage éditeur** : Collabora est encapsulé côté frontend/backend derrière une abstraction claire. Si un autre projet réutilisant le module préfère ONLYOFFICE, il suffit d'implémenter l'adaptateur correspondant et de basculer `ged.editor.provider=onlyoffice` sans toucher au domaine.

---

## Partie 4 — Architecture Cible Hexagonale, Paramétrable & Réutilisable

### 4.1 Vue d'ensemble de l'architecture

```mermaid
flowchart TB
    subgraph Client["Frontend Angular et Portail Public"]
        UI_GED["Explorateur GED et Recherche"]
        UI_GEC["Bannettes Service Courrier (GEC)"]
        UI_PARAPHEUR["Parapheur Electronique"]
        UI_COLLABORA["Iframe Collabora Online (WOPI)"]
        UI_PUBLIC["Portail Public et Verif QR (PUBLIC_EXTERNE)"]
    end

    subgraph Core["Module Autonome GED - ged.core (Zero dependance SODEPA)"]
        API_REST["REST API GED / Admin Types / ACL"]
        API_GEC["REST API Courrier (ged.courrier.enabled)"]
        API_PUB["REST API Publique (/api/public/ged)"]
        API_WOPI["WOPI Host Controller (Lock / Get / Put)"]
        DOMAINE["Services Domaine : Documents, Versions, Cycle de vie, Chrono, Verrous, ACL, Courrier, SAE"]
        SPI["8 Ports SPI (Interfaces Java pures)"]
    end

    subgraph Adapters["Adaptateurs Projet Hote (ged.adapters.sodepa)"]
        AD_ID["SodepaGedIdentityAdapter (Keycloak / IAM)"]
        AD_DIR["SodepaGedDirectoryAdapter (Organigramme / SERV_COURRIER)"]
        AD_WF["SodepaGedWorkflowAdapter (Workflow Universel)"]
        AD_NOTIF["SodepaGedNotificationAdapter (Notifs In-App / Email)"]
        AD_STORE["MinioGedStorageAdapter (Versioning + WORM)"]
        AD_SEARCH["OpenSearchGedAdapter (Full-text + ACL)"]
        AD_SIGN["PadesGedSignatureAdapter (PDFBox + X.509 + QR)"]
        AD_CH["ClickHouseGedAnalyticsAdapter (Audit OLAP + KPI + Outbox)"]
    end

    subgraph Infra["Infrastructure et Services"]
        PG[("PostgreSQL (Metadonnees, ACL, Audit chaine, Outbox)")]
        MINIO[("MinIO S3 (Bucket Travail + Bucket Archives WORM)")]
        COLLABORA["Collabora Online CODE (Docker / WOPI + PDF/A-2b)"]
        REDIS[("Redis (Verrous WOPI TTL + Rate Limit + Cache ACL)")]
        RMQ["RabbitMQ (File OCR + Indexation + Audit OLAP)"]
        WORKER["Worker OCR et Indexation (Tesseract + Tika)"]
        OS[("OpenSearch (Index plein texte + ACL + Public)")]
        CH[("ClickHouse OLAP (Audit GED, KPIs Courrier, Volumetrie)")]
    end

    UI_GED --> API_REST
    UI_GEC --> API_GEC
    UI_PARAPHEUR --> API_REST
    UI_PUBLIC --> API_PUB
    UI_COLLABORA <--> COLLABORA
    COLLABORA <--> API_WOPI

    API_REST --> DOMAINE
    API_GEC --> DOMAINE
    API_PUB --> DOMAINE
    API_WOPI --> DOMAINE
    DOMAINE --> SPI
    DOMAINE --> PG
    DOMAINE --> REDIS

    SPI --> AD_ID
    SPI --> AD_DIR
    SPI --> AD_WF
    SPI --> AD_NOTIF
    SPI --> AD_STORE
    SPI --> AD_SEARCH
    SPI --> AD_SIGN
    SPI --> AD_CH

    AD_STORE --> MINIO
    AD_SEARCH --> OS
    AD_CH --> RMQ
    DOMAINE --> RMQ
    RMQ --> WORKER
    RMQ --> CH
    AD_CH --> CH
    WORKER --> MINIO
    WORKER --> OS
    DOMAINE --> COLLABORA
```

---

### 4.2 Découpage modulaire & les 8 Ports SPI (clé de la réutilisabilité)

Pour garantir une extraction en 1 journée vers un Starter réutilisable (`ged-spring-boot-starter`), on applique une **Architecture Hexagonale stricte**, vérifiée automatiquement à chaque build par des tests **ArchUnit** :

```text
com.sodepa.erp.ged
├── core/                         <-- 100 % INDÉPENDANT DE SODEPA (zéro import com.sodepa.erp.*)
│   ├── domain/                   <-- Entités, value objects, machine à états, 5 niveaux confidentialité
│   ├── application/              <-- Cas d'usage (Document, Version, Verrou, ACL, Chrono, SAE, WOPI, Public)
│   ├── courrier/                 <-- Extension GEC (@ConditionalOnProperty("ged.courrier.enabled"))
│   ├── spi/                      <-- Les 8 interfaces Ports SPI
│   ├── infrastructure/           <-- JPA, Liquibase, MinIO S3, WOPI, PAdES, OpenSearch, RabbitMQ, ClickHouse SPI
│   └── presentation/             <-- Contrôleurs REST privés, publics et WOPI
└── adapters/
    └── sodepa/                   <-- SEULE couche connaissant SODEPA (IAM, Organigramme, Workflow, ClickHouse, Achats)
```

#### Les 8 Ports SPI à implémenter par tout projet hôte

| Port SPI | Rôle fonctionnel | Implémentation SODEPA | Implémentation par défaut (Starter) |
| :--- | :--- | :--- | :--- |
| **`GedIdentityPort`** | Résoudre l'utilisateur courant (ou accès anonyme `PUBLIC_EXTERNE`), ses rôles, groupes et `tenantId`. | Adaptateur sur Keycloak / `UserData` / `iam`. | `SpringSecurityGedIdentityAdapter` |
| **`GedDirectoryPort`** | Résoudre l'arborescence organisationnelle (unités, postes, hiérarchie, `SERV_COURRIER`) pour les ACL unité et les imputations. | Adaptateur sur `organigramme` (`UniteOrganisationnelle`, `Poste`). | Annuaire plat configurable en base |
| **`GedWorkflowPort`** | Démarrer un circuit de validation, recevoir les décisions d'approbation/rejet/signature et lister les tâches en attente. | Adaptateur sur `WorkflowService`, `PermissionsDeDecision` et `WorkflowCompletionOrchestrator`. | Circuit intégré à 2 étapes (Validation / Signature) |
| **`GedBinaryStoragePort`** | Stocker/lire les versions binaires, récupérer le `s3VersionId`, appliquer le verrou **WORM Object Lock** et les `LegalHold`. | `MinioGedStorageAdapter` (réutilise `FileUploadSecurityValidator` + SDK MinIO). | Compatible tout S3 (MinIO, AWS S3, Ceph, Scaleway) |
| **`GedSearchIndexPort`** | Indexer texte OCR + métadonnées + ACL + flag `public_externe`, rechercher plein texte avec facettes et highlighting. | `OpenSearchGedAdapter` (interchangeable par `MeilisearchGedAdapter`). | `PostgresFtsGedSearchAdapter` (fallback léger sans serveur tiers) |
| **`GedNotificationPort`** | Envoyer alertes d'imputation, relances SLA, demande de signature, fin de verrou. | Adaptateur sur les notifications in-app / email existantes. | Log / Email SMTP basique |
| **`GedSignaturePort`** | Sceller un PDF/A en PAdES (X.509 + cachet visuel + QR Code) et vérifier l'authenticité d'un PDF signé. | `InternalPadesGedSignatureAdapter` (PDFBox + Keystore PKCS#12 / Vault). | Extensible vers PKI qualifiée (ANTIC Cameroun / eIDAS / HSM) |
| **`GedAuditAnalyticsPort`** | Publier les événements analytiques GED/GEC (consultations, téléchargements, accès refusés, KPIs SLA, snapshots volumétrie) et requêter les tableaux de bord OLAP. | **`ClickHouseGedAnalyticsAdapter`** (réutilise `ClickHouseManager`, RabbitMQ `AFTER_COMMIT`, circuit breaker 15 s et Outbox PostgreSQL). | **`PostgresGedAuditAnalyticsAdapter`** (repli 100 % PostgreSQL si le projet hôte n'utilise pas ClickHouse) |

#### Paramétrage déclaratif (`application.yml`)

```yaml
ged:
  multi-tenant:
    enabled: false                    # true pour un déploiement SaaS multi-sociétés
  courrier:
    enabled: true                     # ACTIVE/DÉSACTIVE toute l'extension Service Courrier (GEC)
    unite-courrier-code: SERV_COURRIER
    sla-defaut-jours: 5
    relance-avant-echeance-jours: 2
  public-portal:
    enabled: true                     # ACTIVE/DÉSACTIVE l'exposition externe des documents PUBLIC_EXTERNE validés
    rate-limit-per-min: 60            # Protection anti-scraping par IP sur /api/public/ged/**
  storage:
    provider: minio
    bucket-travail: sodepa-ged-travail       # S3 Versioning ON
    bucket-archives: sodepa-ged-archives     # S3 Versioning ON + Object Lock WORM ON
    worm-mode: GOVERNANCE                    # GOVERNANCE (admin spécial) ou COMPLIANCE (strict)
    max-file-size-mb: 50
  editor:
    provider: collabora                      # collabora | onlyoffice | none
    lock-ttl-minutes: 30
    exclusive-lock: true                     # 1 seul éditeur à la fois (Check-Out / Check-In)
    watermark-on-view: true
  search:
    provider: opensearch                     # opensearch | meilisearch | postgres
    ocr-enabled: true
    ocr-languages: "fra+eng"                 # Bilinguisme Cameroun (Français + Anglais)
  signature:
    provider: internal-pades                 # internal-pades | external-pki
    verify-base-url: "https://erp.sodepa.cm/verify"
  analytics:
    provider: clickhouse                     # clickhouse | postgres
    outbox-replay-cron: "0 */1 * * * *"      # Rejeu automatique vers ClickHouse en cas de coupure
```

---

### 4.3 Les 5 niveaux de confidentialité et matrice de sécurité

| Niveau | Code | Qui peut voir / télécharger ? | Règles & garde-fous obligatoires |
| :--- | :--- | :--- | :--- |
| **Niveau 0** | **`PUBLIC_EXTERNE`** | **Tout public (y compris anonyme sans compte Keycloak)** + tous agents internes. | **Garde-fous stricts** : (1) Jamais exposé tant que `statut_cycle_vie` n'est pas `VALIDE_PUBLIE` ou `ARCHIVE_PROBANT` ; (2) Seule la version officielle **PDF/A-2b** est servie sur `/api/public/ged/documents/{publicSlug}` (jamais les `.docx` source, `v0.x`, notes internes ni imputations) ; (3) Le passage à `PUBLIC_EXTERNE` exige une validation par workflow ; (4) Pas de filigrane nominatif (remplacé par QR Code d'authenticité) + **rate limiting** + traçabilité ClickHouse (`ANONYMOUS`). |
| **Niveau 1** | **`PUBLIC_INTERNE`** | Tous les utilisateurs internes authentifiés SODEPA. | Visible sur l'intranet GED, masqué du portail externe. |
| **Niveau 2** | **`RESTREINT_UNITE`** | Unité propriétaire + hiérarchie supérieure (`materialized_path`) + ACL explicites. | Filigrane optionnel en consultation ; masqué aux autres directions sans habilitation. |
| **Niveau 3** | **`CONFIDENTIEL`** | Uniquement les utilisateurs/rôles titulaires d'une **ACL explicite**. | **Filigrane dynamique obligatoire** sur Collabora et sur tout téléchargement PDF ; alerte en cas d'accès refusé. |
| **Niveau 4** | **`TRES_CONFIDENTIEL`** | Uniquement ACL **nominatives** explicites (`DENY` prioritaire). | **Invisibilité totale** dans les listes et résultats OpenSearch pour les non-autorisés ; **filigrane dynamique obligatoire** ; **audit de chaque lecture** enregistré à la fois dans PostgreSQL et dans ClickHouse (détection d'anomalies). |

---

### 4.4 Modèle de données cible (Noyau GED + Extension Courrier)

```mermaid
erDiagram
    GED_TYPE_DOCUMENT {
        uuid id PK
        varchar code UK
        varchar libelle
        varchar famille
        varchar pattern_chrono
        jsonb metadata_schema
        uuid workflow_def_id
        varchar confidentialite_defaut
        int dua_annees
        varchar sort_final
        boolean signature_requise
        boolean pdfa_obligatoire
        varchar modele_s3_key
        boolean actif
    }

    GED_DOSSIER {
        uuid id PK
        uuid parent_id FK
        varchar code
        varchar nom
        varchar materialized_path
        varchar unite_proprietaire_code
        varchar confidentialite_defaut
        boolean herite_acl
    }

    GED_DOCUMENT {
        uuid id PK
        varchar tenant_id
        varchar numero_chrono UK
        varchar public_slug UK
        varchar titre
        text description
        uuid type_document_id FK
        uuid dossier_id FK
        varchar statut_cycle_vie
        varchar niveau_confidentialite
        jsonb metadonnees
        uuid version_courante_id
        uuid workflow_instance_id
        varchar unite_emettrice_code
        varchar auteur_id
        timestamp publie_externe_le
        date date_fin_dua
        boolean legal_hold
        timestamp cree_le
    }

    GED_DOCUMENT_VERSION {
        uuid id PK
        uuid document_id FK
        int numero_majeur
        int numero_mineur
        varchar numero_affiche
        varchar bucket_s3
        varchar s3_object_key
        varchar s3_version_id
        varchar nom_fichier
        varchar mime_type
        bigint taille_octets
        varchar sha256_hash
        boolean est_pdfa
        boolean est_signe_pades
        boolean est_worm_verrouille
        varchar statut_ocr
        text texte_extrait_ref
        varchar auteur_id
        varchar commentaire_version
        timestamp cree_le
    }

    GED_DOCUMENT_LIEN {
        uuid id PK
        uuid document_id FK
        varchar type_cible
        varchar cible_id
        varchar role_lien
    }

    GED_ACL {
        uuid id PK
        varchar cible_type
        uuid cible_id
        varchar principal_type
        varchar principal_id
        varchar droit
        boolean deny
        timestamp expire_le
    }

    GED_VERROU {
        uuid document_id PK
        varchar lock_token UK
        varchar detenteur_id
        varchar detenteur_nom
        timestamp acquis_le
        timestamp expire_le
    }

    GED_AUDIT_EVENEMENT {
        uuid id PK
        uuid document_id FK
        varchar action
        varchar acteur_id
        varchar adresse_ip
        jsonb details
        varchar hash_chainage
        timestamp horodatage
    }

    GED_AUDIT_OUTBOX {
        uuid id PK
        varchar event_type
        jsonb payload
        boolean synced
        int retry_count
        text last_error
        timestamp created_at
        timestamp synced_at
    }

    GEC_CORRESPONDANT {
        uuid id PK
        varchar type_correspondant
        varchar raison_sociale
        varchar contact_nom
        varchar email
        varchar telephone
        varchar adresse
    }

    GEC_COURRIER {
        uuid id PK
        uuid document_id FK
        varchar sens
        varchar numero_registre UK
        varchar canal
        varchar priorite
        uuid correspondant_id FK
        varchar reference_externe
        date date_courrier
        date date_reception_envoi
        date date_echeance_sla
        varchar statut_traitement
        uuid courrier_lie_id FK
    }

    GEC_IMPUTATION {
        uuid id PK
        uuid courrier_id FK
        uuid parent_imputation_id FK
        varchar emetteur_id
        varchar unite_destinataire_code
        varchar poste_destinataire_code
        varchar type_action
        text instruction
        date date_echeance
        varchar statut
        timestamp traitee_le
    }

    GEC_BORDEREAU {
        uuid id PK
        varchar numero_bordereau UK
        varchar type_bordereau
        varchar unite_destinataire_code
        uuid document_pdf_id FK
        varchar statut_remise
        timestamp genere_le
    }

    GED_TYPE_DOCUMENT ||--o{ GED_DOCUMENT : "configure"
    GED_DOSSIER ||--o{ GED_DOSSIER : "contient"
    GED_DOSSIER ||--o{ GED_DOCUMENT : "classe"
    GED_DOCUMENT ||--o{ GED_DOCUMENT_VERSION : "historise"
    GED_DOCUMENT ||--o{ GED_DOCUMENT_LIEN : "relie"
    GED_DOCUMENT ||--o{ GED_VERROU : "verrouille"
    GED_DOCUMENT ||--o{ GED_AUDIT_EVENEMENT : "trace"
    GED_DOCUMENT ||--o| GEC_COURRIER : "specialise"
    GEC_CORRESPONDANT ||--o{ GEC_COURRIER : "expedie_ou_recoit"
    GEC_COURRIER ||--o{ GEC_IMPUTATION : "impute"
    GEC_IMPUTATION ||--o{ GEC_IMPUTATION : "sous_impute"
```

> **Points clés du schéma** :
> - `GED_DOCUMENT_LIEN` remplace le couplage rigide `type_entite + entite_id` : un document peut être **autonome** (0 lien : note de service, communiqué public), lié à **un dossier d'achat** (`ACHAT_DEMANDE`), ou lié à **un autre document** (`REPONSE_A`, `ANNEXE_DE`, `REMPLACE`).
> - `GED_DOCUMENT.public_slug` & `publie_externe_le` assurent l'exposition maîtrisée des documents `PUBLIC_EXTERNE` validés sans exposer d'UUID interne prévisible si souhaité, uniquement après passage à `VALIDE_PUBLIE` ou `ARCHIVE_PROBANT`.
> - `GED_AUDIT_EVENEMENT` utilise un **chaînage cryptographique** (`hash_chainage = SHA256(prev_hash + payload)`) dans PostgreSQL pour l'audit probant, tandis que `GED_AUDIT_OUTBOX` sécurise la réplication asynchrone vers **ClickHouse** en cas d'indisponibilité temporaire.

---

### 4.5 Machine à états du cycle de vie documentaire

```mermaid
stateDiagram-v2
    [*] --> BROUILLON : Creation / Depot / Modele
    BROUILLON --> EN_VALIDATION : Soumission au circuit Workflow
    EN_VALIDATION --> EN_REVISION : Rejet / Demande de correction
    EN_REVISION --> EN_VALIDATION : Nouvelle soumission v0.x
    EN_VALIDATION --> A_SIGNER : Visas approuves si signature requise
    EN_VALIDATION --> VALIDE_PUBLIE : Approuve sans signature v1.0 et PDF/A
    A_SIGNER --> EN_REVISION : Refus de signature au parapheur
    A_SIGNER --> VALIDE_PUBLIE : Signe PAdES et QR Code v1.0
    VALIDE_PUBLIE --> EN_REVISION : Ouverture nouvelle edition v1.1 ou v2.0
    VALIDE_PUBLIE --> ARCHIVE_PROBANT : Versement SAE WORM MinIO et DUA
    VALIDE_PUBLIE --> OBSOLETE : Remplace par nouvelle version
    ARCHIVE_PROBANT --> ELIMINABLE : Echeance DUA atteinte sans Legal Hold
    ELIMINABLE --> DETRUIT : Bordereau elimination Maker-Checker
    ELIMINABLE --> ARCHIVE_PROBANT : Conservation definitive ou Prolongation
    OBSOLETE --> ARCHIVE_PROBANT : Archivage historique
```

---

### 4.6 Stratégie de double versionnage & WORM dans MinIO

Nous utilisons **deux buckets MinIO distincts** aux politiques complémentaires :

| Bucket | Usage | Configuration MinIO | Convention de clé objet (`s3_object_key`) |
| :--- | :--- | :--- | :--- |
| **`sodepa-ged-travail`** | Brouillons (`v0.1`, `v0.2`…), fichiers source `.docx`/`.xlsx`/`.odt`, scans bruts | **S3 Object Versioning : ON** (protection contre l'écrasement accidentel + rétention des versions techniques) | `{tenant}/{annee}/{typeCode}/{docId}/v{maj}.{min}_{uuid}.{ext}` |
| **`sodepa-ged-archives`** | Versions officielles gelées (`v1.0`, `v2.0`), **PDF/A-2b signés PAdES**, bordereaux d'élimination | **S3 Object Versioning : ON** + **Object Lock WORM : ON** (`RetainUntilDate = date_fin_dua`, `LegalHold` activable) | `{tenant}/archives/{annee}/{typeCode}/{docId}/v{maj}.0_pdfa_signed.pdf` |

**Cycle d'une version de bout en bout** :
1. **Édition dans Collabora** : chaque sauvegarde explicite ou fermeture de session crée une version mineure (`v0.1` → `v0.2` → `v0.3`) dans `sodepa-ged-travail` avec calcul SHA-256 et enregistrement du `s3_version_id` retourné par MinIO. *(Pour éviter l'explosion de versions sur les auto-saves toutes les 30 s, les auto-saves de Collabora écrasent un brouillon technique transitoire et la vraie `v0.x` est figée sur sauvegarde manuelle ou Check-In.)*
2. **Validation / Signature** : le backend demande à Collabora la conversion en **PDF/A-2b**, appose la **signature PAdES + QR Code**, publie la version majeure **`v1.0`** dans `sodepa-ged-archives` avec `RetainUntilDate = now + DUA`, et verrouille le binaire en WORM. Si le document est `PUBLIC_EXTERNE`, seule cette version PDF/A-2b devient accessible sur le portail public.

---

### 4.7 Flux Collabora / WOPI avec verrouillage exclusif (Check-Out / Check-In)

```mermaid
sequenceDiagram
    actor Redacteur as "Redacteur (Angular)"
    actor Autre as "Autre utilisateur (Angular)"
    participant Backend as "ERP Spring Boot (WOPI Host)"
    participant Redis as "Redis / PG (Verrous)"
    participant Collabora as "Collabora Online (CODE)"
    participant MinIO as "MinIO S3"

    Redacteur->>Backend: "POST /api/ged/documents/{id}/edit-session"
    Backend->>Backend: "Verifie ACL (WRITE) + Statut (BROUILLON/EN_REVISION)"
    Backend->>Redis: "SETNX ged:lock:{docId} = userA (TTL 30m)"
    Redis-->>Backend: "Verrou acquis (lockToken)"
    Backend-->>Redacteur: "wopiSrc + access_token signe (TTL 30m)"

    Redacteur->>Collabora: "Ouvre Iframe (wopiSrc + access_token)"
    Collabora->>Backend: "GET /wopi/files/{id} (CheckFileInfo)"
    Backend-->>Collabora: "UserCanWrite=true, SupportsLocks=true, WatermarkText"
    Collabora->>Backend: "POST /wopi/files/{id} (X-WOPI-Override: LOCK)"
    Backend-->>Collabora: "200 OK (Verrou confirme)"
    Collabora->>Backend: "GET /wopi/files/{id}/contents (GetFile)"
    Backend->>MinIO: "getObject(versionCourante)"
    MinIO-->>Backend: "Flux binaire .docx"
    Backend-->>Collabora: "Flux .docx"

    Note over Autre,Backend: "Pendant que Redacteur edite..."
    Autre->>Backend: "POST /api/ged/documents/{id}/edit-session"
    Backend->>Redis: "Verifie ged:lock:{docId}"
    Redis-->>Backend: "Detenu par Redacteur"
    Backend-->>Autre: "Mode LECTURE SEULE + bandeau (En cours edition par Redacteur)"

    Note over Redacteur,MinIO: "Redacteur sauvegarde et ferme (Check-In)"
    Collabora->>Backend: "POST /wopi/files/{id}/contents (PutFile + X-WOPI-Lock)"
    Backend->>Backend: "Valide lockToken + magic bytes + SHA-256"
    Backend->>MinIO: "putObject(v0.2) -> s3VersionId"
    Backend->>Backend: "Cree GED_DOCUMENT_VERSION v0.2 + Audit + Event RabbitMQ"
    Backend-->>Collabora: "200 OK"
    Collabora->>Backend: "POST /wopi/files/{id} (X-WOPI-Override: UNLOCK)"
    Backend->>Redis: "DEL ged:lock:{docId}"
    Backend-->>Collabora: "200 OK (Verrou libere)"
```

---

### 4.8 Stratégie OLTP vs OLAP : PostgreSQL + RabbitMQ + ClickHouse

Dans l'ERP SODEPA, **ClickHouse est déjà en production dans l'architecture** (`ClickHouseManager`, circuit breaker de 15 s, RabbitMQ `AFTER_COMMIT`, pattern Outbox PostgreSQL). Le module GED capitalise pleinement sur cette séparation **OLTP / OLAP** au lieu de saturer PostgreSQL :

| Couche | Rôle dans la GED & GEC | Données conservées |
| :--- | :--- | :--- |
| **PostgreSQL (OLTP)** | **Source de vérité transactionnelle & probante** | Métadonnées `GED_*` / `GEC_*`, ACL, verrous, **chaînage probant SHA-256** des actes majeurs (`GED_AUDIT_EVENEMENT` : signature PAdES, changement d'ACL, versement WORM, destruction SAE), et table tampon résiliente **`GED_AUDIT_OUTBOX`**. |
| **RabbitMQ (Bus `AFTER_COMMIT`)** | **Découplage asynchrone résilient** | Nouvel échangeur/file `sodepa.ged.audit.queue` (relié à `sodepa.audit.exchange` + DLQ `sodepa.audit.dlq`) recevant les événements uniquement après commit PostgreSQL réussi (`TransactionPhase.AFTER_COMMIT`). |
| **ClickHouse (OLAP `MergeTree`)** | **Audit comportemental haute volumétrie & KPIs décisionnels en millisecondes** | Millions de lectures/téléchargements, recherches plein texte, détection d'exfiltration/anomalies, délais de traitement du Service Courrier, statistiques de téléchargement `PUBLIC_EXTERNE` et tendances de stockage MinIO. |

#### Les 3 nouvelles tables analytiques ClickHouse GED/GEC

1. **`clickhouse_ged_audit_events`** (`ENGINE = MergeTree() PARTITION BY toYYYYMM(horodatage) ORDER BY (tenant_id, action, horodatage, document_id)`)
   - Trace **toutes** les lectures, prévisualisations Collabora, téléchargements privés et **`PUBLIC_EXTERNE`** (anonymes inclus), recherches effectuées, prises/libérations de verrous et **tentatives d'accès refusées (`ACCESS_DENIED`)**.
   - Permet des alertes SIEM immédiates (ex. pic de téléchargements inhabituels sur des documents `CONFIDENTIEL` / `TRES_CONFIDENTIEL` ou refus d'accès répétés).
2. **`clickhouse_gec_courrier_metrics`** (`ENGINE = MergeTree() PARTITION BY toYYYYMM(horodatage) ORDER BY (unite_code, sens, statut_sla, horodatage)`)
   - Alimente les tableaux de bord temps réel du `SERV_COURRIER` et de la Direction Générale :
     - délai moyen entre réception, imputation DG, prise en charge et réponse par direction/service ;
     - taux de respect des SLA et liste des goulots d'étranglement ;
     - volumétrie mensuelle `Arrivée` / `Départ` / `Interne` par correspondant et par nature de pli.
3. **`clickhouse_ged_storage_snapshots`** (`ENGINE = MergeTree() ORDER BY (snapshot_date, type_document_code, niveau_confidentialite)`)
   - Photographie quotidienne (job ShedLock) : volumétrie MinIO en Go (`sodepa-ged-travail` vs `sodepa-ged-archives` WORM), taux et durée moyenne d'OCR Tesseract, et **projection des échéances DUA à 30 / 90 / 365 jours**.

#### 3 synergies natives déjà acquises sans effort supplémentaire
- **Workflows GED (`DOCUMENT_GED`)** → alimentent automatiquement `clickhouse_workflow_events` et `clickhouse_workflow_entity_states` déjà gérés par `ClickHouseManager`.
- **Bordereaux d'élimination SAE (Maker-Checker)** → alimentent automatiquement `clickhouse_maker_checker`.
- **Toutes les routes REST GED, Courrier et Portail Public (`/api/public/ged/**`)** → sont déjà tracées (y compris sous identité `ANONYMOUS`) dans `clickhouse_activities` via `TrackingUserActionsFilter`.

> **Résilience garantie** : grâce au pattern `Outbox` déjà éprouvé dans [WorkflowStateOutboxEntity.java](../../src/main/java/com/sodepa/erp/workflow/infrastructure/entities/WorkflowStateOutboxEntity.java) et au circuit breaker de 15 s de [ClickHouseManager.java](../../src/main/java/com/sodepa/erp/audit/infrastructure/repo/ClickHouseManager.java), si le conteneur ClickHouse est redémarré ou arrêté, **aucune opération GED/Courrier ne bloque** : les événements attendent dans `GED_AUDIT_OUTBOX` et sont rejoués automatiquement dès que `ClickHouseManager.probeAvailability()` repasse au vert. Et si un autre projet réutilise le module GED sans ClickHouse (`ged.analytics.provider=postgres`), l'adaptateur `PostgresGedAuditAnalyticsAdapter` prend le relais de façon transparente.

---

### 4.9 Flux complet du Service Courrier SODEPA (`SERV_COURRIER`)

```mermaid
sequenceDiagram
    actor Courrier as "Agent SERV_COURRIER"
    participant ERP as "ERP GED + GEC"
    participant Pipeline as "RabbitMQ + Tesseract + OpenSearch + ClickHouse"
    actor DG as "Directeur General"
    actor Dir as "Directeur (ex: DAF)"
    actor Agent as "Chef Service / Redacteur"

    Note over Courrier,ERP: "1. Enregistrement Courrier Arrivee"
    Courrier->>ERP: "Numerise / Depose courrier + saisit expediteur et objet"
    ERP->>ERP: "Genere chrono CA-2026-00412 + calcule SLA (J+5)"
    ERP->>Pipeline: "Publie DocumentUploadedEvent (AFTER_COMMIT)"
    Pipeline->>Pipeline: "OCR Tesseract (fra+eng) + OpenSearch + Metrique ClickHouse"
    ERP-->>DG: "Notification : Nouveau courrier a imputer"

    Note over DG,Dir: "2. Imputation hierarchique"
    DG->>ERP: "Consulte PDF (avec filigrane) et impute a DAF (Pour action, J+3)"
    ERP-->>Dir: "Notification + entree bannette A traiter"
    Dir->>ERP: "Sous-impute au Chef Service Budget (Instruction precise)"
    ERP-->>Agent: "Notification + tache active"

    Note over Agent,ERP: "3. Redaction reponse dans Collabora"
    Agent->>ERP: "Clique Creer reponse (modele Lettre Officielle SODEPA)"
    ERP->>ERP: "Fusionne variables chrono/destinataire -> Cree Courrier Depart lie"
    Agent->>ERP: "Edite .docx dans Collabora (verrou exclusif) -> v0.1 -> v0.2"
    Agent->>ERP: "Soumet au circuit Workflow (Visa DAF -> Visa SG -> Signature DG)"

    Note over DG,Courrier: "4. Parapheur, Signature PAdES & Envoi"
    Dir->>ERP: "Appose visa DAF"
    DG->>ERP: "Ouvre Parapheur -> Signe PAdES (X.509 + QR Code)"
    ERP->>ERP: "Convertit PDF/A-2b + Scelle PAdES + Verse MinIO WORM (v1.0)"
    ERP-->>Courrier: "Notification : Courrier Depart CD-2026-00188 pret a expedier"
    Courrier->>ERP: "Genere Bordereau de transmission PDF + Enregistre decharge"
    ERP->>Pipeline: "Cloture imputations et Courrier Arrivee + KPI SLA ClickHouse"
```

---

## Partie 5 — Catalogue des Fonctionnalités (Basiques, Avancées & Excellence)

### 5.1 Exemples de types documentaires SODEPA pré-paramétrés (seed initial)

| Code Type | Libellé | Format Chrono | Confidentialité défaut | Workflow | Signature PAdES | DUA | Sort final |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `COMMUNIQUE_AO` | Communiqué Officiel / Avis d'AO | `PUB/{AAAA}/{SEQ:04d}` | **`PUBLIC_EXTERNE`** | Visa Com / Juridique → DG | **Oui** | 10 ans | Conservation définitive |
| `COURRIER_ARRIVEE` | Courrier Arrivée | `CA/{AAAA}/{SEQ:05d}` | `RESTREINT_UNITE` | Circuit Imputation DG | Non | 10 ans | Conservation / Tri |
| `COURRIER_DEPART` | Courrier Départ / Missive | `CD/{AAAA}/{UNITE}/{SEQ:05d}` | `RESTREINT_UNITE` | Visa Direction → SG → DG | **Oui** | 10 ans | Conservation définitive |
| `NOTE_SERVICE` | Note de Service | `NS/{AAAA}/{UNITE}/{SEQ:04d}` | `PUBLIC_INTERNE` | Visa Émetteur → SG → DG | **Oui** | 10 ans | Conservation définitive |
| `CIRCULAIRE` | Circulaire | `CIRC/{AAAA}/{SEQ:03d}` | `PUBLIC_INTERNE` | Visa Juridique → DG | **Oui** | 15 ans | Conservation définitive |
| `DECISION` | Décision / Acte DG | `DEC/{AAAA}/DG/{SEQ:04d}` | `RESTREINT_UNITE` | Visa SG → DG | **Oui** | 30 ans | Conservation définitive |
| `PV_REUNION` | Procès-Verbal / CR | `PV/{AAAA}/{UNITE}/{SEQ:04d}` | `RESTREINT_UNITE` | Validation Participants | Optionnel | 10 ans | Tri |
| `CONTRAT_MARCHE` | Contrat / Marché Public | `CTR/{AAAA}/{SEQ:04d}` | `CONFIDENTIEL` | Juridique → DAF → DG | **Oui** | 10 ans après fin | Conservation définitive |
| `PIECE_ACHAT` | Pièce Justificative Achat | `ACH/{AAAA}/{SEQ:06d}` | `RESTREINT_UNITE` | Lié à `AchatsService` | Non | 10 ans (OHADA) | Élimination |
| `DOSSIER_RH` | Document RH Collaborateur | `RH/{AAAA}/{SEQ:05d}` | `TRES_CONFIDENTIEL` | DRH | Optionnel | 50 ans | Tri |
| `RAPPORT_AUDIT` | Rapport d'Audit / Contrôle | `AUD/{AAAA}/{SEQ:03d}` | `TRES_CONFIDENTIEL` | Contrôle Interne → DG/CA | **Oui** | 15 ans | Conservation définitive |

---

### 5.2 Fonctionnalités Basiques (V1 — Socle GED opérationnel)

1. **Administration paramétrable des types de documents**
   - Création/modification sans redéploiement des types (`Missive`, `Note de service`, `Communiqué`, etc.) : schéma **JSON Schema** des métadonnées, masque chrono avec compteurs atomiques (séquence SQL sans trou ni doublon), modèles Office `.docx`/`.odt`/`.xlsx`, règles DUA et workflow par défaut.
2. **Plan de classement & Dossiers**
   - Arborescence illimitée de dossiers (`materialized_path`), dossiers automatiques par unité de l'organigramme, filtres multi-critères, favoris, liens transverses vers les entités ERP (`ACHAT`, `BUDGET`, `RH`, `PATRIMOINE`, `STOCK`).
3. **Ingestion sécurisée & Double versionnage MinIO**
   - Glisser-déposer simple ou multiple, contrôle *magic bytes* + SHA-256 en streaming (`FileUploadSecurityValidator`), détection de doublons par hash, historique complet des versions (`v0.1`, `v0.2`, `v1.0`), comparaison de métadonnées et **restauration** d'une ancienne version (crée une nouvelle version sans jamais effacer l'historique).
4. **Édition en ligne Collabora (WOPI) avec verrouillage exclusif**
   - Création d'un document directement depuis un **modèle Word/Excel SODEPA pré-rempli** (en-tête, logo, chrono, destinataire fusionnés via Apache POI).
   - Verrouillage exclusif **Check-Out / Check-In** : un seul rédacteur modifie, les autres consultent en lecture seule avec identité du détenteur du verrou ; déverrouillage forcé audité réservé aux admins GED.
5. **Cycle de vie & Intégration Workflow Universel**
   - Soumission en un clic vers le circuit défini par le type de document, gel automatique de l'édition pendant la validation, suivi visuel des étapes et commentaires de visa/rejet.
6. **Sécurité : 5 niveaux de confidentialité + ACL granulaires + Portail Public**
   - Gestion complète de `PUBLIC_EXTERNE`, `PUBLIC_INTERNE`, `RESTREINT_UNITE`, `CONFIDENTIEL`, `TRES_CONFIDENTIEL`.
   - Exposition externe sécurisée (`/api/public/ged/documents/{publicSlug}`) strictement limitée au PDF/A-2b officiel des documents `PUBLIC_EXTERNE` en statut `VALIDE_PUBLIE` ou `ARCHIVE_PROBANT`.
   - Droits ACL cumulables avec priorité au `DENY` explicite : `READ`, `DOWNLOAD`, `COMMENT`, `WRITE`, `VALIDATE`, `SIGN`, `MANAGE_ACL`.
7. **Piste d'audit double (Probante PostgreSQL + Analytique ClickHouse)**
   - Journal probant chaîné SHA-256 en PostgreSQL + collecte haute volumétrie asynchrone dans **ClickHouse** via RabbitMQ (lectures, téléchargements publics/privés, verrous, refus d'accès).

---

### 5.3 Fonctionnalités Avancées (V2 — GEC Service Courrier, Valeur Probante & Recherche)

8. **Extension Service Courrier SODEPA (`ged.courrier.enabled=true`)**
   - **Registres chronologiques distincts** : Courrier Arrivée (`CA`), Courrier Départ (`CD`), Courrier Interne (`CI`).
   - **Numérisation / Capture en lot** (séparation de plis PDF multi-pages, impression d'étiquette **code-barres / QR chrono** à coller sur l'original papier).
   - **Référentiel des correspondants** (ministères, fournisseurs, banques, collectivités, partenaires) avec déduplication et historique des échanges.
   - **Imputation arborescente** : le DG ou un Directeur impute avec type d'action (*Pour action*, *Pour avis*, *Pour info*, *Urgent*), note d'instruction et date butoir ; sous-imputation possible jusqu'aux chefs de service et agents ; vue arborescente de l'avancement.
   - **Suivi des SLA, Relances & Tableaux de bord KPI (ClickHouse)** : alertes ShedLock à J-2 avant échéance, escalade au supérieur hiérarchique en cas de retard, pilotage DG / `SERV_COURRIER` en millisecondes sur `clickhouse_gec_courrier_metrics`.
   - **Liaison Arrivée ↔ Départ** et **Bordereaux de transmission PDF** avec accusé de réception / décharge physique ou numérique.
9. **Parapheur électronique**
   - Espace épuré pour le DG, le SG et les Directeurs : pile de documents `A_SIGNER`, visionneuse plein écran + pièces annexes + historique des visas + bouton **Signer** (unitaire ou en lot) ou **Rejeter**.
10. **Valeur probante : Conversion PDF/A-2b + Signature PAdES + QR Code + MinIO WORM**
    - Gel automatique en PDF/A-2b par Collabora avant signature.
    - Signature **PAdES** (certificat X.509, cachet visuel paramétrable, **QR Code de vérification** contenant référence + empreinte tronquée + URL de contrôle d'authenticité).
    - Versement automatique dans `sodepa-ged-archives` avec **MinIO Object Lock WORM** calé sur la DUA + gestion du **Legal Hold** (gel judiciaire/audit).
11. **Filigrane dynamique (*Dynamic Watermarking*)**
    - Sur toute consultation dans Collabora ou téléchargement PDF interne d'un document `CONFIDENTIEL` / `TRES_CONFIDENTIEL` (ou brouillon), incrustation à la volée du nom de l'utilisateur, de la date/heure et du statut (*« CONFIDENTIEL — Consulté par A. Ndiaye le 08/12/2026 14:32 »*). *(Les documents `PUBLIC_EXTERNE` publiés ne reçoivent pas de filigrane nominatif mais portent le QR Code d'authenticité officiel.)*
12. **Pipeline OCR & Recherche plein texte avancée**
    - Consommateur **RabbitMQ** asynchrone : extraction texte natif (Apache Tika sur `.docx`/`.xlsx`/`.pdf`) + **OCR Tesseract** bilingue (`fra+eng`) sur les PDF scannés et images du `SERV_COURRIER`.
    - Indexation dans **OpenSearch** (avec filtrage strict par ACL/confidentialité, et index dédié ou filtre `public_externe=true`), recherche floue, facettes et surlignage (*highlighting*).
13. **SAE — Fin de cycle de vie & Élimination contrôlée (Maker-Checker)**
    - Tableau de bord des échéances DUA (alimenté par `clickhouse_ged_storage_snapshots`), génération d'un **Bordereau d'élimination**, validation **Maker-Checker** (tracée dans `clickhouse_maker_checker`), destruction physique dans MinIO après expiration WORM, et conservation permanente du certificat de destruction.

---

### 5.4 Fonctionnalités d'Excellence (V3 — Horizon évolutif)

- **Recherche sémantique & Assistant documentaire (RAG)** : exploite `pgvector 0.1.6` déjà présent dans [pom.xml](../../pom.xml) pour retrouver des documents par sens (*« toutes les notes de service sur les indemnités de mission depuis 2024 »*) et résumer un dossier volumineux (toujours filtré par ACL).
- **Pré-classification IA au Service Courrier** : proposition automatique de l'objet, de l'expéditeur, du type de courrier et de la direction d'imputation à partir du texte OCR.
- **Connecteur PKI qualifiée / HSM** : bascule de `GedSignaturePort` vers un certificat qualifié **ANTIC (Cameroun)** ou prestataire eIDAS sans modifier le cœur GED.
- **Capture mobile terrain** : numérisation depuis smartphone (abattoirs, ranchs, agences régionales SODEPA) avec recadrage automatique et envoi sécurisé vers la bannette du `SERV_COURRIER`.

---

## Partie 6 — Plan d'Implémentation Détaillé (6 Lots — ~10 à 12 semaines)

### Vue de la feuille de route

```mermaid
flowchart LR
    L0["Lot 0 : Socle Hexagonal, 8 SPI, ClickHouse et Docker (1.5 sem)"] --> L1["Lot 1 : Noyau GED, Types, 5 Niveaux ACL et MinIO (2 sem)"]
    L1 --> L2["Lot 2 : Collabora WOPI, Verrou exclusif et Modeles (2 sem)"]
    L2 --> L3["Lot 3 : Workflow, PDF/A, PAdES, WORM et Parapheur (2 sem)"]
    L3 --> L4["Lot 4 : Service Courrier SODEPA et KPIs ClickHouse (2 sem)"]
    L3 --> L5["Lot 5 : Pipeline RabbitMQ, OCR Tesseract et OpenSearch (1.5 sem)"]
    L4 --> L6["Lot 6 : SAE Elimination, E2E, Resilience Outbox et ArchUnit (1 sem)"]
    L5 --> L6
```

---

### Lot 0 — Fondations Hexagonales, 8 Ports SPI, ClickHouse & Infrastructure (1,5 semaine)
- **Backend** :
  - Créer l'arborescence `com.sodepa.erp.ged.core` et `com.sodepa.erp.ged.adapters.sodepa`.
  - Déclarer les **8 interfaces SPI** (incluant `GedAuditAnalyticsPort`) + classe `@ConfigurationProperties(prefix = "ged")` avec tous les feature flags (`ged.courrier.enabled`, `ged.public-portal.*`, `ged.analytics.*`).
  - Implémenter les premiers adaptateurs SODEPA (`SodepaGedIdentityAdapter`, `SodepaGedDirectoryAdapter`, `SodepaGedNotificationAdapter`, `ClickHouseGedAnalyticsAdapter`) + le repli autonome `PostgresGedAuditAnalyticsAdapter`.
  - Ajouter la file RabbitMQ `sodepa.ged.audit.queue` sur `sodepa.audit.exchange` (avec DLQ `sodepa.audit.dlq`) et les 3 tables analytiques ClickHouse dans [ClickHouseManager.java](../../src/main/java/com/sodepa/erp/audit/infrastructure/repo/ClickHouseManager.java), plus `ged_audit_outbox` en PostgreSQL.
  - Écrire les migrations **Liquibase** du nouveau schéma (`ged_*` et `gec_*`) + script de migration douce des enregistrements existants de `ged_documents` (liaison `AchatsService` préservée sans rupture).
  - Déclarer les nouvelles permissions granulaires (règle *1 permission par route* de [CouvertureDesRoutesTest.java](../../src/test/java/com/sodepa/erp/security/CouvertureDesRoutesTest.java)) et encadrer explicitement les routes publiques `/api/public/ged/**` et `/wopi/files/**`.
- **Infra ([docker-compose.yml](../../docker-compose.yml))** :
  - Activer le **Versioning S3** sur `sodepa-ged-travail` et créer `sodepa-ged-archives` avec **Object Lock (`--with-lock`)** dans `minio-init`.
  - Ajouter les conteneurs `collabora/code`, `opensearch` (profil activable) et le worker OCR Tesseract (`fra+eng`) tout en conservant `clickhouse` et `rabbitmq` existants.
- **Validation (DoD)** : `mvn test` vert (`CouvertureDesRoutesTest` inclus), stack Docker démarrée, healthchecks Collabora/MinIO/OpenSearch/ClickHouse OK.

### Lot 1 — Noyau GED Paramétrable, 5 Niveaux de Confidentialité & Double Versionnage MinIO (2 semaines)
- **Backend** :
  - CRUD d'administration des `GED_TYPE_DOCUMENT` avec validation **JSON Schema** (`networknt/json-schema-validator`) et générateur de numéros chronologiques atomiques (`SELECT ... FOR UPDATE`).
  - Gestion du plan de classement (`GED_DOSSIER` + `materialized_path`), héritage ACL et moteur d'évaluation des **5 niveaux** (`PUBLIC_EXTERNE`, `PUBLIC_INTERNE`, `RESTREINT_UNITE`, `CONFIDENTIEL`, `TRES_CONFIDENTIEL`).
  - Endpoint public `/api/public/ged/documents/{publicSlug}` (activé si `ged.public-portal.enabled=true`) : ne sert **exclusivement** que le PDF/A-2b officiel des documents `PUBLIC_EXTERNE` en statut `VALIDE_PUBLIE`/`ARCHIVE_PROBANT`, avec rate limiting Redis et traçabilité ClickHouse (`TrackingUserActionsFilter` + `clickhouse_ged_audit_events`).
  - Service de gestion des documents et versions (`MinioGedStorageAdapter` réutilisant [FileUploadSecurityValidator.java](../../src/main/java/com/sodepa/erp/share/FileUploadSecurityValidator.java) étendu à `.odt`/`.ods`/`.odp`/`.rtf`/`.tiff`) avec `v0.x` / `v1.0`, SHA-256, `s3VersionId`, restauration de version et audit chaîné.
  - Seeder idempotent des **11 types documentaires SODEPA** (incluant `COMMUNIQUE_AO` en `PUBLIC_EXTERNE`).
  - Raccordement rétrocompatible d'[AchatsService.java](../../src/main/java/com/sodepa/erp/achats/application/AchatsService.java) via `GED_DOCUMENT_LIEN`.
- **Frontend Angular** :
  - Écran d'administration des Types de documents (constructeur de métadonnées JSON Schema, format chrono, DUA).
  - Explorateur GED + page/composant de consultation publique pour `PUBLIC_EXTERNE`.
- **Validation (DoD)** : Tests d'intégration Testcontainers (PostgreSQL + MinIO) prouvant qu'un document `PUBLIC_EXTERNE` en statut `BROUILLON` ou `EN_VALIDATION` retourne `404`/`403` sur la route publique et ne devient accessible qu'après passage à `VALIDE_PUBLIE` (uniquement en PDF/A-2b).

### Lot 2 — Édition Collabora Online (WOPI), Verrouillage Exclusif & Modèles (2 semaines)
- **Backend** :
  - Implémentation du **WOPI Host** (`CheckFileInfo`, `GetFile`, `PutFile`, `LOCK`, `REFRESH_LOCK`, `UNLOCK`, `GET_LOCK`) sécurisé par jetons WOPI courts signés + vérification `X-WOPI-Proof`.
  - Gestionnaire de **verrouillage exclusif** (`GedLockService` sur Redis + persistance `GED_VERROU`), bascule en lecture seule pour les autres utilisateurs, renouvellement heartbeat et déverrouillage forcé audité.
  - Moteur de **fusion de modèles bureautiques** (`.docx`/`.xlsx` via `poi-ooxml` déjà présent dans [pom.xml](../../pom.xml)) injectant `{{chrono}}`, `{{objet}}`, `{{date}}`, `{{unite}}`, `{{signataire}}`.
- **Frontend Angular** :
  - Composant `CollaboraEditorComponent` (Iframe sécurisée, détection mode édition vs lecture seule, bandeau détenteur de verrou, bouton *Terminer l'édition / Check-In*, création depuis modèle).
- **Validation (DoD)** : Deux utilisateurs ouvrant le même `.docx` : le premier édite et crée `v0.2` dans MinIO, le second voit la lecture seule avec filigrane ; à la fermeture du premier, le second peut prendre la main.

### Lot 3 — Cycle de vie, Workflow Universel, PDF/A-2b, PAdES, WORM & Parapheur (2 semaines)
- **Backend** :
  - Machine à états stricte (`GedLifecycleService`) couplée à [WorkflowService.java](../../src/main/java/com/sodepa/erp/workflow/application/WorkflowService.java), [PermissionsDeDecision.java](../../src/main/java/com/sodepa/erp/workflow/application/PermissionsDeDecision.java) et [WorkflowCompletionOrchestrator.java](../../src/main/java/com/sodepa/erp/workflow/application/WorkflowCompletionOrchestrator.java) (nouvel objet `DOCUMENT_GED`).
  - Client de conversion **PDF/A-2b** via Collabora (en utilisant Spring `RestClient` pour éviter tout conflit `okhttp` avec MinIO `8.6.0`).
  - Service de **signature cryptographique PAdES** (`pdfbox 3.0.8` + BouncyCastle + Keystore X.509) avec cartouche visuel + **QR Code** et endpoint public de vérification d'authenticité (`/api/public/ged/verify/{code}`).
  - Versement automatique en **WORM Object Lock** dans `sodepa-ged-archives` + service de **filigrane dynamique** sur les téléchargements PDF internes (`CONFIDENTIEL` / `TRES_CONFIDENTIEL` / brouillons).
- **Frontend Angular** :
  - **Parapheur électronique** + page publique de vérification QR Code.
- **Validation (DoD)** : Un PDF signé téléchargé affiche une signature cryptographique valide dans Adobe Acrobat Reader, son objet MinIO refuse toute suppression avant `date_fin_dua`, et le QR Code confirme son authenticité.

### Lot 4 — Extension Service Courrier SODEPA & KPIs ClickHouse (`ged.courrier.enabled=true`) (2 semaines)
- **Backend** :
  - Module conditionnel `@ConditionalOnProperty(name = "ged.courrier.enabled", havingValue = "true")`.
  - Registres Arrivée (`CA`), Départ (`CD`), Interne (`CI`), référentiel `GEC_CORRESPONDANT`, capture multi-fichiers et liaison `Arrivée ↔ Départ`.
  - Moteur d'**imputations arborescentes** (`GEC_IMPUTATION`) branché sur l'organigramme SODEPA (`SERV_COURRIER`, `POSTE_CHEF_COURRIER`, `DG`, Directions, Services) + notifications en temps réel.
  - Générateur de **bordereaux de transmission PDF** (`openpdf`) + étiquettes code-barres/QR + job planifié **ShedLock** (calcul SLA, alertes J-2, escalades) + alimentation en continu de `clickhouse_gec_courrier_metrics` et endpoints KPI dédiés.
- **Frontend Angular** :
  - Bannettes Service Courrier (*À enregistrer*, *À imputer*, *Mes imputations à traiter*, *En attente de signature*, *À expédier*, *En retard*).
  - Arbre visuel des imputations, création d'un courrier Départ en réponse depuis un courrier Arrivée, et tableau de bord KPI du `SERV_COURRIER` propulsé par ClickHouse.
- **Validation (DoD)** : Parcours E2E complet d'un courrier Arrivée → Imputation DG → Sous-imputation Direction → Rédaction réponse Collabora → Signature PAdES → Courrier Départ + Bordereau + mise à jour KPI ClickHouse ; vérification qu'avec `ged.courrier.enabled=false`, l'application démarre sans aucune route ni table GEC active.

### Lot 5 — Pipeline Asynchrone RabbitMQ, OCR Tesseract & Recherche OpenSearch (1,5 semaine)
- **Backend** :
  - Événements métier (`AFTER_COMMIT`) publiés sur **RabbitMQ** avec DLQ.
  - Worker d'extraction (Apache Tika + **Tesseract OCR `fra+eng`**) avec suivi du statut OCR par version, relance manuelle et snapshots quotidiens vers `clickhouse_ged_storage_snapshots`.
  - Implémentation `OpenSearchGedAdapter` indexant métadonnées dynamiques + texte OCR + matrice ACL / 5 niveaux de confidentialité, avec filtrage sécurité strict côté moteur (et requête publique dédiée aux `PUBLIC_EXTERNE` validés).
- **Frontend Angular** :
  - Barre de recherche globale plein texte avec surlignage (*highlighting*), facettes dynamiques et indicateur d'état OCR.
- **Validation (DoD)** : Un courrier papier scanné en PDF image est retrouvable en moins de 15 s par un mot présent dans le scan, et demeure invisible pour tout utilisateur non autorisé.

### Lot 6 — SAE Élimination Maker-Checker, Résilience Outbox & Garantie d'Extractibilité (1 semaine)
- **Backend** :
  - Fin de DUA, `Legal Hold`, **Bordereau d'élimination** et workflow **Maker-Checker** (tracé dans `clickhouse_maker_checker`) avant purge physique dans MinIO.
  - Suite de tests **ArchUnit** vérifiant à chaque build que `com.sodepa.erp.ged.core..` n'importe aucune classe des autres domaines `com.sodepa.erp.*`.
  - Tests de résilience prouvant que l'arrêt de ClickHouse active le circuit breaker et l'Outbox `ged_audit_outbox` sans bloquer la GED/GEC, puis rejoue tous les événements au redémarrage.
  - Guide d'intégration du futur Starter (`ged-spring-boot-starter`) pour tout autre projet hôte.
- **Tests & Recette** :
  - Scénarios E2E complets (GED autonome, `PUBLIC_EXTERNE`, Achats, Collabora multi-utilisateurs, Parapheur PAdES, Courrier Arrivée→Départ, recherche OCR/ACL, KPIs ClickHouse).

---

## Points de vigilance techniques

1. **Performance & stockage Collabora** : ne créer une version `v0.x` dans MinIO que sur sauvegarde explicite ou Check-In (pas sur chaque auto-save silencieux), afin d'éviter la prolifération d'objets S3.
2. **Sécurité WOPI & Portail Public (`PUBLIC_EXTERNE`)** :
   - Les endpoints `/wopi/files/**` sont appelés par le conteneur Collabora (hors session Keycloak) et doivent être protégés par jeton WOPI court signé + vérification `X-WOPI-Proof` + isolation réseau Docker.
   - Les routes `/api/public/ged/**` ne doivent **jamais** exposer d'éléments brouillons, de fichiers source `.docx`, ni d'informations internes, et doivent appliquer un *rate limiting* Redis + en-têtes `X-Content-Type-Options: nosniff`.
3. **Cohérence ACL dans OpenSearch** : toute modification d'ACL ou de confidentialité sur un dossier parent (`GED_DOSSIER`) ou un document doit déclencher une réindexation asynchrone immédiate des documents impactés via RabbitMQ.
4. **Compatibilité `okhttp` ([pom.xml](../../pom.xml#L89-L93))** : le client MinIO `8.6.0` utilise `okhttp 4.12`. Toute nouvelle intégration HTTP (Collabora, OpenSearch, worker OCR) doit utiliser Spring `RestClient` / `WebClient` ou Apache HttpClient afin d'éviter toute collision `NoSuchMethodError` avec `okhttp 5.x`.
5. **Conformité `CouvertureDesRoutesTest`** : chaque nouvel endpoint privé REST GED/Courrier doit déclarer sa permission dédiée et être enregistré dans les seeders IAM.
