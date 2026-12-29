# Plan de la campagne de tests — module Gestion budgétaire

Plan du 28 décembre 2026, accepté le jour même avec ses cinq recommandations (§ 11). **La campagne est jouée** : voir le [bilan](bilan-campagne.md). Ce document garde ce qu'il fallait tester, comment, et à quelles conditions s'arrêter.

Version testée : `main` après la fusion du lot B5 (back `5564be30`, front `cb17407`).

---

## 1. En bref

- **Objectif** : prouver que les 75 user stories du budget tiennent ensemble, avec de vrais comptes, de vrais services et des montants justes au franc près. Les tests actuels vérifient les règles une par une, jamais la chaîne complète.
- **Volume** : environ 600 cas de test, dont 184 repris des scénarios des user stories, plus une matrice de droits générée par script (264 routes × 16 comptes).
- **Organisation** : 12 séries de tests (A à L), puis 9 parcours de bout en bout (M) et une recette avec la SODEPA (N).
- **Charge** : environ 16 heures de travail de Claude, hors corrections (§ 9). Le temps des personnes (testeur, SODEPA) reste à estimer avec elles.
- **Avant de commencer** : cinq décisions à prendre (§ 11). La plus urgente concerne les tickets de QA : 30 des 44 décrivent un module qui n'existe plus.

---

## 2. Périmètre

| À tester | Volume |
|---|---|
| User stories, lots B1 à B5 | 75 stories, 184 scénarios |
| Règles de gestion RG-BUD et critères transverses CT-BUD | 39 règles, 13 critères |
| Routes de l'API sous `/api/budget` | 264 routes, 41 contrôleurs |
| Écrans sous `/budget` | 32 (27 écrans et 5 fiches) |
| Profils : 13 profils budgétaires, DG et DAF | 15, plus un compte sans profil |
| Tâches planifiées | 5 |
| Paramètres datés (seuils, taux, délais, niveaux) | tous |
| Branchement avec les Achats | demande, attribution, réception, facture, paiement |

**Hors campagne**

- Les autres modules, sauf ce qu'ils échangent avec le budget.
- La saisie hors ligne en unité : elle est prévue par la spécification, mais n'est pas développée.
- Les fonctions de l'ancien module, supprimé en novembre : prévisions glissantes, simulations, multi-devises, budget d'investissement séparé.

---

## 3. Point de départ

**Ce qui est déjà vérifié**

- Back : 1 413 tests verts, tous modules confondus. Environ 540 portent sur le budget, dans 59 classes.
- Front : 1 730 tests verts, dont 103 fichiers de tests pour le budget.
- Chaque lot a été joué à l'écran pendant son développement, mais sans script conservé : ces essais ne sont pas rejouables.

**Ce que rien ne vérifie aujourd'hui**

| Manque | Conséquence | Série |
|---|---|---|
| Aucun test du budget ne passe par une vraie requête HTTP : jeton, filtres, lecture du JSON et des fichiers joints, limitation de débit | Une route peut échouer alors que sa règle est testée | B à I |
| Les tests d'intégration remplacent le moteur de validation, Keycloak, MinIO et RabbitMQ par des doublures | Les validations et l'archivage réels ne sont pas prouvés | B à I |
| Aucun parcours d'écran automatisé | Chaque livraison oblige à tout rejouer à la main | M |
| Aucun essai de charge, alors que la spécification l'exige à la recette | Tenue sous charge inconnue | J |
| 17 stories ne sont citées par aucun test. La plupart sont couvertes par un test voisin, à confirmer story par story | La couverture réelle n'est pas démontrée | A |

**Points à vérifier en premier**, car la lecture du code laisse un doute :

