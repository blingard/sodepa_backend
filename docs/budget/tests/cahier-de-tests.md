# Cahier de tests — module Gestion budgétaire

Écrit par `campagne/budget/cahier.py` d'après les derniers résultats. Ne pas le modifier à la main.
Les hypothèses H-nn sont celles du plan de campagne : règles retenues faute de réponse de la SODEPA.

| Série | Objet | Cas | Réussis | Dernier passage |
|---|---|---|---|---|
| B | Référentiels et ouverture du budget | 76 | 76 | 2026-12-29 00:46 |
| C | Dépenses | 57 | 57 | 2026-12-29 00:46 |
| C, suite | Dépenses, suite | 31 | 31 | 2026-12-29 00:47 |
| D | Branchements avec les Achats et la Comptabilité | 21 | 21 | 2026-12-29 00:48 |
| E | Réallocations | 30 | 30 | 2026-12-29 00:48 |
| F | Recettes, rapports, clôture et reports | 34 | 34 | 2026-12-29 00:49 |
| G | Élaboration du budget | 32 | 32 | 2026-12-29 00:49 |
| H | Droits : routes × profils | 11 | 11 | 2026-12-29 00:57 |
| I | Exigences transverses | 11 | 11 | 2026-12-29 00:58 |
| J | Concurrence et rejeu | 17 | 17 | 2026-12-29 00:51 |
| J, suite | Temps de réponse et charge | 6 | 6 | 2026-12-29 00:53 |
| L | Installation | 8 | 8 | 2026-12-28 21:57 |
| K | Écrans | 182 | 182 |  |
| M | Parcours d'écran complets | 9 | 9 |  |
| **Total** | | **525** | **525** | |

