# Matrice de traçabilité — module Gestion budgétaire

Écrite par `campagne/budget/traceabilite.py` d'après les scénarios des stories et les derniers résultats. Ne pas la modifier à la main.

- Scénarios : **184**, dont **184** prouvés par au moins un cas réussi.
- Cas joués : **334**, dont 334 réussis.

## Scénarios

### US-BUD-101 — Créer un exercice budgétaire

| Scénario | Cas | Résultat |
|---|---|---|
| Création d'un exercice | TST-BUD-101-01 | Réussi |
| Exercice en double | TST-BUD-101-02 | Réussi |

Cas supplémentaires : TST-BUD-101-03, TST-BUD-101-04, TST-BUD-101-05, TST-BUD-101-06, TST-BUD-101-07.

### US-BUD-102 — Enregistrer l'approbation du Conseil d'Administration

| Scénario | Cas | Résultat |
|---|---|---|
| Approbation enregistrée | TST-BUD-102-05 | Réussi |
| Résolution manquante | TST-BUD-102-02 | Réussi |

Cas supplémentaires : TST-BUD-102-01, TST-BUD-102-03, TST-BUD-102-04.

### US-BUD-103 — Rendre le budget exécutoire

| Scénario | Cas | Résultat |
|---|---|---|
| Décision exécutoire | TST-BUD-103-03 | Réussi |
| Une seule version exécutoire | TST-BUD-103-04 | Réussi |
| Pas d'engagement avant la décision | TST-BUD-103-01 | Réussi |

Cas supplémentaires : TST-BUD-103-02.

### US-BUD-104 — Gérer les programmes et les actions

| Scénario | Cas | Résultat |
|---|---|---|
| Création d'un programme | TST-BUD-104-01 | Réussi |
| Action rattachée à un programme | TST-BUD-104-02 | Réussi |
| Code en double | TST-BUD-104-03 | Réussi |
| Désactivation d'un élément utilisé | TST-BUD-104-05, TST-BUD-104-06 | Réussi |

Cas supplémentaires : TST-BUD-104-04.

### US-BUD-105 — Gérer les activités et les tâches avec leurs indicateurs

| Scénario | Cas | Résultat |
|---|---|---|
| Tâche avec indicateur | TST-BUD-105-01 | Réussi |
| Rattachement impossible au mauvais niveau | TST-BUD-105-02 | Réussi |

Cas supplémentaires : TST-BUD-105-03, TST-BUD-105-04.

### US-BUD-106 — Importer et versionner le plan de codification

| Scénario | Cas | Résultat |
|---|---|---|
| Import d'un plan valide | TST-BUD-106-01, TST-BUD-106-02 | Réussi |
| Fichier en erreur | TST-BUD-106-03 | Réussi |
| Historique | TST-BUD-106-05 | Réussi |

Cas supplémentaires : TST-BUD-106-04.

### US-BUD-107 — Déclarer les structures budgétaires

| Scénario | Cas | Résultat |
|---|---|---|
| Direction Générale | TST-BUD-107-01 | Réussi |
| Unité opérationnelle | TST-BUD-107-02 | Réussi |
| Unité inexistante | TST-BUD-107-03 | Réussi |

Cas supplémentaires : TST-BUD-107-04, TST-BUD-107-05.

### US-BUD-108 — Gérer les natures et les sources de financement

| Scénario | Cas | Résultat |
|---|---|---|
| Nature de produits | TST-BUD-108-01 | Réussi |
| Compte inconnu | TST-BUD-108-02 | Réussi |

Cas supplémentaires : TST-BUD-108-03, TST-BUD-108-04, TST-BUD-108-05, TST-BUD-108-06.

### US-BUD-109 — Créer et consulter les lignes budgétaires

| Scénario | Cas | Résultat |
|---|---|---|
| Création d'une ligne | TST-BUD-109-01 | Réussi |
| Ligne en double | TST-BUD-109-02 | Réussi |
| Lecture d'une ligne | TST-BUD-109-08 | Réussi |
| Ligne verrouillée | TST-BUD-109-07 | Réussi |