1. **Journal d'audit (CT-BUD-02).** Le module budget ne publie pas lui-même d'événement d'audit. Il faut établir si le filtre général enregistre bien l'auteur, la date et les valeurs avant et après.
2. **Paie et Trésorerie.** Aucun de ces deux modules n'appelle le budget : la paie, les paiements et les encaissements se saisissent à la main. À tester comme tel, et à faire confirmer comme acceptable.
3. **Double authentification.** Les profils DG, DAF, SDFBM et DUO l'exigent, et leur attribution l'active sur le compte. Mais aucun autre code du back ne lit cet indicateur : il faut vérifier si Keycloak demande vraiment un second facteur.
4. **Profils sans poste.** Sur les quinze profils, seuls ceux du DG, du DAF, du SDFBM et du chef du budget sont rattachés d'office à un poste. Les onze autres n'ont aucun titulaire tant qu'un administrateur ne les rattache pas.
5. **Base déjà en service.** Le peuplement ne met pas à jour un profil existant : les permissions des lots B4 et B5 y manquent.

---

## 4. Méthode

**Trois niveaux de preuve.** Chaque cas est joué au niveau le plus bas qui suffit à le prouver.

| Niveau | Outil | Pour quoi |
|---|---|---|
| Tests existants | Maven, vitest | Règles déjà couvertes : on les relance et on les rattache aux stories |
| API réelle | Scripts HTTP avec les jetons de vrais comptes | Règles, droits, refus, limites, concurrence |
| Écran | Playwright | Parcours, messages, affichage, exports téléchargés |

**Six questions pour chaque story**

1. Le cas normal passe-t-il ?
2. Le refus prévu arrive-t-il, avec le bon code et un message compréhensible ?
3. Que se passe-t-il exactement sur la limite, juste avant et juste après ?
4. L'action est-elle refusée dans un état interdit ou en doublon ?
5. Est-elle refusée sans le droit, ou hors de la structure de l'utilisateur ?
6. L'auteur peut-il valider sa propre demande ?

**Limites à éprouver systématiquement**

- Tranches d'achat : 99 999 et 100 000 ; 499 999 et 500 000 ; 14 999 999 et 15 000 000 ; 49 999 999 et 50 000 000.
- Caisse B : 7 500 000 et 7 500 001.
- Réallocation : 5 % exactement, puis un franc de plus, en une fois et par cumul.
- Alertes : 80 % et 100 %. Disponible : le montant exact, puis un franc de plus.
- Délais : dernier jour et lendemain ; week-end pour les jours ouvrés.
- Changement d'un seuil : opération la veille et le jour de la date d'effet.

**Contrôle indépendant des montants.** Après chaque parcours, un script recalcule les montants de chaque ligne à partir du seul journal des mouvements. Il les compare à la situation enregistrée, à l'écran, à l'export et au rapport. Tout écart, même d'un franc, est une anomalie bloquante.

**Regard extérieur.** Claude a écrit le code des lots testés et risque donc de reproduire ses propres erreurs d'interprétation. Deux précautions :

- les résultats attendus s'écrivent à partir des stories et de la procédure de la SODEPA, avant de lire le code ;
- une autre personne rejoue à la main les parcours M3, M7 et M9, où se concentrent les enjeux d'argent.

**Identifiant d'un cas** : `TST-BUD-<story>-<rang>`, par exemple `TST-BUD-203-04`. Le préfixe `CT-BUD` désigne déjà les critères transverses. Un cas qui repose sur une hypothèse (H-01 à H-31) la cite : 49 stories sont concernées, et l'on saura quoi rejouer à chaque réponse de la SODEPA.

---

## 5. Séries de tests

Les priorités : **P1** touche à l'argent ou aux droits, **P2** à un usage courant, **P3** au confort.