## Série B — Référentiels et ouverture du budget

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-101-01 | Création de l'exercice 2027 : demande, validation par un second utilisateur, état et dates |  | Réussi |
| TST-BUD-101-02 | Exercice en double : refus, et le message nomme l'année |  | Réussi |
| TST-BUD-101-03 | Deux demandes en attente pour la même année : la seconde est refusée ; rejetée, la première laisse la place |  | Réussi |
| TST-BUD-101-04 | Années invalides : absente, texte, négative, 1999, 99999 |  | Réussi |
| TST-BUD-101-05 | Quatre yeux : l'auteur ne peut pas valider sa demande, ni par le circuit ni par la route directe |  | Réussi |
| TST-BUD-101-06 | Rejet sans motif : refusé |  | Réussi |
| TST-BUD-101-07 | Sans l'habilitation : 403 pour un compte sans profil, un lecteur et un DUO ; lecture refusée sans profil |  | Réussi |
| TST-BUD-107-01 | Direction Générale : ordonnateur DG, service d'engagement Service du Budget | H-14 | Réussi |
| TST-BUD-107-02 | Ranch de Ndokayo : ordonnateur le DUO, service d'engagement celui du CSAFC | H-14 | Réussi |
| TST-BUD-107-03 | Unité, poste ou service absents de l'organigramme : refus qui nomme le champ |  | Réussi |
| TST-BUD-107-04 | Service d'engagement d'une autre unité, ordonnateur d'une autre unité, structure en double : refus |  | Réussi |
| TST-BUD-107-05 | Modification, désactivation motivée puis réactivation ; le motif est obligatoire |  | Réussi |
| TST-BUD-108-01 | Nature « Ventes de bovins », section produits, sens recette : disponible après validation |  | Réussi |
| TST-BUD-108-02 | Compte inconnu du plan comptable : refus |  | Réussi |
| TST-BUD-108-03 | Section et sens incohérents, champs absents, section inconnue : refus |  | Réussi |
| TST-BUD-108-04 | Compte de la mauvaise classe : une charge sur un compte de produits est refusée |  | Réussi |
| TST-BUD-108-05 | Nature de même libellé : le doublon est signalé |  | Réussi |
| TST-BUD-108-06 | Sources de financement : ressources propres, subvention ; un partenaire exige son bailleur | H-30 | Réussi |
| TST-BUD-104-01 | Création d'un programme avec responsable : maker-checker, puis actif dans l'arbre | H-01, H-03 | Réussi |
| TST-BUD-104-02 | Action rattachée à son programme : elle apparaît sous lui dans l'arbre |  | Réussi |
| TST-BUD-104-03 | Même action une seconde fois sous le même programme : refus | H-01 | Réussi |
| TST-BUD-104-04 | Programme sans responsable ou sans libellé, responsable inconnu, programme rattaché à un parent : refus |  | Réussi |
| TST-BUD-105-01 | Activité avec indicateur et cible, puis tâche : quatre niveaux dans l'arbre | H-01 | Réussi |
| TST-BUD-105-02 | Tâche rattachée à un programme : refus « une tâche se rattache à une activité » |  | Réussi |
| TST-BUD-105-03 | Indicateur sans libellé, cible négative ou absente : refus |  | Réussi |
| TST-BUD-105-04 | Modification d'une activité : rien ne change avant la validation ; sans changement, refus |  | Réussi |
| TST-BUD-104-05 | Désactivation : refusée tant que l'élément a des enfants actifs ; motivée et validée sinon ; réactivable |  | Réussi |
| TST-BUD-106-01 | Import d'un plan modifié : rapport des éléments créés, modifiés et retirés, sans rien charger | H-01, H-03 | Réussi |
| TST-BUD-106-02 | Import validé avec effet au 01/01/2027 : la version n'est active qu'à sa date, par la tâche de nuit | H-03 | Réussi |
| TST-BUD-106-03 | Fichier où une tâche cite une activité inconnue : rien n'est chargé, chaque erreur a sa ligne et sa cause |  | Réussi |
| TST-BUD-106-04 | Référence, date ou document signé manquants ; fichier qui n'est pas un classeur ; classeur vide : refus |  | Réussi |
| TST-BUD-106-05 | Historique : les versions se listent et leurs différences se lisent |  | Réussi |
| TST-BUD-109-01 | Création d'une ligne : ranch × tâche × nature, ressources propres, 10 000 000 | H-01 | Réussi |
| TST-BUD-109-02 | Même structure, même élément, même nature : refus, même avec une autre source |  | Réussi |
| TST-BUD-109-03 | Crédit négatif, décimal, absent, démesuré ou en texte : refus |  | Réussi |
| TST-BUD-109-04 | Imputation au mauvais niveau, dimension inconnue ou retirée, dépense sans source : refus |  | Réussi |
| TST-BUD-109-05 | Modification puis suppression d'une ligne en préparation, par le circuit |  | Réussi |
| TST-BUD-109-06 | Une seule demande en attente par ligne ; un rejet ne change rien |  | Réussi |
| TST-BUD-111-01 | Import valide : aperçu du nombre de lignes et des totaux par section, sans rien créer |  | Réussi |
| TST-BUD-111-02 | Un code inconnu bloque tout l'import : la ligne du fichier et le code sont cités |  | Réussi |
| TST-BUD-111-03 | Doublons dans le fichier : les deux lignes en conflit sont signalées |  | Réussi |
| TST-BUD-111-04 | Montants décimaux, négatifs, nuls, en texte ou absents : une erreur par ligne |  | Réussi |
| TST-BUD-111-05 | Fichier vide, illisible, sans la feuille attendue ou absent : refus lisible, jamais une erreur 500 |  | Réussi |
| TST-BUD-111-06 | Import rejeté par le validateur : aucune ligne créée, la version garde le motif |  | Réussi |
| TST-BUD-111-07 | Import de 640 lignes, 4 250 000 000 en charges et 4 600 000 000 en produits |  | Réussi |
| TST-BUD-111-08 | Second import du même budget : les lignes déjà créées sont signalées, rien n'est créé en double |  | Réussi |
| TST-BUD-102-01 | Approbation d'un exercice sans ligne : refus |  | Réussi |
| TST-BUD-102-02 | Résolution, date ou document manquants : chaque champ est signalé |  | Réussi |
| TST-BUD-102-03 | Date future, date illisible, document qui n'est pas un PDF : refus |  | Réussi |
| TST-BUD-102-04 | Pendant l'attente, les lignes sont figées ; un rejet les libère et laisse l'exercice en préparation |  | Réussi |
| TST-BUD-102-05 | Approbation enregistrée : exercice et version « approuvés CA », résolution archivée dans la GED et relue à l'identique |  | Réussi |
| TST-BUD-103-01 | Pas d'engagement avant la décision : visa refusé « Le budget 2027 n'est pas encore exécutoire » | H-06 | Réussi |
| TST-BUD-103-02 | Seul le DG rend exécutoire ; date antérieure à la résolution ou future, champs absents : refus |  | Réussi |
| TST-BUD-103-03 | Décision exécutoire du 17/12/2026 : ouverture de chaque ligne à son crédit initial, datée de la décision |  | Réussi |
| TST-BUD-103-04 | Une seule version exécutoire : seconde décision, nouvel import ou nouvelle approbation refusés |  | Réussi |
| TST-BUD-109-07 | Ligne verrouillée : modification et suppression refusées, « seule une réallocation modifie un crédit exécutoire » |  | Réussi |
| TST-BUD-104-06 | Élément, nature, source ou structure portés par un exercice exécutoire : désactivation refusée |  | Réussi |
| TST-BUD-113-01 | Ouverture 10 000 000, visa 2 400 000, engagement 2 300 000 : mis de côté 0, engagé 2 300 000, disponible 7 700 000 | H-19 | Réussi |
| TST-BUD-109-08 | Lecture d'une ligne exécutoire : tous ses montants, disponible = ouvert − mis de côté − engagé |  | Réussi |
| TST-BUD-113-02 | Dix demandes simultanées de 600 000 sur 1 000 000 : une seule acceptée, neuf refus 409 avec le disponible restant |  | Réussi |
| TST-BUD-113-03 | Immuabilité : la base refuse de modifier ou supprimer un mouvement et une opération, et aucune route ne le propose |  | Réussi |
| TST-BUD-114-01 | Historique d'une ligne : du plus récent au plus ancien, avec auteur, pièce d'origine et solde |  | Réussi |
| TST-BUD-114-02 | Export de l'historique en Excel et en PDF ; format inconnu refusé |  | Réussi |
| TST-BUD-110-01 | Totaux par programme, structure, nature et source : la somme des lignes, au franc près ; programme dépliable jusqu'à la tâche |  | Réussi |
| TST-BUD-110-02 | Périmètre : le DUO de Ndokayo ne voit que son ranch, en liste, en situation, en totaux et à la fiche |  | Réussi |
| TST-BUD-110-03 | Filtres combinés et exports : mêmes totaux dans l'écran, le classeur et le PDF |  | Réussi |
| TST-BUD-115-01 | Compte sans profil budgétaire : 403 explicite sur l'engagement et sur chaque lecture |  | Réussi |
| TST-BUD-115-02 | CSAFC de Ndokayo sur une ligne de l'abattoir de Yaoundé : visa refusé, hors périmètre |  | Réussi |
| TST-BUD-115-03 | Vue globale : agent, chef du budget, DAF, DG et DCAI voient toutes les structures |  | Réussi |
| TST-BUD-115-04 | Identité : l'auteur est celui du jeton, un identifiant glissé dans la requête est ignoré |  | Réussi |
| TST-BUD-112-01 | Valeurs initiales : cinq tranches, caisse B 7 500 000, avance 65 %, réallocation 5 %, alertes 80 et 100 % |  | Réussi |
| TST-BUD-112-02 | Limites des tranches : 99 999/100 000, 499 999/500 000, 14 999 999/15 000 000, 49 999 999/50 000 000 |  | Réussi |
| TST-BUD-112-03 | Bon de commande porté à 750 000 au 01/03/2027 : 500 000 vaut encore le 28/02, 750 000 le 01/03 |  | Réussi |
| TST-BUD-112-04 | Sans acte, date passée, valeur négative, taux au-delà de 100, tranche au-dessus de la suivante, code inconnu : refus |  | Réussi |
| TST-BUD-112-05 | Une valeur programmée s'annule avant sa date d'effet, pas après ; l'historique garde tout |  | Réussi |
| TST-BUD-112-06 | Seul le chef du budget propose ; il ne valide pas ; l'agent et le lecteur lisent |  | Réussi |