Cas supplémentaires : TST-BUD-109-03, TST-BUD-109-04, TST-BUD-109-05, TST-BUD-109-06.

### US-BUD-110 — Consulter le budget par axe

| Scénario | Cas | Résultat |
|---|---|---|
| Totaux par programme | TST-BUD-110-01 | Réussi |
| Périmètre | TST-BUD-110-02 | Réussi |

Cas supplémentaires : TST-BUD-110-03.

### US-BUD-111 — Importer le budget approuvé depuis Excel

| Scénario | Cas | Résultat |
|---|---|---|
| Import valide | TST-BUD-111-01, TST-BUD-111-07 | Réussi |
| Un code inconnu bloque tout l'import | TST-BUD-111-02 | Réussi |
| Doublons dans le fichier | TST-BUD-111-03 | Réussi |
| Montants | TST-BUD-111-04 | Réussi |

Cas supplémentaires : TST-BUD-111-05, TST-BUD-111-06, TST-BUD-111-08.

### US-BUD-112 — Gérer la table des seuils et paramètres

| Scénario | Cas | Résultat |
|---|---|---|
| Valeurs initiales | TST-BUD-112-01 | Réussi |
| Nouvelle valeur datée | TST-BUD-112-03 | Réussi |
| Table partagée | TST-BUD-112-07 | Réussi |

Cas supplémentaires : TST-BUD-112-02, TST-BUD-112-04, TST-BUD-112-05, TST-BUD-112-06.

### US-BUD-113 — Tenir le journal des mouvements et un disponible sûr

| Scénario | Cas | Résultat |
|---|---|---|
| Montants issus des mouvements | TST-BUD-113-01 | Réussi |
| Opérations simultanées | TST-BUD-113-02, TST-BUD-J-01 ; ExecutionBudgetaireIntegrationTest | Réussi |
| Rejeu | TST-BUD-240-01, TST-BUD-J-09 ; ExecutionBudgetaireIntegrationTest | Réussi |
| Immuabilité | TST-BUD-113-03 ; ExecutionBudgetaireIntegrationTest | Réussi |

### US-BUD-114 — Consulter l'historique d'une ligne

| Scénario | Cas | Résultat |
|---|---|---|
| Historique | TST-BUD-114-01 | Réussi |

Cas supplémentaires : TST-BUD-114-02.

### US-BUD-115 — Profils budgétaires et périmètre par structure

| Scénario | Cas | Résultat |
|---|---|---|
| Action non autorisée | TST-BUD-115-01 | Réussi |
| Périmètre d'une unité | TST-BUD-115-02 | Réussi |
| Vue globale | TST-BUD-115-03 | Réussi |
| Identité | TST-BUD-115-04 | Réussi |

### US-BUD-201 — Viser une demande et mettre le crédit de côté

| Scénario | Cas | Résultat |
|---|---|---|
| Visa accordé | TST-BUD-201-01 | Réussi |
| Crédit insuffisant | TST-BUD-201-02 | Réussi |
| Mauvais sens de ligne | TST-BUD-201-04 | Réussi |
| Auteur de la demande | TST-BUD-201-05 | Réussi |

Cas supplémentaires : TST-BUD-201-03, TST-BUD-201-06, TST-BUD-201-07, TST-BUD-201-08, TST-BUD-201-09.

### US-BUD-202 — Libérer une mise de côté

| Scénario | Cas | Résultat |
|---|---|---|
| Demande abandonnée | TST-BUD-202-01, TST-BUD-202-02 | Réussi |
| Demandes visées anciennes | TST-BUD-202-03 | Réussi |

### US-BUD-203 — Établir un bon d'engagement à partir d'un visa