| Série | Contenu | Stories | Cas (env.) | Priorité | Après |
|---|---|---|---|---|---|
| **A** Préparation | Environnement, horloge, comptes, jeu de données, rattachement des tests existants aux 184 scénarios | — | — | P1 | — |
| **B** Référentiels et ouverture | Exercice, nomenclature, plan de codification, structures, natures, sources, lignes, import, paramètres, approbation, décision exécutoire, journal | 101 à 115 | 100 | P1 | A |
| **C** Dépenses | Visa, bon d'engagement, pièces, signatures, bon de commande, liquidation, paiement, dépenses particulières, paie, caisse B, régime transitoire, alertes | 201 à 225 | 150 | P1 | B |
| **D** Branchements | Achats de bout en bout, rejeu d'une même pièce, panne du budget, rapprochement comptable | 240 à 243 | 30 | P1 | C |
| **E** Réallocations | Demande, classement, circuits, urgence, résolution du CA, exécution, tutelles | 301 à 309 | 60 | P1 | C |
| **F** Suivi et clôture | Recettes, écarts, rapports du 5 et du 10, performance, clôture, reports | 401 à 408 | 55 | P1 | C, E |
| **G** Élaboration | Campagne, groupe de travail, CDMT, projets de performance, avant-projets, consolidation, arbitrages, annexes | 501 à 514 | 60 | P2 | B, F |
| **H** Droits | Matrice routes × comptes, périmètre par structure, délégation, quatre yeux, menus et boutons masqués | 115 et toutes | générés | P1 | B |
| **I** Transverse | Exports, archivage, notifications, audit, tâches planifiées, formats, messages d'erreur, limitation de débit | CT-BUD-01 à 13 | 70 | P2 | C |
| **J** Concurrence et charge | Dépenses simultanées sur une ligne, rejeu, temps de réponse, volumes | 113, 240, CT-BUD-09, 11, 12 | 25 | P1 | C |
| **K** Écrans | 32 écrans à 1366 px et 390 px, clavier, contrastes, libellés, états vides et erreurs | toutes | 32 fiches | P3 | B à G |
| **L** Installation | Base neuve, mise à jour d'une base remplie, profils manquants, second démarrage | — | 10 | P2 | A |

### Précisions

**D — Branchements.** La Paie et la Trésorerie n'appelant pas le budget, leurs opérations se testent par l'écran et par les interfaces prévues pour elles. Une erreur côté budget ne doit jamais bloquer le module appelant (RG-BUD-039).

**H — Droits.** Le script appelle les 264 routes avec chacun des 16 comptes et compare la réponse à une table attendue. Cette table s'écrit à partir du § 3 de la spécification, pas à partir du code. Les seize comptes : les quinze profils et un compte sans profil. S'y ajoutent les comptes hors périmètre et les délégations échues.

**I — Tâches planifiées.** Les cinq tâches : retraits du plan de codification, établissement des rapports mensuels, rappels de remise des rapports, relances de la campagne, relance du comité. Pour chacune : elle se déclenche, elle ne fait rien deux fois, elle survit à l'erreur d'un dossier.

**J — Charge.** Deux documents fixent des seuils différents. La campagne retient les plus stricts, ceux du cahier des charges de l'ERP :

| Mesure | Cahier des charges de l'ERP | Critère CT-BUD-09 |
|---|---|---|
| Affichage d'un écran | 2 s | 3 s |
| Recherche | 3 s | 5 s |
| Rapport standard | 10 s | — |
| Utilisateurs simultanés | 1 000 | — |
| Transactions par minute | 5 000 | — |

L'exactitude sous concurrence se prouve sur le poste local. La tenue à 1 000 utilisateurs demande un serveur comparable à celui de la SODEPA (§ 11, décision 4).

---

## 6. Parcours de bout en bout (série M)

Neuf parcours joués à l'écran, chacun par les vrais profils, puis conservés comme tests automatisés. Ils se suivent sur une même histoire, de juillet 2026 à janvier 2028.