## Série C — Dépenses

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-201-01 | Visa accordé : 2 400 000 mis de côté, disponible 7 600 000 ; le visa porte auteur, date et montant | H-19 | Réussi |
| TST-BUD-201-02 | Crédit insuffisant : 409 « Crédit insuffisant : disponible …, demandé … », rien n'est mis de côté |  | Réussi |
| TST-BUD-201-03 | Le disponible exact passe, un franc de plus ne passe pas |  | Réussi |
| TST-BUD-201-04 | Dépense imputée sur une ligne de recette : refus |  | Réussi |
| TST-BUD-201-05 | Règle des quatre yeux : l'auteur de la demande ne la vise pas |  | Réussi |
| TST-BUD-201-06 | Montant nul, négatif, décimal ou absent, ligne inconnue, objet ou référence vides, pièce manquante : refus |  | Réussi |
| TST-BUD-201-07 | La même demande présentée deux fois ne met pas le crédit de côté deux fois |  | Réussi |
| TST-BUD-201-08 | Même ligne citée deux fois : le contrôle porte sur la somme |  | Réussi |
| TST-BUD-201-09 | Refus motivé du visa : le motif est obligatoire, le crédit ne bouge pas |  | Réussi |
| TST-BUD-202-01 | Demande abandonnée par son auteur : libération enregistrée, le disponible remonte | H-19 | Réussi |
| TST-BUD-202-02 | Rejet par l'ordonnateur de l'unité : le DUO peut libérer une demande visée de son ranch |  | Réussi |
| TST-BUD-202-03 | Mises de côté de plus de 60 jours : la liste donne les demandes concernées et leur demandeur |  | Réussi |
| TST-BUD-203-01 | Offre inférieure : la mise de côté est consommée, 100 000 redeviennent disponibles, numéro BE-2027-… | H-08 | Réussi |
| TST-BUD-203-02 | Offre supérieure, crédit suffisant : engagé 2 600 000 et le disponible suit |  | Réussi |
| TST-BUD-203-03 | Offre supérieure, crédit insuffisant : 409 « il manque 300 000 », la mise de côté reste |  | Réussi |
| TST-BUD-203-04 | Un visa ne sert qu'une fois ; un visa refusé ou libéré ne s'engage pas ; le numéro envoyé est ignoré |  | Réussi |
| TST-BUD-203-05 | L'engagement reste sur les lignes visées : une autre ligne ou une autre structure est refusée |  | Réussi |
| TST-BUD-204-01 | Bail de 6 000 000 sur deux lignes : une seule opération, chaque ligne contrôlée | H-09 | Réussi |
| TST-BUD-204-02 | Une des deux lignes n'a pas le crédit : aucune n'est engagée |  | Réussi |
| TST-BUD-204-03 | Pièce d'origine obligatoire ; bénéficiaire, objet et référence aussi |  | Réussi |
| TST-BUD-204-04 | Une acquisition ne s'engage pas sans visa : seuls contrats, baux, conventions et décisions s'engagent directement |  | Réussi |
| TST-BUD-204-05 | La même pièce engagée deux fois est refusée |  | Réussi |
| TST-BUD-205-01 | Support selon le montant : 60 000, 300 000, 2 300 000, 20 000 000, 80 000 000 et toutes les limites |  | Réussi |
| TST-BUD-205-02 | Acquisition de moins de 100 000 : pas de bon d'engagement, règlement par la caisse B | H-16 | Réussi |
| TST-BUD-205-03 | Pièces exigées pour 2 300 000 à la Direction Générale : les six de la procédure, dont trois pro forma |  | Réussi |
| TST-BUD-205-04 | Le BE ne part pas à la signature tant qu'une pièce manque : la pièce est nommée ; transmission retirée si une pièce est retirée |  | Réussi |
| TST-BUD-205-05 | Lettre commande demandée par le ranch : circuit de la Direction Générale ; 14 999 999 reste au DUO | H-14 | Réussi |
| TST-BUD-206-01 | Contrôle a priori : la transmission exige chaque point coché ; le contrôle est tracé |  | Réussi |
| TST-BUD-206-02 | Point ajouté à la liste des missions : les missions suivantes l'affichent, pas les bons déjà établis |  | Réussi |
| TST-BUD-207-01 | Ordre imposé : le BE n'est que chez la SDFBM ; DAF et DG ne peuvent ni le voir en attente ni le signer | H-12 | Réussi |
| TST-BUD-207-02 | Circuit complet SDFBM, DAF, DG : signé, chaque visa tracé (auteur, date et heure) | H-12, H-13 | Réussi |
| TST-BUD-207-03 | BE signé : ni correction, ni retrait de pièce, ni contrôle, ni nouvelle signature ; le document signé peut être joint | H-13 | Réussi |
| TST-BUD-207-04 | Une personne, une étape : l'intérimaire de la SDFBM qui occupe aussi le poste de DAF ne vise pas les deux |  | Réussi |
| TST-BUD-209-01 | Refus motivé de la DAF : retour au SB à l'état « établi » avec le motif, le crédit reste engagé | H-12 | Réussi |
| TST-BUD-209-02 | BE corrigé puis transmis de nouveau : le circuit repart de la SDFBM |  | Réussi |
| TST-BUD-208-01 | Unité : le DUO signe le BE établi par le CSAFC ; BE et bon de commande signés | H-14 | Réussi |
| TST-BUD-208-02 | DUO d'une autre unité : le BE est invisible et non signable |  | Réussi |
| TST-BUD-208-03 | Le CSAFC qui a établi le BE ne peut pas le signer ; le SB établit pour la DG, il ne signe pas |  | Réussi |
| TST-BUD-210-01 | BE signé édité : numéro, exercice, structure, lignes, montant, bénéficiaire, objet, visas et signature ; archivé dans la GED | H-02, H-08 | Réussi |
| TST-BUD-210-02 | BE non signé : seul un aperçu marqué « projet » est produit |  | Réussi |
| TST-BUD-211-01 | Bon de commande généré à la signature d'un BE de 2 300 000 et visible au Service des Marchés ; éditable |  | Réussi |
| TST-BUD-211-02 | Limites du bon de commande : aucun à 499 999, un à 500 000 |  | Réussi |
| TST-BUD-214-01 | Liquidation totale : liquidé 2 300 000, disponible inchangé, transmise à la Comptabilité et à la Trésorerie | H-10 | Réussi |
| TST-BUD-214-02 | Liquidation partielle 1 500 000 puis définitive 700 000 : liquidé 2 200 000, reliquat 100 000 désengagé | H-10 | Réussi |
| TST-BUD-214-03 | BE non signé : liquidation refusée |  | Réussi |
| TST-BUD-214-04 | Sans procès-verbal, sans facture ou sans service fait : refus, la pièce manquante est nommée |  | Réussi |
| TST-BUD-214-05 | Facture déjà liquidée, facture future, montant nul ou décimal, liquidation par le CSAFC : refus |  | Réussi |
| TST-BUD-215-01 | Facture de 2 450 000 sur un BE de 2 300 000 : liquidé 2 300 000, complément de 150 000 par le même circuit, puis solde liquidé | H-18 | Réussi |
| TST-BUD-215-02 | Écart non couvert : complément refusé (409), la facture reste en attente avec son motif | H-18 | Réussi |
| TST-BUD-216-01 | Paiement de 2 300 000 : ligne « payé », reste à payer 0, BE payé |  | Réussi |
| TST-BUD-216-02 | Même paiement renvoyé : pris en compte une fois ; même clé et autre montant : refus |  | Réussi |
| TST-BUD-216-03 | Paiement supérieur au liquidé : refusé et signalé au chef du budget |  | Réussi |
| TST-BUD-216-04 | BE inconnu, montant décimal, mode inconnu, paiement par un autre rôle : refus |  | Réussi |
| TST-BUD-213-01 | Annulation d'un BE signé non liquidé : désengagement, état « annulé », BE consultable | H-10 | Réussi |
| TST-BUD-213-02 | BE entièrement liquidé ou payé : annulation refusée |  | Réussi |
| TST-BUD-213-03 | Réduction : le crédit rendu redevient disponible ; jamais sous le liquidé | H-10 | Réussi |
| TST-BUD-213-04 | Bon de commande expiré : mise en demeure possible après trois mois, annulation après quinze jours, BE désengagé | H-10 | Réussi |