| Scénario | Cas | Résultat |
|---|---|---|
| Offre inférieure à l'estimation | TST-BUD-203-01 | Réussi |
| Offre supérieure à l'estimation, crédit suffisant | TST-BUD-203-02 | Réussi |
| Offre supérieure, crédit insuffisant | TST-BUD-203-03 | Réussi |
| Numéro attribué par le système | TST-BUD-203-04, TST-BUD-J-06 | Réussi |

Cas supplémentaires : TST-BUD-203-05.

### US-BUD-204 — Établir un bon d'engagement sans visa préalable

| Scénario | Cas | Résultat |
|---|---|---|
| Bail sur deux lignes | TST-BUD-204-01 | Réussi |
| Pièce d'origine obligatoire | TST-BUD-204-03 | Réussi |

Cas supplémentaires : TST-BUD-204-02, TST-BUD-204-04, TST-BUD-204-05.

### US-BUD-205 — Déterminer la tranche, le support et les pièces exigées

| Scénario | Cas | Résultat |
|---|---|---|
| Support selon le montant TTC | TST-BUD-205-01 | Réussi |
| Pièces exigées | TST-BUD-205-03, TST-BUD-205-04 | Réussi |
| Lettre commande demandée par une unité | TST-BUD-205-05 | Réussi |

Cas supplémentaires : TST-BUD-205-02.

### US-BUD-206 — Contrôle a priori des pièces

| Scénario | Cas | Résultat |
|---|---|---|
| Contrôle complet | TST-BUD-206-01 | Réussi |
| Liste paramétrable | TST-BUD-206-02 | Réussi |

### US-BUD-207 — Circuit de signature à la Direction Générale

| Scénario | Cas | Résultat |
|---|---|---|
| Circuit complet | TST-BUD-207-02 | Réussi |
| Ordre imposé | TST-BUD-207-01 | Réussi |
| Une personne, une étape | TST-BUD-207-04 | Réussi |
| Signature électronique | TST-BUD-207-02, TST-BUD-207-03 | Réussi |

### US-BUD-208 — Circuit de signature en unité

| Scénario | Cas | Résultat |
|---|---|---|
| Signature du DUO | TST-BUD-208-01 | Réussi |
| DUO d'une autre unité | TST-BUD-208-02 | Réussi |

Cas supplémentaires : TST-BUD-208-03.

### US-BUD-209 — Refuser un bon d'engagement

| Scénario | Cas | Résultat |
|---|---|---|
| Refus motivé | TST-BUD-209-01 | Réussi |
| Motif obligatoire | TST-BUD-209-01 | Réussi |

Cas supplémentaires : TST-BUD-209-02.

### US-BUD-210 — Éditer et archiver le bon d'engagement et le bon de commande

| Scénario | Cas | Résultat |
|---|---|---|
| Édition | TST-BUD-210-01 | Réussi |
| BE non signé | TST-BUD-210-02 | Réussi |

### US-BUD-211 — Générer le bon de commande et le transmettre aux Marchés

| Scénario | Cas | Résultat |
|---|---|---|
| BC généré | TST-BUD-211-01 | Réussi |
| Pas de BC sous 500 000 | TST-BUD-211-02 | Réussi |

### US-BUD-212 — Engager une lettre commande ou un marché

| Scénario | Cas | Résultat |
|---|---|---|
| Marché sur deux exercices | TST-BUD-212-01 | Réussi |

Cas supplémentaires : TST-BUD-212-02, TST-BUD-212-03, TST-BUD-212-04.

### US-BUD-213 — Annuler ou réduire un bon d'engagement

| Scénario | Cas | Résultat |
|---|---|---|
| Annulation | TST-BUD-213-01 | Réussi |
| Bon de commande expiré | TST-BUD-213-04 | Réussi |
| BE liquidé | TST-BUD-213-02 | Réussi |

Cas supplémentaires : TST-BUD-213-03.

### US-BUD-214 — Liquider un bon d'engagement

