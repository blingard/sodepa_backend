# US-HAB-003 — Délégation restreinte par type et bornée par son plafond

Statut : **brouillon, à valider avec la SODEPA** · Rédigée le 08/12/2026 · Taille : L (estimée) ·
Ticket : [#228](https://github.com/blingard/sodepa_backend/issues/228) · Dépend de : #227 (mesure provisoire),
réponses de la SODEPA (section « Questions »)

> Aucun développement avant la validation de ce document. Les règles marquées **(proposition)** attendent une
> réponse de la SODEPA ; elles indiquent ce que l'équipe retiendrait à défaut d'autre consigne.

## Contexte

Une délégation de pouvoir (`DelegationPouvoirEntity`) porte un **type** (`TOTALE`, `BUDGETAIRE_SEULE`,
`RH_CONGES`, `ACHATS`) et un **plafond** (`plafondMontant`). Constat du 08/12/2026 :

- le calcul des droits (`UserManagementEngine` pour les permissions, `IamGouvernanceService` pour les contrôles
  SoD) ajoute au délégataire **tous les postes du délégant**, sans regarder le type ni le plafond ;
- la seule fonction qui lit type et plafond, `OrganigrammeAdapter.resoudreApprobateurActuel` (routage d'une
  approbation vers le délégataire), **n'est appelée nulle part** ;
- le plafond d'engagement d'un **profil** (`plafondEngagementFcfa`) est enregistré mais **contrôlé nulle part** :
  aucun module n'empêche aujourd'hui un engagement au-delà du plafond de celui qui l'engage.

Depuis #227, seule la délégation totale sans plafond est acceptée. Les délégations limitées déjà enregistrées
sont signalées « Transmet tous les droits du poste ».

Ce que disent les textes de la SODEPA :

| Source | Contenu utile |
|---|---|
| Statut du personnel, art. 30 | L'intérimaire est désigné **sur acte du Directeur Général** pour remplacer un agent empêché, pendant une période donnée, dans une fonction déterminée. |
| Statut du personnel, art. 31 (3) | **Durée maximale de l'intérim : six mois.** |
| Statut du personnel, art. 31-32 | Prime d'intérim à partir d'un mois ; avantages du poste à partir de 30 jours (sujet paie, hors de cette story). |
| Cahier des charges, module 9 « Gestion des signataires » | Délégations de signature, **plafonds de signature**, validation hiérarchique, signatures multiples, historique des habilitations, gestion des remplacements. |
| Cahier des charges (budget, achats) | Validation des engagements et des achats « selon les niveaux de délégation ». |
| Procédure financière, règles bancaires | Retraits et virements en **co-signature** : DG avec le DAF, le SDBFM ou le CSFR ; en unité, Directeur d'unité avec le CSAFC. |
| Procédures comptables, rôles | « DG/DUO : validation des opérations relevant de ses délégations et compétences. » |

Deux notions semblent coexister : l'**intérim** (remplacement complet d'un agent, acte du DG, six mois au plus),
qui correspond à la délégation totale, et la **délégation de signature** (un domaine, un plafond), qui correspond
aux types limités. La question Q1 vérifie cette lecture.

## Récit

**En tant que** Directeur Général (ou toute autorité qui délègue), **je veux** qu'une délégation ne transmette au
délégataire que les actions de son type, dans la limite de son plafond, **afin qu'**une délégation « RH congés »
ne permette pas de valider un budget, et qu'un plafond de 5 M FCFA empêche réellement d'engager davantage.

## Règles de gestion

| Règle | Énoncé |
|---|---|
| RG-HAB-012 | **Référentiel des types de délégation**, paramétrable : code, libellé, **domaines de permissions transmissibles** (ceux du catalogue `DomainePermission` : Budget, Achats & marchés, Personnel, Paie…), et en option des permissions exclues. Il se modifie par **maker-checker**. Le type « Totale » couvre tous les domaines. *(Décision « tout paramétrable » du module RH.)* |
| RG-HAB-013 | Le délégataire reçoit les permissions **du poste du délégant** qui appartiennent aux domaines du type, **jamais davantage** que le délégant lui-même. Une permission absente du poste du délégant n'est pas transmise, même si le type la couvre. |
| RG-HAB-014 | Le **plafond** de la délégation borne les opérations à montant que le délégataire fait **par délégation** : une opération au-delà est refusée, avec le plafond dans le message. Le plafond retenu est le plus bas entre celui de la délégation et celui du profil du poste délégué. *(Portée : par opération, par cumul ou sur la durée → Q4.)* |
| RG-HAB-015 | Sans plafond, la délégation n'est bornée que par les droits et plafonds du poste du délégant. |
| RG-HAB-016 | Le contrôle de séparation des tâches (SoD) ne compte que les permissions **réellement transmises** au délégataire, et non tout le poste du délégant. |
| RG-HAB-017 | Une action faite par délégation est **tracée « au nom de »** le délégant : le journal garde le délégataire (qui agit) et le délégant (pour qui). *(Proposition.)* |
| RG-HAB-018 | Une délégation **ne se sous-délègue pas** : un délégataire ne peut pas déléguer ce qu'il reçoit par délégation. *(Proposition → Q5.)* |
| RG-HAB-019 | La durée d'une délégation totale (intérim) ne dépasse pas **six mois** (statut, art. 31 (3)). *(Proposition → Q6 pour les délégations limitées.)* |
| RG-HAB-020 | La délégation est créée par maker-checker (inchangé) ; la pièce qui la fonde (décision du DG, note de service) est **jointe et archivée** dans la GED. *(Proposition → Q7.)* |
| RG-HAB-021 | Pendant la délégation, le délégant **garde** ses droits. *(Proposition → Q8.)* |