## Série C, suite — Dépenses, suite

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-212-01 | Marché de 80 000 000 sur deux exercices : BE de 50 000 000 en 2027, 30 000 000 à reprendre en 2028 | H-11 | Réussi |
| TST-BUD-212-02 | Tranches incohérentes : somme différente du contrat, année passée, deux fois la même année, contrat sous 15 000 000 | H-11 | Réussi |
| TST-BUD-212-03 | Marché au-delà du crédit de l'exercice : refusé, rien n'est engagé ni à reprendre |  | Réussi |
| TST-BUD-212-04 | Marché : circuit de la Direction Générale, contrat, dossier fiscal et attestation ARMP exigés ; pas de bon de commande | H-11 | Réussi |
| TST-BUD-217-01 | Mission de 1 200 000 : engagée, avance de 780 000 proposée au paiement, solde de 420 000 en attente des justificatifs |  | Réussi |
| TST-BUD-217-02 | Le solde ne se liquide qu'avec les pièces justificatives |  | Réussi |
| TST-BUD-217-03 | Pas de crédit, pas d'avance : visa refusé, aucun bon ni avance |  | Réussi |
| TST-BUD-218-01 | Réparation de 650 000 : visa, autorisation du DG, BE et bon de commande ; initiateur comptable-matières |  | Réussi |
| TST-BUD-218-02 | Réparation de 300 000 : seul un BE est établi |  | Réussi |
| TST-BUD-218-03 | Usage du véhicule obligatoire pour une réparation ; fiche d'entretien, diagnostic et pro forma exigés |  | Réussi |
| TST-BUD-219-01 | Étude de 8 000 000 : visa, autorisation du DG, BE et bon de commande ; le Service Financier est prévenu |  | Réussi |
| TST-BUD-220-01 | Foire de 3 000 000 et formation : engagées sur TDR, signées, transmises au Service Financier, payables en espèces |  | Réussi |
| TST-BUD-220-02 | Obsèques de 1 500 000 : décision et état récapitulatif exigés avant la signature |  | Réussi |
| TST-BUD-221-01 | Paie de mars : un BE par structure et par nature, signés ensemble par le DG, liquidés aussitôt | H-20 | Réussi |
| TST-BUD-221-02 | Même paie engagée une seconde fois : sans effet | H-20 | Réussi |
| TST-BUD-221-03 | Ligne insuffisante : la paie passe, le SB et la DAF sont alertés « dépassée de 4 500 000, réallocation à prévoir » | H-20 | Réussi |
| TST-BUD-221-04 | Paie sans état signé, mois inconnu, montant nul, ligne de recette, autre exercice, autre rôle : refus |  | Réussi |
| TST-BUD-222-01 | Réapprovisionnement de 1 500 000 : engagé sur la ligne de la caisse | H-16, H-17 | Réussi |
| TST-BUD-222-02 | Plafond de 7 500 000 : atteint exactement, accepté ; un franc de plus, refusé | H-17 | Réussi |
| TST-BUD-222-03 | Justification de 1 380 000 sur trois lignes : chaque dépense sur sa ligne, caisse liquidée d'autant | H-16 | Réussi |
| TST-BUD-222-04 | Justifier plus que le reste, sur la ligne de caisse, sur une autre structure, sans pièce : refus | H-16 | Réussi |
| TST-BUD-224-01 | Sept regroupements : chaque total est la somme exacte des lignes, égale à la base |  | Réussi |
| TST-BUD-224-02 | Temps réel : un bon signé figure aussitôt ; taux d'engagement et d'exécution exacts |  | Réussi |
| TST-BUD-224-03 | Export Excel et PDF : mêmes filtres et même périmètre que l'écran |  | Réussi |
| TST-BUD-224-04 | Périmètre : le CSAFC ne voit que son unité, le SB voit tout |  | Réussi |
| TST-BUD-225-01 | Seuil de 80 % : à 81 %, une notification au CSAFC et au chef du budget, une seule fois ; puis une à 100 % |  | Réussi |
| TST-BUD-223-01 | Sans autorisation, rien ne s'engage avant la décision exécutoire ; seul le chef du budget autorise | H-06 | Réussi |
| TST-BUD-223-02 | Salaires de janvier : acceptés jusqu'au douzième exact de 2026, refusés un franc au-dessus | H-06 | Réussi |
| TST-BUD-223-03 | Dépense non obligatoire : achat d'équipement refusé | H-06 | Réussi |
| TST-BUD-223-04 | En février, le plafond est de deux douzièmes cumulés | H-06 | Réussi |
| TST-BUD-223-05 | Budget exécutoire : les engagements du régime restent sur leurs lignes 2027, le disponible en tient compte | H-06 | Réussi |