| Scénario | Cas | Résultat |
|---|---|---|
| Liquidation totale | TST-BUD-214-01 | Réussi |
| Liquidation partielle puis définitive | TST-BUD-214-02 | Réussi |
| BE non signé | TST-BUD-214-03 | Réussi |
| Pièces manquantes | TST-BUD-214-04 | Réussi |

Cas supplémentaires : TST-BUD-214-05.

### US-BUD-215 — Facture supérieure au bon d'engagement

| Scénario | Cas | Résultat |
|---|---|---|
| Écart couvert | TST-BUD-215-01 | Réussi |
| Écart non couvert | TST-BUD-215-02 | Réussi |

### US-BUD-216 — Constater un paiement

| Scénario | Cas | Résultat |
|---|---|---|
| Paiement | TST-BUD-216-01 | Réussi |
| Paiement en double | TST-BUD-216-02, TST-BUD-J-09 | Réussi |
| Paiement supérieur au liquidé | TST-BUD-216-03 | Réussi |

Cas supplémentaires : TST-BUD-216-04.

### US-BUD-217 — Engager une mission

| Scénario | Cas | Résultat |
|---|---|---|
| Mission avec avance | TST-BUD-217-01, TST-BUD-217-02 | Réussi |
| Pas de crédit, pas d'avance | TST-BUD-217-03 | Réussi |

### US-BUD-218 — Engager une réparation de véhicule

| Scénario | Cas | Résultat |
|---|---|---|
| Réparation de 650 000 | TST-BUD-218-01 | Réussi |
| Réparation de 300 000 | TST-BUD-218-02 | Réussi |

Cas supplémentaires : TST-BUD-218-03.

### US-BUD-219 — Engager une étude ou un consultant

| Scénario | Cas | Résultat |
|---|---|---|
| Étude | TST-BUD-219-01 | Réussi |

### US-BUD-220 — Engager une formation, une foire ou des frais d'obsèques

| Scénario | Cas | Résultat |
|---|---|---|
| Foire | TST-BUD-220-01 | Réussi |
| Obsèques | TST-BUD-220-02 | Réussi |

### US-BUD-221 — Engager la paie du mois

| Scénario | Cas | Résultat |
|---|---|---|
| Paie engagée | TST-BUD-221-01 | Réussi |
| Ligne insuffisante | TST-BUD-221-03 | Réussi |
| Pas de double engagement | TST-BUD-221-02 | Réussi |

Cas supplémentaires : TST-BUD-221-04.

### US-BUD-222 — Caisse B : engager le réapprovisionnement et imputer les dépenses

| Scénario | Cas | Résultat |
|---|---|---|
| Réapprovisionnement | TST-BUD-222-01 | Réussi |
| Plafond | TST-BUD-222-02, TST-BUD-J-12 | Réussi |
| Justification | TST-BUD-222-03, TST-BUD-222-04 | Réussi |

### US-BUD-223 — Régime transitoire avant la décision exécutoire

| Scénario | Cas | Résultat |
|---|---|---|
| Salaires de janvier | TST-BUD-223-02 | Réussi |
| Dépense non obligatoire | TST-BUD-223-03 | Réussi |
| Reprise | TST-BUD-223-05 | Réussi |

Cas supplémentaires : TST-BUD-223-01, TST-BUD-223-04.

### US-BUD-224 — Situation d'exécution en temps réel

| Scénario | Cas | Résultat |
|---|---|---|
| Regroupements | TST-BUD-224-01 | Réussi |
| Temps réel | TST-BUD-224-02 | Réussi |
| Taux | TST-BUD-224-02 | Réussi |
| Export | TST-BUD-224-03 | Réussi |

Cas supplémentaires : TST-BUD-224-04.

### US-BUD-225 — Alertes de consommation

| Scénario | Cas | Résultat |
|---|---|---|
| Seuil de 80 % | TST-BUD-225-01 | Réussi |

### US-BUD-240 — Contrat d'opérations pour les autres modules

