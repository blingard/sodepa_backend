# US-HAB-002 — Durcissement IAM par workflow, mot de passe temporaire Keycloak et plafonds API (#217)

**Ticket GitHub** : [#217](https://github.com/blingard/sodepa_backend/issues/217)  
**Origine** : Audit de sécurité approfondi sur `main` (`5e6e4ee`) — constats `CRIT-01`, `HIGH-01`, `LOW-02`, `HIGH-02`, `MED-03`.

---

## 1. Problèmes traités

### 1.1 `CRIT-01` & `LOW-02` — Modification directe des profils fonctionnels (`POST /api/iam/profils`)
Jusqu'ici, alors que `#208` (`ProfilsSousControle`) impose le Maker-Checker sur l'attribution d'un profil à un compte (`PROFIL_COMPTE`) et sur le rattachement d'un profil à un poste (`PROFIL_POSTE`), la création/modification d'un `ProfilFonctionnelEntity` via `POST /api/iam/profils` restait immédiate sous la seule permission `INIT_UPDATE_USER` :
- un détenteur de `INIT_UPDATE_USER` pouvait enrichir immédiatement un profil qu'il portait lui-même (auto-élévation de privilèges) ;
- le contrôle SoD n'était exécuté que sur le profil isolé, pas sur le cumul croisé des porteurs directs et titulaires de postes ;
- le contrôleur liait directement l'entité JPA `ProfilFonctionnelEntity` en `@RequestBody` (Mass Assignment) ;
- l'invalidation du cache d'autorisation omettait les titulaires de postes rattachés (`LOW-02`).

### 1.2 `HIGH-01` — Neutralisation directe de la matrice SoD (`POST /api/iam/sod/regles`)
`POST /api/iam/sod/regles` acceptait l'entité JPA `RegleSodEntity` avec son champ `id` et permettait, sans Maker-Checker, d'écraser une règle existante en passant `bloquant = false`, ce qui, combiné à `CRIT-01`, permettait de contourner l'ensemble des garde-fous IAM.

### 1.3 `HIGH-02` — Mot de passe initial Keycloak non temporaire
Dans `AuthenticationAdapter.createKeycloakUser`, le mot de passe initial était créé avec `creds.setTemporary(false)`, n'imposant pas le changement de mot de passe lors de la première connexion de l'utilisateur.

### 1.4 `MED-03` — Plafonds de pagination et de téléversement absents d'`application.yml`
Les plafonds `spring.data.web.pageable.max-page-size` et `spring.servlet.multipart.max-file-size` / `max-request-size` n'étaient pas explicitement bornés.

---

## 2. Solution mise en œuvre

1. **Circuit Workflow + Maker-Checker pour `PROFIL_FONCTIONNEL` et `REGLE_SOD`** :
   - Ajout de `PROFIL_FONCTIONNEL` et `REGLE_SOD` dans `MakerCheckerEntityName`, `PermissionsDeDecision` (`VALIDATE_OR_REJECT_USER`) et `WorkflowCompletionOrchestrator`.
   - Remplacement des `@RequestBody` d'entités JPA par les DTO stricts `DemandeProfilFonctionnelRequest` et `DemandeRegleSodRequest` (sans champ `id`).
   - `POST /api/iam/profils` et `POST /api/iam/sod/regles` soumettent désormais une demande (`202 Accepted`, `SubmissionOutput`) via `ProfilsSousControle` -> `CircuitReferentielBudgetaire` -> `WorkflowService.submitChange(...)`.
   - Exposition des routes dédiées de file d'attente et de décision (1 permission par route, conforme à `CouvertureDesRoutesTest`) :
     - `GET /api/iam/profils/pending` & `PUT /api/iam/profils/validate_or_reject/{requestId}` (`VALIDATE_OR_REJECT_USER`)
     - `GET /api/iam/sod/regles/pending` & `PUT /api/iam/sod/regles/validate_or_reject/{requestId}` (`VALIDATE_OR_REJECT_USER`)
   - **Règles rejouées à la soumission ET à la validation** :
     - interdiction de proposer ou valider la modification d'un profil dont on est soi-même porteur (directement ou via un poste actif) ;
     - vérification SoD interne **et** croisée sur tous les porteurs directs et titulaires actifs de postes rattachés ;
     - interdiction de rétrograder une règle SoD socle (`SOD-REF-001` à `SOD-REF-006`) ou une règle bloquante existante en `bloquant = false` ;
     - invalidation globale du cache d'autorisation (`evictCacheSafe(null)`) et synchronisation MFA des porteurs directs et titulaires de postes (`LOW-02`).
2. **Mot de passe initial temporaire (`HIGH-02`)** :
   - `creds.setTemporary(true)` dans `AuthenticationAdapter.createKeycloakUser`, déclenchant l'obligation Keycloak de définir un mot de passe personnel dès la première connexion.
3. **Plafonds explicites (`MED-03`)** :
   - `spring.data.web.pageable.default-page-size: 20`, `max-page-size: 100` ;
   - `spring.servlet.multipart.max-file-size: 20MB`, `max-request-size: 25MB`.