## Série D — Branchements avec les Achats et la Comptabilité

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-241-01 | La liste des lignes s'ouvre à qui rédige une demande, limitée à sa structure et à l'exercice exécutoire | H-19 | Réussi |
| TST-BUD-241-02 | Aucune imputation en texte libre : le texte envoyé est ignoré, une ligne inconnue ou d'un exercice fermé est refusée |  | Réussi |
| TST-BUD-241-03 | Approuvée, la demande est « à viser » : rien n'est mis de côté ; seul le visa la rend « visée » |  | Réussi |
| TST-BUD-241-04 | Demande non approuvée par son circuit : aucun visa n'est demandé |  | Réussi |
| TST-BUD-241-05 | Visa refusé : le motif est lisible sur la demande, qui se représente sur une autre ligne |  | Réussi |
| TST-BUD-241-06 | Crédit insuffisant : le visa est refusé avec le disponible, la demande reste à viser |  | Réussi |
| TST-BUD-242-01 | Trois factures proforma : jointes au dossier et archivées dans la GED |  | Réussi |
| TST-BUD-242-02 | Visée 2 400 000, attribuée 2 300 000 : un BE de 2 300 000 est proposé au CSAFC, lié au dossier |  | Réussi |
| TST-BUD-242-03 | Montant ou ligne différents du dossier, commande notifiée avant la signature : refus |  | Réussi |
| TST-BUD-242-04 | BE établi : 2 300 000 engagés, l'écart de 100 000 revient au disponible ; la proposition ne sert qu'une fois |  | Réussi |
| TST-BUD-242-05 | BE signé : le dossier passe « engagé », porte le numéro du BE et se notifie |  | Réussi |
| TST-BUD-242-06 | PV signé et facture enregistrée : la liquidation est proposée au DUO, rien ne se liquide seul |  | Réussi |
| TST-BUD-242-07 | Le DUO liquide la proposition, une seule fois ; le CSAFC ne le peut pas |  | Réussi |
| TST-BUD-242-08 | Payée par la trésorerie : le dossier d'achat est soldé |  | Réussi |
| TST-BUD-242-09 | BE annulé avant livraison : le dossier redevient « attribué » et la dépense est de nouveau à engager |  | Réussi |
| TST-BUD-243-01 | Écriture de charge validée : les montants du budget ne changent pas, la liquidation citée est rapprochée |  | Réussi |
| TST-BUD-243-02 | Une seconde écriture sur la même liquidation ne remplace pas la première ; une écriture sans charge est ignorée |  | Réussi |
| TST-BUD-243-03 | Liquidation citée inexistante : l'écriture est validée et l'anomalie est signalée au chef du budget |  | Réussi |
| TST-BUD-243-04 | Le budget est en panne : l'écriture est validée quand même et l'anomalie est signalée |  | Réussi |
| TST-BUD-240-01 | Une même opération rejouée par un module ne compte qu'une fois, et le journal justifie chaque compteur |  | Réussi |
| TST-BUD-112-07 | Table partagée : le module Achats choisit sa procédure avec les seuils du budget, à la date du dossier |  | Réussi |

## Série E — Réallocations

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-301-01 | Demande complète du DUO : soumise, numérotée, dans la boîte de la DAF, de la SDFBM et du SB |  | Réussi |
| TST-BUD-301-02 | Rubriques manquantes : refus, et toutes sont signalées à la fois |  | Réussi |
| TST-BUD-301-03 | Même ligne, ligne de recette, montant nul, négatif, décimal, ligne inconnue, exercice clos ou autre : refus |  | Réussi |
| TST-BUD-301-04 | Périmètre : le DUO ne demande rien entre deux lignes d'une autre structure ; un lecteur ne demande pas |  | Réussi |
| TST-BUD-302-01 | Contrôle du disponible : 8 000 000 (A) engagés à 5 000 000, 1 500 000 demandés : suffisant | H-25 | Réussi |
| TST-BUD-302-02 | Prélèvement sur des crédits engagés : 3 500 000 demandés, non recevable, au plus 3 000 000 transférables | H-25 | Réussi |
| TST-BUD-302-03 | Note technique enregistrée : demande analysée, note au dossier ; note, synthèse et réponses obligatoires |  | Réussi |
| TST-BUD-303-01 | Tableau du guide : 4 % même direction, 8 %, deux directions, investissement vers fonctionnement | H-22, H-23 | Réussi |
| TST-BUD-303-02 | Limite du seuil de 5 % : 500 000 exactement et un franc de plus | H-22, H-23 | Réussi |
| TST-BUD-303-03 | Cumul sur l'exercice : 3 % puis 3 % font 6 %, la seconde demande est de niveau 2 | H-23 | Réussi |
| TST-BUD-303-04 | Seuil porté à 10 % avec date d'effet : les demandes suivantes sont reclassées, les anciennes gardent leur niveau | H-22 | Réussi |
| TST-BUD-304-01 | Niveau 1 : la DAF propose, le DG décide ; ordre imposé | H-22 | Réussi |
| TST-BUD-304-02 | Niveau 2 : avis motivé du comité et liste des membres, puis le DG avec l'avis | H-22, H-26 | Réussi |
| TST-BUD-304-03 | Délai du comité de 5 jours ouvrés dépassé : relance au comité et à la DAF, une seule fois | H-26 | Réussi |
| TST-BUD-304-04 | Complément demandé par le DG : retour au demandeur avec la question, puis reprise au même niveau |  | Réussi |
| TST-BUD-304-05 | Aucune dépense avant exécution : la ligne bénéficiaire n'est pas augmentée, un visa sur le montant demandé est refusé |  | Réussi |
| TST-BUD-304-06 | Une personne ne franchit pas deux étapes : celui qui analyse n'exécute pas ; le demandeur n'analyse pas |  | Réussi |
| TST-BUD-305-01 | Décision du DG : générée en quatre articles, numérotée, archivée ; montant et lignes exacts | H-02, H-22 | Réussi |
| TST-BUD-305-02 | Niveau 3 : approuvée par le DG, elle attend la résolution du CA, puis devient exécutable | H-22 | Réussi |
| TST-BUD-305-03 | Rejet du DG : motif obligatoire, demande close, le demandeur est prévenu |  | Réussi |
| TST-BUD-306-01 | Urgence vétérinaire de niveau 3 : exécutée aussitôt, « à régulariser CA », suivie jusqu'à la résolution | H-24 | Réussi |
| TST-BUD-306-02 | Mesure conservatoire de niveau 1 : simplement exécutée ; sans urgence prévue par la procédure : refusée | H-24 | Réussi |
| TST-BUD-309-01 | Saisine de la tutelle : « en attente de la tutelle » ; réponse jointe, le circuit reprend où il était | H-27 | Réussi |
| TST-BUD-307-01 | Exécution : −/+ le montant exact, version rectifiée, la version initiale reste intacte | H-25 | Réussi |
| TST-BUD-307-02 | Disponible changé entre-temps : 409, la demande revient au SB, aucun crédit ne bouge | H-25 | Réussi |
| TST-BUD-307-03 | Tableau type : les neuf colonnes, montants du jour, en Excel et PDF | H-25 | Réussi |
| TST-BUD-307-04 | Crédit reçu : engageable aussitôt ; exécution par la DAF, le DG ou le DUO : refus |  | Réussi |
| TST-BUD-308-01 | État consolidé : nombre et montant par niveau et par état, égaux à la base ; export |  | Réussi |
| TST-BUD-308-02 | Dossier complet : demande, note, avis, décision, résolution, mouvements, historique |  | Réussi |
| TST-BUD-308-03 | Ligne modifiée plus de trois fois : signalée à la quatrième, pas à la troisième |  | Réussi |