| Scénario | Cas | Résultat |
|---|---|---|
| Appel idempotent | TST-BUD-240-01 ; ExecutionBudgetaireIntegrationTest | Réussi |
| Refus lisible | TST-BUD-242-03, TST-BUD-201-02 ; ExecutionBudgetaireIntegrationTest | Réussi |
| Pas d'effet de bord | TST-BUD-241-06, TST-BUD-243-04 | Réussi |

### US-BUD-241 — Brancher la demande d'acquisition sur le visa budgétaire

| Scénario | Cas | Résultat |
|---|---|---|
| Ligne choisie | TST-BUD-241-01 | Réussi |
| Plus de crédit déclaré d'office | TST-BUD-241-02 | Réussi |

Cas supplémentaires : TST-BUD-241-03, TST-BUD-241-04, TST-BUD-241-05, TST-BUD-241-06.

### US-BUD-242 — Brancher l'attribution et la réception des achats

| Scénario | Cas | Résultat |
|---|---|---|
| Du dossier d'achat au BE | TST-BUD-242-02, TST-BUD-242-04 | Réussi |
| Réception | TST-BUD-242-06, TST-BUD-242-07 | Réussi |

Cas supplémentaires : TST-BUD-242-01, TST-BUD-242-03, TST-BUD-242-05, TST-BUD-242-08, TST-BUD-242-09.

### US-BUD-243 — Brancher la Trésorerie et la Comptabilité

| Scénario | Cas | Résultat |
|---|---|---|
| Réalisé issu de la liquidation | TST-BUD-243-01 | Réussi |
| Budget indisponible | TST-BUD-243-04 | Réussi |

Cas supplémentaires : TST-BUD-243-02, TST-BUD-243-03.

### US-BUD-301 — Demander une réallocation

| Scénario | Cas | Résultat |
|---|---|---|
| Demande complète | TST-BUD-301-01 | Réussi |
| Rubrique manquante | TST-BUD-301-02 | Réussi |
| Même ligne | TST-BUD-301-03 | Réussi |

Cas supplémentaires : TST-BUD-301-04.

### US-BUD-302 — Analyser la demande et produire la note technique

| Scénario | Cas | Résultat |
|---|---|---|
| Contrôle du disponible | TST-BUD-302-01 | Réussi |
| Prélèvement sur des crédits engagés | TST-BUD-302-02 | Réussi |
| Note jointe | TST-BUD-302-03 | Réussi |

### US-BUD-303 — Classer la réallocation par la table de décision

| Scénario | Cas | Résultat |
|---|---|---|
| Valeurs initiales de la table | TST-BUD-303-01 | Réussi |
| Cumul sur l'exercice | TST-BUD-303-03 | Réussi |
| Table modifiée | TST-BUD-303-04 | Réussi |

Cas supplémentaires : TST-BUD-303-02.

### US-BUD-304 — Faire suivre le circuit de décision

| Scénario | Cas | Résultat |
|---|---|---|
| Niveau 1 | TST-BUD-304-01 | Réussi |
| Niveau 2 avec avis du comité | TST-BUD-304-02 | Réussi |
| Délai du comité | TST-BUD-304-03 | Réussi |
| Complément demandé | TST-BUD-304-04 | Réussi |
| Aucune dépense avant décision | TST-BUD-304-05 | Réussi |

Cas supplémentaires : TST-BUD-304-06.

### US-BUD-305 — Enregistrer la décision du DG et la résolution du CA

| Scénario | Cas | Résultat |
|---|---|---|
| Décision du DG | TST-BUD-305-01 | Réussi |
| Niveau 3 | TST-BUD-305-02 | Réussi |

Cas supplémentaires : TST-BUD-305-03.

### US-BUD-306 — Mesure conservatoire d'urgence

| Scénario | Cas | Résultat |
|---|---|---|
| Urgence vétérinaire | TST-BUD-306-01 | Réussi |
| Justification obligatoire | TST-BUD-306-01 | Réussi |
| Réservée au DG | TST-BUD-306-01 | Réussi |
| Suivi de la régularisation | TST-BUD-306-01 | Réussi |

