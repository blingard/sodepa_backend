# US-HAB-001 — Comptes d'employé et comptes hors employé

Statut : **validée le 06/12/2026** · Rédigée le 06/12/2026 · Taille : L (deux PR) · Dépend de : —

## Contexte

Aujourd'hui, une personne reçoit ses habilitations par six chemins : ses permissions directes, celles de son
poste, les profils de son poste, une délégation, une dérogation, et des profils attribués à son compte. Plusieurs
défauts en découlent :

- l'affectation à un poste vise le **compte**, pas l'employé ; l'employé porte en plus son propre champ « poste »,
  qui peut contredire l'affectation (un cas en base locale) ;
- un compte d'employé peut recevoir des droits qui ne suivent pas son poste (permissions directes, profils
  attribués au compte) : quand il change de poste, il les garde ;
- la création d'un employé réutilise un compte existant trouvé par identifiant ou par e-mail : un compte créé pour
  autre chose peut ainsi devenir celui d'un employé.

Décision du 06/12/2026 : **c'est l'employé qui occupe le poste**, et ses droits viennent de son poste. Un compte
sans employé reste possible pour des cas précis (consultant externe, auditeur, compte technique) ; c'est le seul
qui reçoit des profils.

## Récit

**En tant qu'**administrateur des habilitations, **je veux** que chaque compte soit, dès sa création et pour
toujours, soit le compte d'un employé, soit un compte hors employé, **afin que** les droits d'un employé viennent
uniquement de son poste et que seuls les comptes hors employé reçoivent des profils.

## Règles de gestion

| Règle | Énoncé |
|---|---|
| RG-HAB-001 | Tout compte a une **nature** : `EMPLOYE` ou `HORS_EMPLOYE`. Elle est fixée à la création et ne change jamais, par aucune route. |
| RG-HAB-002 | Un compte `EMPLOYE` naît **uniquement** de la création d'un employé, à la validation de celle-ci. Il est neuf : la création d'un employé ne réutilise jamais un compte existant. Un employé a un seul compte, et ce compte n'appartient qu'à lui. |
| RG-HAB-003 | Un compte `HORS_EMPLOYE` naît **uniquement** de l'écran Utilisateurs. Il n'est jamais lié à un employé, ni à sa création, ni par modification. |
| RG-HAB-004 | **L'employé occupe le poste** : une affectation lie un employé à un poste. Le poste d'un employé est celui de son affectation active ; le dossier de l'employé n'en garde pas de copie. Le recrutement ne choisit pas de poste : l'affectation est une étape distincte, faite et validée dans l'Organigramme. |
| RG-HAB-005 | Les droits d'un compte `EMPLOYE` sont : les profils des postes qu'occupe son employé, ceux d'une délégation active, et ses dérogations actives. Il ne reçoit **ni profil ni permission** en propre. |
| RG-HAB-006 | Les droits d'un compte `HORS_EMPLOYE` sont : ses profils attribués (datés), et ses dérogations actives. Il n'occupe aucun poste et ne reçoit aucune délégation. |
| RG-HAB-007 | Plus aucun compte ne porte de permission directe. Les comptes racines (`admin_maker`, `admin_checker`) sont des comptes `HORS_EMPLOYE` qui reçoivent le profil « Administration initiale », porteur de toutes les habilitations. Il n'y a pas de troisième nature. |
| RG-HAB-008 | Le délégant et le délégataire d'une délégation sont des comptes `EMPLOYE`. |
| RG-HAB-009 | À la sortie d'un employé, son compte est désactivé et ses affectations closes ; ce compte n'est jamais réattribué. |
| RG-HAB-011 | Le démarrage d'une base vide s'achève par l'action explicite « Terminer l'initialisation », réservée aux comptes racines. Elle n'aboutit que si deux employés actifs et distincts peuvent, par leur poste, soumettre et valider la gestion des comptes et des affectations ; elle désactive alors les racines. La création d'un compte ne déclenche plus rien. |
| RG-HAB-010 | Un compte `HORS_EMPLOYE` a une **date de fin d'accès** obligatoire ; il est désactivé automatiquement le lendemain de cette date. Les comptes racines en sont exemptés : ils sont désactivés après le démarrage initial. |

## Scénarios