| Parcours | Trajet | Date simulée |
|---|---|---|
| **M1** Élaborer le budget 2027 | Lettre-circulaire → propositions → consolidation → arbitrage → groupe → DG → CA → décision exécutoire → crédits ouverts | juillet à décembre 2026 |
| **M2** Démarrer par import | Plan de codification et budget importés d'Excel → approbation → décision exécutoire | décembre 2026 |
| **M3** Acheter à la Direction Générale | Demande → visa → attribution → bon d'engagement → quatre signatures → commande → facture → liquidation → paiement | février 2027 |
| **M4** Dépenser en unité | Le ranch de Ndokayo engage, signe et liquide ; l'abattoir de Yaoundé n'en voit rien | février 2027 |
| **M5** Dépenses particulières | Mission et avance de 65 %, réparation, paie du mois, caisse B et justification | mars 2027 |
| **M6** Commencer l'année sans budget exécutoire | Régime transitoire au douzième, refus hors liste, puis passage au budget exécutoire | janvier 2027 |
| **M7** Réallouer des crédits | Un dossier par niveau : DAF et DG, comité, CA ; une urgence régularisée ; budget rectifié | avril 2027 |
| **M8** Rendre compte | Recettes, écarts expliqués, rapports du 5 et du 10, rapport trimestriel | avril 2027 |
| **M9** Clore et reporter | Restes traités, clôture par le DG, reports sur 2028, refus de toute dépense sur 2027 | décembre 2027, janvier 2028 |

M1 et M2 sont deux façons d'obtenir le budget 2027, et M6 part d'un exercice non exécutoire : ces trois parcours utilisent chacun leur base.

---

## 7. Environnement et données

**Environnement.** Une pile à part, avec ses propres conteneurs, ports et base : PostgreSQL, Keycloak, Redis, RabbitMQ, ClickHouse, MinIO et serveur de courriel. Elle ne touche pas aux bases de développement et disparaît à la fin.

**Mémoire.** Le poste avait 2,1 Go libres sur 15,3 le jour de ce plan. La pile, la suite Maven et les essais de charge ne tournent donc jamais ensemble, et il faut fermer les autres environnements avant de commencer.

**Horloge.** Les parcours couvrent dix-huit mois. Le module lit une horloge injectée, que l'outillage de la campagne peut décaler sans modifier le code livré. C'est la première chose à vérifier en série A. À défaut, il faudra une petite évolution réservée aux essais. Les jetons et le déclenchement des tâches planifiées restent, eux, à l'heure réelle.

**Comptes.** Environ 22 comptes fictifs, un par profil, avec en plus :

- un second agent du budget et un second directeur d'unité, pour les quatre yeux et le périmètre ;
- un délégataire et un titulaire dont l'affectation est échue ;
- un compte sans aucun droit budgétaire.

Onze profils ne sont rattachés à aucun poste (§ 3) : la série A les rattache pour les essais, et la SODEPA devra confirmer les postes réels.

**Données.** Deux exercices et trois structures (Direction Générale, ranch de Ndokayo, abattoir de Yaoundé), avec les montants du guide, dont la ligne « achat des vaccins » de 10 000 000 FCFA. Aucune donnée personnelle réelle. Pour la série J, un volume généré s'y ajoute : 5 000 lignes et 200 000 mouvements, à ajuster quand la SODEPA aura donné ses volumes.

**État de référence.** Une copie de la base est prise à la fin de chaque série P1. Une série rejouée repart de cette copie, pas de zéro.

---

## 8. Anomalies, arrêt et fin

| Gravité | Définition | Traitement |
|---|---|---|
| **Bloquante** | Montant faux, crédit dépassé, accès indu, perte de données, parcours impossible | La série s'arrête ; correction avant de reprendre |
| **Majeure** | Règle non respectée ou fonction inutilisable, sans montant faux | Corrigée pendant la campagne |
| **Mineure** | Gêne contournable, message peu clair | Groupée en fin de campagne |
| **Cosmétique** | Présentation | Listée, traitée selon le temps |