Cas supplémentaires : TST-BUD-306-02.

### US-BUD-307 — Exécuter la réallocation

| Scénario | Cas | Résultat |
|---|---|---|
| Exécution | TST-BUD-307-01 | Réussi |
| Disponible changé entre-temps | TST-BUD-307-02 | Réussi |
| Tableau type | TST-BUD-307-03 | Réussi |

Cas supplémentaires : TST-BUD-307-04.

### US-BUD-308 — Consulter les réallocations de l'exercice

| Scénario | Cas | Résultat |
|---|---|---|
| État consolidé | TST-BUD-308-01 | Réussi |
| Modifications répétées | TST-BUD-308-03 | Réussi |

Cas supplémentaires : TST-BUD-308-02.

### US-BUD-309 — Enregistrer la saisine des tutelles

| Scénario | Cas | Résultat |
|---|---|---|
| Saisine | TST-BUD-309-01 | Réussi |

### US-BUD-401 — Imputer les encaissements sur les lignes de produits

| Scénario | Cas | Résultat |
|---|---|---|
| Vente de bovins | TST-BUD-401-01 | Réussi |
| Jamais bloquée | TST-BUD-401-03 | Réussi |
| Nature inconnue | TST-BUD-401-04 | Réussi |

Cas supplémentaires : TST-BUD-401-02, TST-BUD-401-05, TST-BUD-401-06, TST-BUD-401-07, TST-BUD-401-08, TST-BUD-401-09.

### US-BUD-402 — Fiche de suivi mensuelle des recettes et rapprochement

| Scénario | Cas | Résultat |
|---|---|---|
| Fiche mensuelle | TST-BUD-402-01 | Réussi |
| Rapprochement | TST-BUD-402-02 | Réussi |

### US-BUD-403 — Expliquer les dépassements et les économies

| Scénario | Cas | Résultat |
|---|---|---|
| Liste des écarts à expliquer | TST-BUD-403-01 | Réussi |
| Rapport incomplet | TST-BUD-404-03 | Réussi |

Cas supplémentaires : TST-BUD-403-02, TST-BUD-403-03.

### US-BUD-404 — Rapport mensuel d'une unité, le 5

| Scénario | Cas | Résultat |
|---|---|---|
| Génération automatique | TST-BUD-404-01 | Réussi |
| Échéance | TST-BUD-404-04 | Réussi |
| Formats | TST-BUD-404-02, TST-BUD-404-03 | Réussi |

### US-BUD-405 — Rapport mensuel de la SODEPA, le 10

| Scénario | Cas | Résultat |
|---|---|---|
| Consolidation | TST-BUD-405-01 | Réussi |
| Rapport d'une unité manquant | TST-BUD-405-01 | Réussi |

Cas supplémentaires : TST-BUD-405-02, TST-BUD-405-03.

### US-BUD-406 — Rapport trimestriel de performance

| Scénario | Cas | Résultat |
|---|---|---|
| Indicateurs | TST-BUD-406-02 | Réussi |
| Valeur non saisie | TST-BUD-406-01 | Réussi |

Cas supplémentaires : TST-BUD-406-03, TST-BUD-406-04.

### US-BUD-407 — Clore un exercice

| Scénario | Cas | Résultat |
|---|---|---|
| État des restes | TST-BUD-407-01 | Réussi |
| Clôture | TST-BUD-407-03, TST-BUD-407-04, TST-BUD-J-17 | Réussi |
| Restes non traités | TST-BUD-407-02 | Réussi |

### US-BUD-408 — Reporter les engagements non liquidés

| Scénario | Cas | Résultat |
|---|---|---|
| Report décidé | TST-BUD-408-01, TST-BUD-408-02 | Réussi |
| Ligne 2028 absente | TST-BUD-408-03 | Réussi |
| Crédits non consommés | TST-BUD-408-05 | Réussi |