## Série F — Recettes, rapports, clôture et reports

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-401-01 | Vente de bovins de 4 500 000 constatée par la Trésorerie : imputée sur sa ligne, avec le taux de réalisation | H-15 | Réussi |
| TST-BUD-401-02 | Une recette ne consomme aucun crédit et ne touche pas les lignes de dépense |  | Réussi |
| TST-BUD-401-03 | Réalisé au-delà de la prévision : l'encaissement suivant est imputé et la ligne est marquée |  | Réussi |
| TST-BUD-401-04 | Nature sans ligne de produits, ou inconnue : file « à imputer », visible du CSAFC et du SB, qui sont prévenus |  | Réussi |
| TST-BUD-401-05 | Le CSAFC impute l'encaissement en attente ; un changement de ligne et une annulation se retrouvent dans les montants |  | Réussi |
| TST-BUD-401-06 | Imputer sur une ligne de dépense, d'un autre exercice, d'une autre unité ou inconnue : refus |  | Réussi |
| TST-BUD-401-07 | Le même encaissement renvoyé ne compte qu'une fois ; même clé et autre montant : refus |  | Réussi |
| TST-BUD-401-08 | Montant nul, négatif, décimal, date future, référence absente, structure absente, nature de dépense, lieu absent : refus |  | Réussi |
| TST-BUD-401-09 | Droits : une autre unité, un DUO ou un lecteur n'encaissent pas pour le ranch ; la Trésorerie n'impute pas |  | Réussi |
| TST-BUD-402-01 | Fiche de mars : prévision, réalisé du mois, cumul et taux, par nature et par unité ; février reste dans le cumul | H-15 | Réussi |
| TST-BUD-402-02 | Rapprochement de mars : budget, trésorerie et comptabilité pour les recettes et les dépenses, chaque écart avec sa pièce | H-15 | Réussi |
| TST-BUD-403-01 | Le CSAFC voit les écarts de mars de son unité : dépassements, et lignes sous le seuil au prorata du mois | H-21 | Réussi |
| TST-BUD-403-02 | Il saisit une cause et joint ses justificatifs ; la pièce se relit, et une autre unité ne la voit pas |  | Réussi |
| TST-BUD-403-03 | Cause vide, ligne sans écart, autre unité, DUO ou lecteur : refus |  | Réussi |
| TST-BUD-404-01 | Le 1er avril, le rapport de mars de chaque unité et celui de la SODEPA sont générés, une seule fois | H-21 | Réussi |
| TST-BUD-404-02 | Le rapport du ranch : lignes, écarts avec leurs causes, engagements et exécution en valeur et en nombre |  | Réussi |
| TST-BUD-404-03 | Écart sans explication : « explication non fournie » dans le rapport exporté, en PDF et en Excel | H-21 | Réussi |
| TST-BUD-404-04 | Le 4 avril, un rappel part au CSAFC dont des écarts restent sans explication ; un seul rappel |  | Réussi |
| TST-BUD-405-01 | Le rapport consolidé additionne les unités et la Direction Générale, avec les réallocations et les alertes du mois ; il signale l'unité qui n'a pas expliqué | H-21 | Réussi |
| TST-BUD-405-02 | Remis, le rapport est figé : une opération enregistrée ensuite sur mars ne le change plus, ses explications non plus |  | Réussi |
| TST-BUD-405-03 | Rapport d'un mois en cours, d'un mois ou d'un type inconnu, ou de la SODEPA par une unité : refus ; généré à la demande une fois le mois fini |  | Réussi |
| TST-BUD-406-01 | Indicateur non saisi : « non renseigné » dans le rapport du 1er trimestre |  | Réussi |
| TST-BUD-406-02 | Le chef de programme saisit 41 % pour une cible de 95 % : le rapport croise le taux d'exécution et le taux d'atteinte |  | Réussi |
| TST-BUD-406-03 | Un autre chef de programme, un trimestre à venir, un indicateur inconnu, une valeur négative ou absente : refus |  | Réussi |
| TST-BUD-406-04 | Les montants restent justes : chaque compteur se retrouve dans le journal |  | Réussi |
| TST-BUD-407-01 | État des restes : mises de côté, engagements non liquidés et liquidations non payées, avec leurs montants | H-28 | Réussi |
| TST-BUD-407-02 | Avant le 31 décembre : clôture refusée ; au 31, refusée tant que des restes ne sont pas traités, et ils sont listés |  | Réussi |
| TST-BUD-408-01 | Le SB propose le report des 800 000 restants ; le DG peut le refuser avec un motif, et il se propose à nouveau | H-28 | Réussi |
| TST-BUD-408-02 | Report décidé : 800 000 désengagés en 2026 et engagés en 2027 sur la ligne correspondante, avec la référence du bon d'origine | H-28 | Réussi |
| TST-BUD-408-03 | Ligne absente l'année suivante : report bloqué jusqu'à la désignation d'une ligne de la même unité | H-28 | Réussi |
| TST-BUD-408-04 | Liquidation non payée : la dette est reportée sans toucher les crédits de 2027 ; elle se paie encore après la clôture | H-28 | Réussi |
| TST-BUD-407-03 | Restes traités : le SB demande, le DG peut refuser avec un motif, puis valide ; personne d'autre ne clôt | H-28 | Réussi |
| TST-BUD-407-04 | Clos, l'exercice n'accepte plus aucune opération : visa, bon, paie, réallocation, recette, ligne ; seule la dette reportée se paie |  | Réussi |
| TST-BUD-408-05 | Les crédits non engagés de 2026 sont annulés et n'alimentent pas 2027 | H-28 | Réussi |