```gherkin
Fonctionnalité: Nature des comptes

Scénario: Le compte d'un employé naît avec l'employé
  Étant donné la demande de recrutement de Paul Mbarga, avec l'e-mail paul.mbarga@sodepa.cm
  Quand un second utilisateur valide la demande
  Alors le dossier de Paul Mbarga existe
  Et un compte neuf de nature « employé » lui est lié
  Et ce compte ne porte ni profil ni permission

Scénario: Le recrutement ne choisit pas de poste
  Étant donné le dossier de Paul Mbarga, créé et validé
  Alors il n'occupe aucun poste et son compte ne porte aucune habilitation
  Quand une affectation au poste « Chef Service Budget » est soumise dans l'Organigramme puis validée
  Alors Paul Mbarga occupe ce poste

Scénario: Pas de réutilisation d'un compte existant
  Étant donné un compte hors employé avec l'e-mail p.mbarga@cabinet-x.cm
  Quand une demande de recrutement est soumise avec ce même e-mail
  Alors la demande est refusée avec le message « Cet e-mail appartient déjà à un compte »

Scénario: Création d'un compte hors employé
  Étant donné un administrateur des comptes
  Quand il crée le compte de Mme Ewane, auditrice externe, avec une fin d'accès au 31/03/2027
  Alors une demande est soumise au maker-checker
  Et, une fois validée, le compte existe, de nature « hors employé », sans profil

Scénario: Fin d'accès d'un compte hors employé
  Étant donné le compte de Mme Ewane, avec une fin d'accès au 31/03/2027
  Quand arrive le 01/04/2027
  Alors son compte est désactivé et elle ne peut plus se connecter

Scénario: La fin d'accès est obligatoire
  Quand l'administrateur crée un compte hors employé sans fin d'accès, ou avec une fin d'accès passée
  Alors la demande est refusée

Scénario: La nature ne se modifie pas
  Étant donné le compte hors employé de Mme Ewane
  Quand une modification du compte tente de changer sa nature ou de le lier à un employé
  Alors la demande est refusée avec le message « La nature d'un compte ne se modifie pas »

Fonctionnalité: Droits selon la nature du compte

Scénario: Les droits d'un employé viennent de son poste
  Étant donné Paul Mbarga affecté au poste « Chef Service Budget »
  Et ce poste porte le profil « Préparation budgétaire »
  Quand Paul Mbarga se connecte
  Alors ses habilitations sont celles du profil « Préparation budgétaire »

Scénario: Un changement de poste change les droits
  Étant donné Paul Mbarga affecté au poste « Chef Service Budget »
  Quand son affectation est close et qu'il est affecté au poste « Chef Service Marchés »
  Alors il perd les habilitations du profil « Préparation budgétaire »
  Et reçoit celles des profils du poste « Chef Service Marchés »

Scénario: Pas de profil sur le compte d'un employé
  Quand l'administrateur attribue un profil au compte de Paul Mbarga
  Alors l'attribution est refusée avec le message « Le compte d'un employé reçoit ses droits de son poste »

Scénario: Un compte hors employé reçoit un profil
  Quand l'administrateur attribue le profil « Consultation comptable » au compte de Mme Ewane jusqu'au 31/03/2027
  Alors Mme Ewane détient les habilitations du profil jusqu'au 31/03/2027 inclus

Scénario: Pas de poste pour un compte hors employé
  Quand on tente d'affecter le compte de Mme Ewane à un poste
  Alors c'est impossible : une affectation désigne un employé

Scénario: Pas de délégation vers un compte hors employé
  Quand le DG délègue ses pouvoirs à Mme Ewane
  Alors la délégation est refusée avec le message « Une délégation se fait entre employés »

Scénario: Une dérogation reste possible pour tout compte
  Étant donné Paul Mbarga sans l'habilitation « Valider un employé »
  Quand une dérogation la lui accorde du 01/12 au 15/12, motif et référence de décision fournis, et qu'elle est validée
  Alors il la détient du 01/12 au 15/12 inclus, en plus des droits de son poste

Scénario: Fin du démarrage refusée faute de relais
  Étant donné une base vide où seuls admin_maker et admin_checker sont actifs
  Quand admin_maker demande de terminer l'initialisation
  Alors la demande est refusée, avec la liste des habilitations que personne ne détient encore
  Et les racines restent actives

Scénario: Fin du démarrage
  Étant donné deux employés affectés à des postes qui leur permettent de soumettre et de valider la gestion des comptes et des affectations
  Quand admin_maker demande de terminer l'initialisation
  Alors admin_maker et admin_checker sont désactivés

Scénario: Sortie d'un employé
  Quand Paul Mbarga quitte la SODEPA
  Alors son compte est désactivé, ses affectations closes
  Et son compte ne peut être ni réactivé pour un autre employé, ni changé en compte hors employé
```

## Écrans

**Utilisateurs (liste et fiche)**
- La liste affiche la nature de chaque compte (« Employé » ou « Hors employé ») et se filtre par nature.
- « Nouveau compte » crée un compte **hors employé** : nom, prénom, e-mail, téléphones, fin d'accès. Plus de
  choix de permissions à la création.