Cas supplémentaires : TST-BUD-408-04.

### US-BUD-501 — Ouvrir la campagne et diffuser la lettre-circulaire

| Scénario | Cas | Résultat |
|---|---|---|
| Lancement | TST-BUD-501-01, TST-BUD-501-03 | Réussi |
| Échéances modifiables | TST-BUD-501-04 | Réussi |

Cas supplémentaires : TST-BUD-501-02.

### US-BUD-502 — Suivre le chronogramme de la campagne

| Scénario | Cas | Résultat |
|---|---|---|
| Étape en retard | TST-BUD-502-01 | Réussi |
| Vue d'ensemble | TST-BUD-502-02 | Réussi |

### US-BUD-503 — Constituer le groupe de travail et tenir ses réunions

| Scénario | Cas | Résultat |
|---|---|---|
| Création du groupe | TST-BUD-503-02 | Réussi |
| Réunion | TST-BUD-503-03 | Réussi |

Cas supplémentaires : TST-BUD-503-01.

### US-BUD-504 — Produire le rapport d'évaluation de l'exécution

| Scénario | Cas | Résultat |
|---|---|---|
| Pré-remplissage | TST-BUD-504-01 | Réussi |

### US-BUD-505 — Réviser le CDMT de mon programme

| Scénario | Cas | Résultat |
|---|---|---|
| Révision | TST-BUD-505-01 | Réussi |
| Validation par le groupe de travail | TST-BUD-505-02 | Réussi |

Cas supplémentaires : TST-BUD-505-03.

### US-BUD-506 — Élaborer le projet de performance de mon programme

| Scénario | Cas | Résultat |
|---|---|---|
| Saisie | TST-BUD-506-01 | Réussi |

### US-BUD-507 — Décliner les activités en tâches et les budgétiser

| Scénario | Cas | Résultat |
|---|---|---|
| Budgétisation d'une tâche | TST-BUD-507-02 | Réussi |
| Écart avec le CDMT | TST-BUD-507-03 | Réussi |

Cas supplémentaires : TST-BUD-507-01.

### US-BUD-508 — Préparer l'avant-projet de budget de mon unité

| Scénario | Cas | Résultat |
|---|---|---|
| Quatre volets | TST-BUD-508-01 | Réussi |
| Transmission | TST-BUD-508-02 | Réussi |

Cas supplémentaires : TST-BUD-508-03.

### US-BUD-509 — Partir de l'exécution précédente

| Scénario | Cas | Résultat |
|---|---|---|
| Reprise | TST-BUD-509-01 | Réussi |

### US-BUD-510 — Consolider CDMT, PPA et avant-projets

| Scénario | Cas | Résultat |
|---|---|---|
| Projet de budget consolidé | TST-BUD-510-01 | Réussi |
| Avant-projet manquant | TST-BUD-510-01, TST-BUD-510-02 | Réussi |

### US-BUD-511 — Arbitrer le projet de budget

| Scénario | Cas | Résultat |
|---|---|---|
| Plafonds | TST-BUD-511-01 | Réussi |
| Trace des arbitrages | TST-BUD-511-02 | Réussi |

Cas supplémentaires : TST-BUD-511-03.

### US-BUD-512 — Faire valider, approuver et rendre exécutoire le budget

| Scénario | Cas | Résultat |
|---|---|---|
| Circuit | TST-BUD-512-02, TST-BUD-512-03 | Réussi |
| Retour en arbitrage | TST-BUD-512-01 | Réussi |

### US-BUD-513 — Comparer deux versions du budget

| Scénario | Cas | Résultat |
|---|---|---|
| Comparaison | TST-BUD-513-01 | Réussi |

### US-BUD-514 — Produire les annexes du budget

| Scénario | Cas | Résultat |
|---|---|---|
| Annexes | TST-BUD-514-02 | Réussi |