## Scénarios

```gherkin
Fonctionnalité: Délégation restreinte par type et plafond

Contexte:
  Étant donné le référentiel des types de délégation :
    | Type             | Domaines transmis              |
    | Totale           | tous                           |
    | Budgétaire seule | Budget                         |
    | RH congés        | Personnel (absences et congés) |
    | Achats           | Achats & marchés               |
  Et le poste « Directeur Administratif et Financier », dont les profils portent des droits Budget, Achats & marchés et Personnel

Scénario: Une délégation RH congés ne transmet que le domaine Personnel
  Étant donné une délégation « RH congés » du DAF à Mme Fotso, du 01/12/2026 au 31/12/2026
  Quand Mme Fotso se connecte le 10/12/2026
  Alors elle peut valider une demande de congé du service du DAF
  Mais elle ne peut ni valider une ligne budgétaire ni approuver un bon de commande

Scénario: Jamais plus que le délégant
  Étant donné une délégation « Totale » du Chef Service Budget à M. Nkolo
  Alors M. Nkolo reçoit les permissions du poste « Chef Service Budget »
  Et aucune permission que ce poste ne porte pas

Scénario: Le plafond borne l'engagement fait par délégation
  Étant donné une délégation « Budgétaire seule » du DAF à Mme Fotso, plafonnée à 5 000 000 FCFA
  Quand Mme Fotso engage 4 000 000 FCFA sur une ligne du budget de la Direction Générale
  Alors l'engagement est accepté et tracé « par Mme Fotso, au nom du DAF »
  Quand Mme Fotso engage 6 000 000 FCFA
  Alors l'engagement est refusé avec le message « Montant supérieur au plafond de votre délégation (5 000 000 FCFA) »

Scénario: Le contrôle SoD ne compte que ce qui est transmis
  Étant donné une règle SoD bloquante entre « initier un paiement » et « valider un paiement »
  Et Mme Fotso, dont le poste peut initier un paiement
  Quand une délégation « RH congés » lui est donnée par un délégant qui peut valider un paiement
  Alors la délégation est acceptée, car elle ne transmet pas « valider un paiement »

Scénario: Pas de sous-délégation
  Étant donné une délégation « Totale » du DAF à Mme Fotso
  Quand Mme Fotso délègue à M. Nkolo
  Alors seuls les droits de son propre poste peuvent être délégués, pas ceux reçus du DAF

Scénario: Modifier le référentiel des types
  Quand un administrateur retire le domaine « Achats & marchés » du type « Budgétaire seule »
  Alors une demande est soumise au maker-checker
  Et, une fois validée par un autre administrateur, les délégataires de ce type perdent les droits Achats & marchés
```

## Questions pour la SODEPA