## Série G — Élaboration du budget

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-501-01 | Circulaire reçue le 01/07/2027 : 25 étapes en jours ouvrés, la première au 22/07/2027 | H-02, H-05 | Réussi |
| TST-BUD-501-02 | Tant que la lettre n'est pas signée, aucun travail ne commence |  | Réussi |
| TST-BUD-501-03 | La DPD présente la lettre, le DG peut la refuser avec un motif ; signée, elle est archivée et notifiée |  | Réussi |
| TST-BUD-501-04 | Échéance déplacée : les suivantes sont recalculées ; elle ne précède pas celle d'avant | H-05 | Réussi |
| TST-BUD-502-01 | Étape 9 « Révision des CDMT » dépassée : en retard, et une relance part aux chefs de programme et à la DPD, une fois par semaine |  | Réussi |
| TST-BUD-502-02 | Livrable déposé : l'étape est faite et sa pièce se lit ; sans pièce ni observation : refus ; elle se rouvre |  | Réussi |
| TST-BUD-503-01 | Un président et un secrétaire, personne en double, comptes connus ; seule la DPD compose le groupe | H-04 | Réussi |
| TST-BUD-503-02 | Décision signée par le DG : le groupe existe, ses membres reçoivent leur droit sur la campagne | H-04 | Réussi |
| TST-BUD-503-03 | Réunion convoquée, puis présences et compte rendu enregistrés avec leurs pièces ; pas de compte rendu avant la réunion |  | Réussi |
| TST-BUD-504-01 | Rapport pré-rempli avec l'exécution 2027 par programme et les indicateurs ; analysé puis déposé comme livrable de l'étape 8 |  | Réussi |
| TST-BUD-505-01 | CDMT 2028-2030 : trois montants par activité avec leurs indicateurs ; seul le chef du programme le révise |  | Réussi |
| TST-BUD-505-02 | Le bureau du groupe renvoie avec un motif ou valide ; validé, le CDMT est figé et se consolide |  | Réussi |
| TST-BUD-505-03 | Le CDMT précédent sert de départ : ses deux années communes sont reprises, la troisième reste à saisir |  | Réussi |
| TST-BUD-506-01 | Activités et indicateurs repris du CDMT validé ; pas de soumission tant qu'une activité n'a pas de cible |  | Réussi |
| TST-BUD-507-01 | Sans projet de performance validé, le PPA ne se saisit pas ; le chef de P02 ne chiffre pas P01 | H-01, H-03 | Réussi |
| TST-BUD-507-02 | Tâche « Achat des vaccins » chiffrée à 10 000 000 pour le ranch : une ligne proposée au PPA | H-01, H-03 | Réussi |
| TST-BUD-507-03 | Total au-delà du CDMT : l'écart est signalé au chef de programme et à la DPD |  | Réussi |
| TST-BUD-508-01 | Avant-projet du ranch en quatre volets, chaque montant rattaché à un élément et une nature, avec ses TDR |  | Réussi |
| TST-BUD-509-01 | « Partir de 2027 » : crédit ouvert repris, engagé et liquidé en regard ; produits au réalisé des douze derniers mois |  | Réussi |
| TST-BUD-508-02 | Transmis, l'avant-projet n'est plus modifiable par l'unité et le groupe est notifié ; une unité ne lit que le sien |  | Réussi |
| TST-BUD-508-03 | Renvoyé par le groupe avec un motif, il se corrige et se transmet à nouveau |  | Réussi |
| TST-BUD-510-01 | Consolidation : les deux propositions sur les vaccins s'additionnent, avec leur origine ; l'abattoir manquant est signalé |  | Réussi |
| TST-BUD-510-02 | Après réception de l'avant-projet manquant, la consolidation se relance ; la version précédente est remplacée |  | Réussi |
| TST-BUD-511-01 | Plafond d'un programme dépassé : le dépassement s'affiche tant qu'il n'est pas résorbé | H-07 | Réussi |
| TST-BUD-511-02 | Ligne ramenée de 12 à 10 millions : montant proposé, arbitré, commentaire et auteur restent ; commentaire obligatoire | H-07 | Réussi |
| TST-BUD-511-03 | À la fin des débats, la version « arbitrée » est enregistrée avec les montants retenus | H-07 | Réussi |
| TST-BUD-514-01 | Avant la validation interne, les plans ne se complètent pas | H-02 | Réussi |
| TST-BUD-512-01 | Le groupe valide, le DG refuse avec un motif : retour en arbitrage | H-04 | Réussi |
| TST-BUD-512-02 | Corrigé puis validé par le groupe et le DG : « validée DG », ses lignes deviennent celles du budget 2028 | H-04 | Réussi |
| TST-BUD-514-02 | Annexes : exploitation et investissement tirés des lignes ; plans de trésorerie et de financement proposés, complétés, joints | H-02 | Réussi |
| TST-BUD-513-01 | Comparaison ligne par ligne et par regroupement, écart en valeur et en pourcentage, exportée en Excel |  | Réussi |
| TST-BUD-512-03 | Résolution du CA puis décision exécutoire : le budget 2028 élaboré s'exécute | H-04 | Réussi |

## Série H — Droits : routes × profils

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-H-01 | Lectures : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-02 | Référentiels et exercice : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-03 | Dépenses : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-04 | Réallocations : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-05 | Recettes, écarts, rapports : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-06 | Élaboration : chaque route, chaque profil | H-04 | Réussi |
| TST-BUD-H-07 | Sans jeton, ou avec un jeton falsifié : 401 sur toutes les routes |  | Réussi |
| TST-BUD-H-08 | Arbitrer une ligne de P02 : les membres du groupe de travail, personne d'autre (ni le chef de P01) | H-07 | Réussi |
| TST-BUD-H-09 | Étanchéité : l'abattoir ne lit ni n'ouvre un seul dossier du ranch, objet par objet | H-31 | Réussi |
| TST-BUD-H-10 | Délégation : le délégataire reçoit les droits et le périmètre du délégant, et les perd à l'échéance | H-04 | Réussi |
| TST-BUD-H-11 | Affectation échue : l'ancien titulaire ne lit plus rien, cinq secondes plus tard au plus |  | Réussi |

## Série I — Exigences transverses

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-I-01 | Chaque export de liste sort en Excel et en PDF, nommé, lisible, et refuse un format inconnu | CT-BUD-08 | Réussi |
| TST-BUD-I-02 | Montants en nombres entiers et dates véritables dans Excel, « 3 000 000 » et JJ/MM/AAAA dans le PDF | CT-BUD-07 | Réussi |
| TST-BUD-I-03 | Corps vide, illisible, mal typé, texte démesuré ou caractère nul : toujours un refus clair, jamais une erreur interne | CT-BUD-03 | Réussi |
| TST-BUD-I-04 | Lectures : page négative ou géante, identifiant ou année farfelus, tri inconnu : jamais une erreur interne, 100 lignes au plus | CT-BUD-03 | Réussi |
| TST-BUD-I-05 | Sans identifiant de corrélation : 400 ; adresse ou méthode inconnue : 404 et 405, message en français |  | Réussi |
| TST-BUD-I-06 | Recherche avec %, _, apostrophe ou accents : prise au pied de la lettre |  | Réussi |
| TST-BUD-I-07 | Montant démesuré : refusé, ou compté juste ; jamais un total faux | CT-BUD-07 | Réussi |
| TST-BUD-I-08 | Une écriture du budget laisse sa trace : auteur, date, demande et réponse ; une décision garde l'avant et l'après | CT-BUD-02 | Réussi |
| TST-BUD-I-09 | Pièce vide, trop lourde, exécutable déguisé ou nom piégé : refusée ou neutralisée | CT-BUD-06 | Réussi |
| TST-BUD-I-10 | Les cinq tâches planifiées se rejouent sans effet double, sur une base sans dossier à traiter comme sur une base remplie |  | Réussi |
| TST-BUD-I-11 | Chaque route du budget a sa règle de débit : aucune ne tombe dans la règle par défaut (30 appels par minute) |  | Réussi |