- **Une anomalie = un ticket** : story, compte utilisé, étapes, attendu, obtenu, capture ou réponse.
- **Une correction = un test** qui échoue avant et passe après, dans une PR vers `main`. On rejoue ensuite le cas, sa série et les parcours touchés.
- **Une question de procédure n'est pas une anomalie** : elle rejoint la liste des questions à la SODEPA.

**La campagne peut commencer quand** l'intégration continue est verte, que la pile démarre d'une base vide, que l'horloge se décale et que les cinq décisions du § 11 sont prises.

**La campagne est terminée quand :**

1. les 184 scénarios sont rattachés à un cas joué et réussi ;
2. la matrice des droits ne montre aucun écart non expliqué ;
3. il ne reste aucune anomalie bloquante ni majeure ouverte ;
4. journal, situation, écrans, exports et rapports donnent les mêmes montants ;
5. aucune ligne n'est dépassée sous accès simultanés ;
6. les seuils de temps de la série J sont mesurés, et tenus ou acceptés par écrit ;
7. les neuf parcours tournent en automatique, sans intervention ;
8. les anomalies restantes sont listées et acceptées.

---

## 9. Déroulé et charge

| Étape | Séries | Durée (Claude) | Résultat |
|---|---|---|---|
| 1. Préparer | A, L | 2 h | Pile, comptes, horloge, matrice story → cas |
| 2. Prouver le cœur | B, C, D | 4 h | Du budget chargé au paiement |
| 3. Verrouiller | H, J | 2 h 30 | Droits et concurrence |
| 4. Couvrir le reste | E, F, G | 3 h 30 | Réallocations, clôture, élaboration |
| 5. Transverse et écrans | I, K | 2 h 15 | Exports, archivage, audit, ergonomie |
| 6. Enchaîner | M | 1 h 30 | Neuf parcours automatisés |
| 7. Conclure | — | 30 min | Bilan et liste des réserves |
| 8. Recette (N) | — | à fixer | Démonstration et essais par la SODEPA |

Total : environ 16 heures, **hors corrections**. C'est un ordre de grandeur, calé sur les lots B3 à B5, qui ont demandé entre une et deux heures environ chacun, code, tests et essais d'écran compris. À recaler après l'étape 2, qui dira combien d'anomalies il faut attendre.

L'ordre place les droits et la concurrence avant les réallocations et l'élaboration : un défaut à cet endroit remettrait en cause tout le reste.

**Répartition proposée**

| Qui | Quoi |
|---|---|
| Claude | Outillage, cas de test, séries A à M, corrections, bilan |
| Testeur | Relecture des cas, parcours M3, M7 et M9 à la main, essais libres |
| Responsable du module | Décisions, arbitrage des anomalies, fusion des corrections |
| SODEPA | Recette N, réponses aux hypothèses |

---

## 10. Livrables

1. **Cahier de tests** : un fichier par série, avec pour chaque cas les données, les étapes et le résultat attendu.
2. **Matrice de traçabilité** : story → scénario → cas → résultat, avec les hypothèses citées.
3. **Scripts rejouables** : appels d'API, matrice des droits, contrôle des montants, parcours Playwright.
4. **Tickets d'anomalie** et corrections avec leur test.
5. **Bilan de campagne** : résultats par série, réserves, mesures de temps, recommandation de mise en recette.
6. **Procès-verbal de recette**, à signer avec la SODEPA.

---

## 11. Décisions prises avant de commencer

Les cinq recommandations ont été acceptées le 28 décembre 2026. Le dépôt `sodepa-aqa` restant introuvable, les tests d'écran sont dans `e2e/`, dans le dépôt du front.