| N° | Question | Ce que l'équipe propose à défaut |
|---|---|---|
| Q1 | Distinguez-vous l'**intérim** (remplacement complet, acte du DG) et la **délégation de signature** (un domaine, un plafond) ? Une même personne peut-elle avoir les deux en même temps ? | Oui aux deux : l'intérim est la délégation « Totale », la délégation de signature est un type limité. |
| Q2 | Quels **types de délégation** pratiquez-vous réellement ? Les quatre actuels (Totale, Budgétaire seule, RH congés, Achats) conviennent-ils, et en faut-il d'autres (trésorerie et signature bancaire, paie, cheptel) ? | Les quatre, plus « Trésorerie », dans un référentiel que vous pourrez compléter vous-mêmes. |
| Q3 | Pour chaque type, **quelles actions** le délégataire peut-il faire : préparer, valider, signer ? Par exemple, un délégataire « Budgétaire seule » peut-il viser, engager et ordonnancer, ou seulement viser ? | Tout ce que le poste du délégant fait dans le domaine du type. |
| Q4 | Le **plafond** porte-t-il sur **chaque opération**, sur un **cumul** (par jour, par mois) ou sur la **durée** de la délégation ? Quelles opérations vise-t-il : engagement, bon de commande, paiement, approvisionnement de régie ? | Par opération, sur les engagements, bons de commande et paiements. |
| Q5 | Une délégation peut-elle être **sous-déléguée** (le délégataire délègue à son tour) ? | Non. |
| Q6 | Une **durée maximale** s'applique-t-elle aux délégations limitées, comme les six mois de l'intérim ? | Six mois pour toutes. |
| Q7 | Quelle **pièce** fonde une délégation (décision du DG, note de service, simple courrier) ? Doit-elle être jointe à la demande dans l'ERP ? | Pièce obligatoire, archivée dans la GED. |
| Q8 | Pendant la délégation, le **délégant** garde-t-il ses droits (il peut encore valider), ou sont-ils suspendus ? | Il les garde. |
| Q9 | Qui peut **créer** une délégation : le délégant lui-même, son supérieur, le DG seulement, la Cellule Informatique sur instruction ? | Le DG ou la Cellule Informatique sur instruction, avec validation par un second administrateur. |
| Q10 | La **co-signature bancaire** (DG avec le DAF, le SDBFM ou le CSFR) se délègue-t-elle ? Si oui, à qui ? | Hors de cette story : elle relève du module « Gestion des signataires ». |

## Écrans

- **Paramètres → Types de délégation** (nouveau) : liste des types, domaines transmis par type, permissions
  exclues ; création et modification par maker-checker, avec file des demandes.
- **Organigramme → Délégations** : le formulaire reprend le choix du type (retiré par #227) et le plafond. Il
  affiche, avant envoi, la liste des droits qui seront réellement transmis (intersection du poste du délégant et
  du type), et la pièce justificative.
- **Fiche d'un compte → Habilitations** : les droits reçus par délégation sont regroupés sous « Par délégation de
  X, jusqu'au JJ/MM/AAAA », avec le plafond.

## Données existantes

- Les délégations limitées enregistrées avant #227 restent en base et signalées. À la mise en service de cette
  story, elles prennent la portée de leur type selon le référentiel, sans reprise de données.
- Le type `TOTALE` garde son code ; les autres codes deviennent des entrées du référentiel.

## Hors périmètre

- La **co-signature** et les signataires bancaires (cahier des charges, module 9), sauf réponse contraire à Q10.
- La **prime d'intérim** et les avantages du poste (statut, art. 31-32) : module Paie.
- Le **routage** des approbations de workflow vers le délégataire, aujourd'hui code mort
  (`resoudreApprobateurActuel`) : à décider. Le supprimer, ou le brancher sur les circuits de validation.

## Définition de terminé

- Règles RG-HAB-012 à RG-HAB-021 couvertes par des tests unitaires et un test d'intégration (calcul des droits
  d'un délégataire, refus au-delà du plafond, contrôle SoD).
- Essai réel sur l'API : une délégation « RH congés » ne donne pas accès au budget ; un engagement au-delà du
  plafond est refusé.
- Front : référentiel des types, formulaire de délégation avec aperçu des droits transmis.
- Le signalement « Transmet tous les droits du poste » de #227 disparaît.

## Impacts techniques (pour l'implémentation)

- **Calcul des droits** : `UserManagementEngine` et `IamGouvernanceService.codesProfilsDesPostesOccupes`
  ajoutent aujourd'hui les *postes* du délégant. Ils doivent ajouter, par délégation, les *permissions* du poste
  filtrées par le type. Le cache d'autorisation est invalidé à chaque changement du référentiel.
- **Plafond** : aucun contrôle de plafond n'existe, même celui des profils. Il faut un service qui donne le
  plafond applicable à un acteur pour une opération (profil du poste, délégation en cours). L'exécution
  budgétaire (`ExecutionBudgetaire`) l'appelle à l'engagement, les achats et la trésorerie à leurs opérations.
- **Traçabilité « au nom de »** : l'action doit savoir si elle est faite par délégation. Soit l'utilisateur
  choisit « agir au nom de », soit le système retient la délégation qui fonde la permission utilisée.
- **Référentiel** : nouvelle table et changelog Liquibase, nouveau nom dans `MakerCheckerEntityName`, cas dans
  `WorkflowCompletionOrchestrator`, permissions de lecture et d'écriture (reportées dans `APP_PERMISSIONS` du front),
  règles de débit.
- **Dérogations** : une dérogation (`DerogationPermissionEntity`) donne déjà des permissions nommées, pour une
  durée. Vérifier avec la SODEPA qu'une délégation limitée ne fait pas double emploi avec elle.