## Série J — Concurrence et rejeu

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-J-01 | Vingt visas de 1 000 000 au même instant sur une ligne de 10 000 000 : dix passent, dix refus, disponible à zéro | RG-BUD-013 | Réussi |
| TST-BUD-J-02 | Le même visa accordé par trois personnes au même instant : une seule mise de côté |  | Réussi |
| TST-BUD-J-03 | Double clic sur l'envoi d'une demande de visa : pas deux visas pour la même pièce |  | Réussi |
| TST-BUD-J-04 | Visas croisés sur deux lignes (A puis B, B puis A) : aucun blocage mutuel, montants exacts |  | Réussi |
| TST-BUD-J-05 | Un visa engagé deux fois au même instant : un seul bon d'engagement |  | Réussi |
| TST-BUD-J-06 | Douze engagements directs au même instant : douze numéros distincts, sans trou, crédit tenu |  | Réussi |
| TST-BUD-J-07 | Signature demandée deux fois, signature pendant une annulation : un seul effet, jamais les deux |  | Réussi |
| TST-BUD-J-08 | Quatre liquidations de 400 000 au même instant sur un bon de 1 000 000 : deux passent, jamais plus que l'engagé |  | Réussi |
| TST-BUD-J-09 | Même paiement envoyé six fois au même instant : payé une fois ; paiements différents : jamais plus que le liquidé | CT-BUD-12 | Réussi |
| TST-BUD-J-10 | Une réallocation s'exécute pendant qu'un visa prend le même crédit : un seul des deux, jamais de disponible négatif | RG-BUD-013 | Réussi |
| TST-BUD-J-11 | La même réallocation exécutée trois fois au même instant : les crédits bougent une fois |  | Réussi |
| TST-BUD-J-12 | Caisse B : deux réapprovisionnements au même instant ne dépassent pas ensemble le plafond | H-16 | Réussi |
| TST-BUD-J-13 | Recette encaissée cinq fois avec la même clé : comptée une fois |  | Réussi |
| TST-BUD-J-14 | Deux valideurs décident la même demande au même instant : un seul effet ; deux créations identiques : une seule demande |  | Réussi |
| TST-BUD-J-15 | Mêlée : 60 gestes au hasard, huit comptes, douze à la fois ; journal et situation restent égaux | CT-BUD-11 | Réussi |
| TST-BUD-J-16 | Décision exécutoire envoyée trois fois au même instant : crédits ouverts une fois |  | Réussi |
| TST-BUD-J-17 | Clôture validée pendant qu'une dépense part sur l'exercice : après la clôture, plus aucun mouvement | RG-BUD-034 | Réussi |

## Série J, suite — Temps de réponse et charge

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-J-21 | 5 200 lignes et 205 000 mouvements : chaque écran en moins de 2 s, chaque recherche en moins de 3 s (vue globale) | CT-BUD-09 | Réussi |
| TST-BUD-J-22 | Mêmes écrans vus d'une unité : le filtre par structure ne ralentit pas | CT-BUD-09 | Réussi |
| TST-BUD-J-23 | Rapports et exports Excel et PDF sur le volume : moins de 10 s | CT-BUD-09 | Réussi |
| TST-BUD-J-24 | Ouvrir une session en moins de 5 s ; demander, viser, engager en moins de 2 s chacun sur le volume | CT-BUD-09 | Réussi |
| TST-BUD-J-25 | Établir les rapports du mois et l'état de clôture sur le volume : moins de 10 s chacun |  | Réussi |
| TST-BUD-J-26 | Cinquante utilisateurs pendant une minute : consultations et dépenses mêlées, aucune erreur, écrans sous 2 s pour 95 % des appels | CT-BUD-09 | Réussi |

## Série L — Installation

| Cas | Ce qui est vérifié | Hypothèse | Résultat |
|---|---|---|---|
| TST-BUD-L-01 | Base vide, Keycloak vide : l'application démarre et se peuple sans erreur ; le budget est prêt et sans donnée |  | Réussi |
| TST-BUD-L-02 | Second démarrage avec peuplement : rien de doublé, rien de modifié |  | Réussi |
| TST-BUD-L-03 | Sur l'installation neuve : rattacher les profils, poser les référentiels, voter, rendre exécutoire, dépenser et payer |  | Réussi |
| TST-BUD-L-04 | La base des autres séries donne les mêmes droits et les mêmes points de contrôle qu'une installation neuve |  | Réussi |
| TST-BUD-L-05 | Profils supprimés d'une base remplie : recréés au démarrage avec leurs droits ; un profil modifié par l'administrateur n'est pas touché ; les données restent |  | Réussi |
| TST-BUD-L-06 | Base remplie par la version d'avant les réallocations : la mise à jour garde les données et les montants ; ce que les profils n'ont pas reçu est connu |  | Réussi |
| TST-BUD-L-07 | Limitation de débit active : au-delà de la limite, 429 avec un message clair, puis l'accès revient | CT-BUD-13 | Réussi |
| TST-BUD-L-08 | Stockage des pièces arrêté : refus 503 clair et rien d'enregistré ; messagerie interne arrêtée : la dépense passe quand même | CT-BUD-06 | Réussi |

## Série K — Écrans

| Cas | Ce qui est vérifié | Joués | Réussis |
|---|---|---|---|
| TST-BUD-K-01 | chaque écran et chaque vue, au bureau et au téléphone | 64 | 64 |
| TST-BUD-K-02 | tout se fait au clavier | 32 | 32 |
| TST-BUD-K-03 | chaque saisie : ouverte au clavier, refusée vide avec ses erreurs, fermée par Échap | 32 | 32 |
| TST-BUD-K-04 | l'API en panne : le dire, et proposer de réessayer | 27 | 27 |
| TST-BUD-K-05 | une base sans aucune donnée : chaque écran le dit, sans erreur | 27 | 27 |

## Série M — Parcours d'écran complets

| Cas | Ce qui est vérifié | Joués | Réussis |
|---|---|---|---|
| TST-BUD-M-01 | élaborer 2027 : de la circulaire à la décision exécutoire | 1 | 1 |
| TST-BUD-M-02 | démarrer par import : référentiels, plan, budget voté, résolution, décision | 1 | 1 |
| TST-BUD-M-03 | acheter à la Direction Générale : du visa au paiement | 1 | 1 |
| TST-BUD-M-04 | dépenser en unité : le ranch va jusqu'au paiement, l'abattoir n'en voit rien | 1 | 1 |
| TST-BUD-M-05 | mission avec avance, réparation, paie du mois et caisse B | 1 | 1 |
| TST-BUD-M-06 | janvier sans budget exécutoire : le régime transitoire ne laisse passer que l'obligatoire | 1 | 1 |
| TST-BUD-M-07 | réallouer : un dossier par niveau, une urgence régularisée, le budget rectifié | 1 | 1 |
| TST-BUD-M-08 | recettes de mars, écarts expliqués, rapports du mois et du trimestre | 1 | 1 |
| TST-BUD-M-09 | clore 2026 : restes proposés, reports décidés par le DG, exercice clos | 1 | 1 |