| N° | Question | Recommandation | Sans réponse |
|---|---|---|---|
| 1 | **Que faire des tickets de QA ?** Voir l'annexe | Fermer les 30 tickets périmés et les 2 doublons, puis ouvrir un ticket par série. À voir d'abord avec la personne à qui ils sont assignés | Deux campagnes différentes avancent en parallèle |
| 2 | **Où ranger les tests d'écran ?** Le dépôt `sodepa-aqa`, cité dans la documentation, est introuvable avec l'accès actuel | Obtenir l'accès s'il existe ; sinon un dossier `e2e/` dans le dépôt du front | Les parcours ne peuvent pas être livrés |
| 3 | **Corriger pendant la campagne ou après ?** | Pendant, pour les anomalies bloquantes et majeures | Une série reste bloquée derrière sa première anomalie |
| 4 | **Où mesurer la charge ?** Le poste local ne peut pas simuler 1 000 utilisateurs | Un serveur de la taille prévue pour la SODEPA ; en attendant, une mesure indicative à 50 utilisateurs | Le critère 6 reste ouvert, comme réserve au bilan |
| 5 | **Attendre les réponses de la SODEPA ?** 49 stories sur 75 reposent sur au moins une hypothèse | Non : tester l'hypothèse retenue et citer son numéro dans le cas | La campagne n'a pas de date de départ |

---

## 12. Risques

| Risque | Parade |
|---|---|
| Une réponse de la SODEPA change une règle déjà testée | Chaque cas cite son hypothèse ; seuls ceux-là se rejouent |
| L'horloge ne se décale pas proprement | Vérifié en premier ; solution de repli au § 7 |
| Mémoire insuffisante sur le poste | Séries lancées l'une après l'autre ; charge sur un autre serveur |
| D'autres fusions changent la version testée | Figer la version au début de chaque étape, rejouer les parcours automatisés après chaque fusion |
| Modèles de documents provisoires (H-02) | Tester le contenu et l'archivage ; la mise en page attend les modèles officiels |

---

## Annexe — Tickets de QA existants

Les 44 tickets ouverts (#123 à #168, sauf #136 et #156) demandent de rédiger des cas de test. Tous sont assignés à la même personne. Seuls 6 portent sur le module actuel, et ils ne couvrent que 4 stories sur 75.

| Tickets | Sujet | Constat | Proposition |
|---|---|---|---|
| #124, #125 | Exercice (US-BUD-101) | Même contenu | Garder #124, fermer #125 ; série B |
| #123, #168 | Programmes et actions (US-BUD-104) | Même contenu | Garder #123, fermer #168 ; série B |
| #166, #167 | Natures et sources, structures (US-BUD-108, 107) | Valables | Garder ; série B |
| #126 à #135, #137 à #155, #157 | Anciennes fonctionnalités #1 à #22 | **Les 22 tickets d'origine sont fermés « non prévus »** ; huit de ces tickets de QA en répètent un autre | Fermer les 30 |
| #158 à #165 | Démarrage, agents, cheptel, achats, RH, circuits | Hors du module budget | Laisser ouverts, hors campagne |

Parmi les 30 tickets à fermer, plusieurs sujets existent dans le module actuel sous une autre forme. Ils sont repris ainsi :

| Sujet | Repris par |
|---|---|
| Import et export Excel (#129, #138) | Séries B et I |
| Réservation et concurrence (#130, #139) | Séries C et J |
| Cycle de vie des engagements (#131, #140) | Série C |
| Dérogations (#132, #141) | Régime transitoire et mesure conservatoire, séries C et E |
| Virements et réallocations (#133, #142) | Série E |
| Rapprochement comptable (#134, #143) | Séries D et F |
| Clôture et reports (#135, #145) | Série F |
| Écarts et alertes (#137, #147), tableau de situation (#146) | Séries C et F |
| Rejeu des intégrations (#144) | Séries D et J |
| Piste d'audit (#148) | Série I |
| Règles de contrôle (#155) | Paramètres et pièces exigées, séries B et C |
| Masse salariale, investissement, trésorerie prévisionnelle, prévisions, simulations, multi-sociétés (#149 à #154) | Rien : absents du module actuel |