- Fiche d'un compte **employé** : lien vers le dossier de l'employé, poste(s) occupé(s), et habilitations
  effectives en lecture, avec leur provenance (profil de poste, délégation, dérogation). Aucune action de droits.
- Fiche d'un compte **hors employé** : onglet « Profils » pour attribuer ou retirer un profil, daté, et habilitations
  effectives en lecture. L'attribution reste immédiate ; son passage au maker-checker est l'objet de #208.
- Bouton « Terminer l'initialisation », visible des seuls comptes racines.
- Le dialogue « Permissions » actuel disparaît.

**Organigramme**
- L'affectation à un poste se fait en choisissant un **employé** (et non plus un compte).

**Personnel**
- La création d'un employé n'offre plus de choisir un compte existant, ni un poste.

## Données existantes

L'application est en développement : aucune reprise d'accès (voir la règle du projet).

- Nature : `EMPLOYE` pour les comptes liés à un employé, `HORS_EMPLOYE` pour les autres (comptes racines inclus).
- Affectations : rattachées à l'employé du compte qu'elles visaient ; une affectation dont le compte n'a pas
  d'employé est close.
- Le champ « poste » du dossier employé est supprimé (l'affectation fait foi).
- Les permissions directes des comptes sont effacées ; les comptes racines reçoivent le profil « Administration
  initiale », qui porte toutes les habilitations.
- Fin d'accès des comptes hors employé existants (hors racines) : 90 jours après la migration.
- Les profils attribués à un compte d'employé sont retirés.
- Colonnes résiduelles supprimées : `utilisateurs.matricule` (jamais rempli), `rh_employes.user_id` (vide).

## Hors périmètre

- **US-HAB-002** — Le poste ne porte que des profils : ses 856 permissions directes deviennent des profils.
  D'ici là, un poste garde ses permissions directes, qui comptent comme celles d'un profil (RG-HAB-005).
- **US-HAB-003** — Délégation bornée par son type (`BUDGETAIRE_SEULE`, `ACHATS`…) et son plafond, aujourd'hui
  ignorés : elle transmet tous les droits du délégant.
- **#208** — Maker-checker sur l'attribution d'un profil à un compte et son rattachement à un poste.
- Écran de configuration des profils (contenu d'un profil, rattachement à un poste) : à spécifier.
- Keycloak : inchangé, il n'authentifie que.

## Définition de terminé

- Règles RG-HAB-001 à 011 couvertes par des tests unitaires ; parcours de bout en bout (recrutement, compte hors
  employé avec profil, refus de profil sur un compte d'employé) vérifiés sur l'API démarrée.
- Changelogs Liquibase pour la nature, l'affectation par employé et les suppressions ; `api.json` du front régénéré.
- Écrans Utilisateurs, Organigramme (affectation) et Personnel (création) à jour ; tests front verts.

## Impacts techniques (pour l'implémentation)

| Zone | Changement |
|---|---|
| `UtilisateurEntity` | `natureCompte` (non modifiable), `finAcces` ; suppression de `permissions` et de `matricule` |
| `AffectationPosteEntity` | `utilisateur` → `employe` ; consommateurs : `UserManagementEngine`, `AchatsSecurityService`, `IamGouvernanceService`, `OrganigrammeAdapter`, `StructureBudgetaireAdapter`, `ControleDerniereEtapeCircuit`, seeders |
| `EmployeEntity` | suppression de `poste` (lecteurs : fiche RH, handler de recrutement, tâches de workflow assignées à un employé → affectation active) ; création : compte neuf obligatoire (fin de `resolveOrCreateUtilisateur`), sans poste |
| Fin d'accès | tâche planifiée quotidienne qui désactive les comptes `HORS_EMPLOYE` échus (compte et Keycloak) |
| `UserManagementEngine` | droits selon la nature (RG-HAB-005, 006) |
| IAM | attribution de profil refusée (409) à un compte `EMPLOYE` |
| Utilisateurs | `CreateUserRequest` sans permissions, avec fin d'accès ; route `init_update_permissions` supprimée |
| Délégations | délégant et délégataire `EMPLOYE` (409 sinon) |
| Démarrage | suppression de `BootstrapInitializationService` (déclenché à chaque création de compte, sans garde) ; route « Terminer l'initialisation » |
| Seeders | comptes racines `HORS_EMPLOYE` + profil ; affectations semées sur les employés |

Livraison en deux tickets, une PR backend et une PR front chacun : (1, #206) nature du compte, fin d'accès, profils
réservés aux comptes hors employé, fin des permissions directes ; (2, #207) affectation portée par l'employé,
recrutement sans poste, suppression du poste du dossier employé.