Cas supplémentaires : TST-BUD-514-01.

## Hypothèses

Si la SODEPA change une de ces règles, seuls les cas cités sont à revoir.

| Hypothèse | Cas |
|---|---|
| H-01 | TST-BUD-104-01, TST-BUD-104-03, TST-BUD-105-01, TST-BUD-106-01, TST-BUD-109-01, TST-BUD-507-01, TST-BUD-507-02 |
| H-02 | TST-BUD-210-01, TST-BUD-305-01, TST-BUD-501-01, TST-BUD-514-01, TST-BUD-514-02 |
| H-03 | TST-BUD-104-01, TST-BUD-106-01, TST-BUD-106-02, TST-BUD-507-01, TST-BUD-507-02 |
| H-04 | TST-BUD-503-01, TST-BUD-503-02, TST-BUD-512-01, TST-BUD-512-02, TST-BUD-512-03, TST-BUD-H-01, TST-BUD-H-02, TST-BUD-H-03, TST-BUD-H-04, TST-BUD-H-05, TST-BUD-H-06, TST-BUD-H-10 |
| H-05 | TST-BUD-501-01, TST-BUD-501-04 |
| H-06 | TST-BUD-103-01, TST-BUD-223-01, TST-BUD-223-02, TST-BUD-223-03, TST-BUD-223-04, TST-BUD-223-05 |
| H-07 | TST-BUD-511-01, TST-BUD-511-02, TST-BUD-511-03, TST-BUD-H-08 |
| H-08 | TST-BUD-203-01, TST-BUD-210-01 |
| H-09 | TST-BUD-204-01 |
| H-10 | TST-BUD-213-01, TST-BUD-213-03, TST-BUD-213-04, TST-BUD-214-01, TST-BUD-214-02 |
| H-11 | TST-BUD-212-01, TST-BUD-212-02, TST-BUD-212-04 |
| H-12 | TST-BUD-207-01, TST-BUD-207-02, TST-BUD-209-01 |
| H-13 | TST-BUD-207-02, TST-BUD-207-03 |
| H-14 | TST-BUD-107-01, TST-BUD-107-02, TST-BUD-205-05, TST-BUD-208-01 |
| H-15 | TST-BUD-401-01, TST-BUD-402-01, TST-BUD-402-02 |
| H-16 | TST-BUD-205-02, TST-BUD-222-01, TST-BUD-222-03, TST-BUD-222-04, TST-BUD-J-12 |
| H-17 | TST-BUD-222-01, TST-BUD-222-02 |
| H-18 | TST-BUD-215-01, TST-BUD-215-02 |
| H-19 | TST-BUD-113-01, TST-BUD-201-01, TST-BUD-202-01, TST-BUD-241-01 |
| H-20 | TST-BUD-221-01, TST-BUD-221-02, TST-BUD-221-03 |
| H-21 | TST-BUD-403-01, TST-BUD-404-01, TST-BUD-404-03, TST-BUD-405-01 |
| H-22 | TST-BUD-303-01, TST-BUD-303-02, TST-BUD-303-04, TST-BUD-304-01, TST-BUD-304-02, TST-BUD-305-01, TST-BUD-305-02 |
| H-23 | TST-BUD-303-01, TST-BUD-303-02, TST-BUD-303-03 |
| H-24 | TST-BUD-306-01, TST-BUD-306-02 |
| H-25 | TST-BUD-302-01, TST-BUD-302-02, TST-BUD-307-01, TST-BUD-307-02, TST-BUD-307-03 |
| H-26 | TST-BUD-304-02, TST-BUD-304-03 |
| H-27 | TST-BUD-309-01 |
| H-28 | TST-BUD-407-01, TST-BUD-407-03, TST-BUD-408-01, TST-BUD-408-02, TST-BUD-408-03, TST-BUD-408-04, TST-BUD-408-05 |
| H-30 | TST-BUD-108-06 |
| H-31 | TST-BUD-H-09 |
