# Bilan de la campagne de tests — module Gestion budgétaire

Campagne jouée les 28 et 29 décembre 2026, d'après le [plan](plan-campagne.md). Version testée : `main` après le lot B5, puis la branche `test/campagne-budget` avec ses corrections.

## 1. Conclusion

**Le module peut passer en recette avec la SODEPA.** Les 184 scénarios des user stories sont prouvés sur une API réelle, et il ne reste aucune anomalie bloquante ni majeure ouverte dans le budget. La tenue à 1 000 utilisateurs n'est pas mesurée : c'est la principale réserve.

| Critère de fin (plan, § 8) | Résultat |
|---|---|
| 1. Chaque scénario est rattaché à un cas réussi | Tenu : 184 sur 184 ([matrice](matrice-tracabilite.md)) |
| 2. Matrice des droits sans écart inexpliqué | Tenu : 272 routes × 17 comptes |
| 3. Aucune anomalie bloquante ni majeure ouverte | Tenu dans le budget ; deux restent ouvertes dans d'autres modules (§ 4) |
| 4. Journal, situation, écrans, exports et rapports donnent les mêmes montants | Tenu : montants recalculés depuis le seul journal des mouvements |
| 5. Aucune ligne dépassée sous accès simultanés | Tenu : 17 cas de concurrence et de rejeu |
| 6. Seuils de temps mesurés | Tenus à 50 utilisateurs ; 1 000 utilisateurs non mesurés |
| 7. Neuf parcours automatisés | Tenu : les neuf passent sans intervention |
| 8. Anomalies restantes listées | Oui (§ 4) ; leur acceptation revient au responsable du module |

## 2. Résultats par série

| Série | Objet | Cas | Réussis |
|---|---|---|---|
| B | Référentiels et ouverture du budget | 76 | 76 |
| C | Dépenses, du visa au paiement | 88 | 88 |
| D | Branchements avec les Achats et la Comptabilité | 21 | 21 |
| E | Réallocations | 30 | 30 |
| F | Recettes, rapports, clôture et reports | 34 | 34 |
| G | Élaboration du budget | 32 | 32 |
| H | Droits : chaque route, chaque profil | 11 | 11 |
| I | Exigences transverses : exports, audit, messages, saisies hostiles | 11 | 11 |
| J | Concurrence, temps de réponse, 50 utilisateurs | 23 | 23 |
| K | 32 écrans : bureau, téléphone, clavier, panne, base vide | 182 | 182 |
| L | Installation, mise à jour, services arrêtés | 8 | 8 |
| M | Neuf parcours complets à l'écran | 9 | 9 |
| **Total** | | **525** | **525** |

Toutes les séries ont été rejouées le 29 décembre sur la version finale, à partir d'une installation neuve. Un seul cas a échoué à ce passage : TST-BUD-111-07, dont le jeu de données dépendait de la date du jour. Le jeu est corrigé et la série B a été rejouée en entier.

Le détail de chaque cas est dans le [cahier de tests](cahier-de-tests.md). La série A (préparation) n'a pas de cas : elle a produit la pile, les comptes, l'horloge et le jeu de données.

## 3. Anomalies corrigées

| Ticket | Gravité | Ce qui n'allait pas |
|---|---|---|
| #287 | Bloquante | En production, la politique de sécurité bloquait la feuille de style : toute l'application s'affichait sans mise en forme. |
| #272 | Majeure | Un montant décimal était tronqué sans prévenir : 10,5 devenait 10. |
| #273 | Majeure | Le DG recevait au démarrage tous les droits du budget. Il pouvait signer à la place de la SDFBM, puis ne plus pouvoir signer à la sienne. |
| #274 | Majeure | La même demande visée deux fois mettait le crédit de côté deux fois. |
| #275 | Majeure | La même pièce engagée directement deux fois doublait l'engagement. |
| #276 | Majeure | Personne ne pouvait valider un point de contrôle des engagements. |
| #277 | Majeure | Un intérim donnait aussi accès au budget de la structure du poste habituel. |
| #279 | Majeure | Les rédacteurs d'une demande d'achat ne pouvaient pas choisir la ligne budgétaire. |
| #280 | Majeure | Joindre les factures proforma d'un dossier d'achat échouait toujours. |
| #282 | Majeure | L'export PDF du projet de performance annuel échouait toujours. |
| #283 | Majeure | Le journal d'audit ne gardait pas la valeur remplacée par une modification. |
| #285 | Majeure | Clôture et rapprochement mettaient jusqu'à 12 s sur un exercice chargé ; ils répondent en 1 s environ. |
| #286 | Majeure | Stockage des documents arrêté : la pièce jointe était perdue et l'opération réussissait quand même. |
| #278 | Mineures | Quinze défauts de règle, de message ou d'écran, listés dans le ticket. |

Chaque correction du code a un test automatique qui échouait avant et passe après.

La suite automatique du back a ensuite refusé deux de ces corrections, parce que la règle du dépôt veut une seule permission par route. Elles ont été reprises :

- libérer un crédit suit la nouvelle permission `LIBERER_BUDGET_VISA` (service qui vise et ordonnateur de l'unité) ;
- la liste des lignes à imputer suit `LISTER_LIGNES_IMPUTABLES`, donnée à tout poste qui rédige une demande.

## 4. Ce qui reste

**Hors du budget, à traiter par l'équipe**

- **#281, moteur de validation** : un valideur intermédiaire peut approuver une demande d'achat, mais pas la rejeter.
- **#284, audit, à traiter avant la mise en service** : quand ClickHouse hésite, des traces partent dans une file d'échecs que rien ne relit. L'opération reste en base avec son auteur et sa date, mais elle peut manquer au journal d'audit (CT-BUD-02). La file prend aussi du retard sous charge.
- Une délégation s'affiche « active » dès sa création, alors qu'elle attend une validation.

**Dans le budget, à décider (#278)**

Treize points mineurs, sans effet sur les montants. Les trois qui se verront le plus vite :

- un visa refusé sur une demande d'achat ne peut pas être redemandé : la demande est à refaire ;
- sous régime transitoire, l'écran signale en rouge un disponible de 0 FCFA alors que le douzième permet la dépense ;
- un budget de plus de 5 000 lignes ne s'exporte pas en un seul fichier.

**À confirmer par la SODEPA**

Les cas citent l'hypothèse sur laquelle ils reposent (H-01 à H-31). Une réponse différente oblige à rejouer ces cas, et eux seuls.

**Non testé**

- La tenue à 1 000 utilisateurs et 5 000 transactions par minute.
- Le second facteur d'authentification : le profil l'active sur le compte, mais aucun code du back ne le lit. L'exiger revient à la configuration de Keycloak.
- Les navigateurs autres que Chromium.
- La lecture des documents produits (visa, bon, décision) par les services de la SODEPA : leurs modèles officiels manquent (H-02).

## 5. Mesures

Exercice de 5 224 lignes, 46 656 visas, 41 472 bons d'engagement et 205 216 mouvements, sur le poste de développement.

| Mesure | Seuil | Plus lent mesuré |
|---|---|---|
| Afficher un écran | 2 s | 1,0 s (clôture), 0,5 s pour le suivant |
| Rechercher | 3 s | 0,3 s |
| Exporter ou établir un rapport | 10 s | 4,7 s (visas en Excel) |
| Ouvrir une session | 5 s | 0,1 s |
| Demander, viser, engager | 2 s chacun | 0,3 s |

À 50 utilisateurs pendant une minute : 1 634 appels, aucune erreur, 95 % des réponses en moins de 0,7 s, la plus lente en 1,5 s.

| Installation | Durée |
|---|---|
| Base neuve, peuplement compris | 2 min 30 |
| Démarrages suivants | 1 min 15 |
| Mise à jour d'une base d'avant les réallocations | 1 min 20 |

Ces temps sont indicatifs : le poste portait aussi la base et tous les services.

## 6. Avant la mise en service

1. **Rattacher les profils aux postes.** Seuls les profils du DG, du DAF, de la SDFBM et du chef du budget le sont d'office. Les onze autres n'ont aucun titulaire.
2. **Compléter les profils d'une base existante.** Le démarrage ne modifie jamais un profil déjà créé : sur une base d'avant les réallocations, 102 droits manquent, répartis sur 11 profils (la série L les liste). La nouvelle permission `LIBERER_BUDGET_VISA` en fait partie : sans elle, personne ne libère un crédit. Une installation neuve n'est pas concernée.
3. **Laisser la purge au démarrage éteinte** : `SODEPA_PURGE_ON_STARTUP` vaut `false` par défaut. À `true`, elle vide la base à chaque démarrage ; le profil `test` l'active d'office.
4. **Surveiller le stockage des documents.** S'il s'arrête, les opérations avec pièce jointe sont désormais refusées, avec un message clair.
5. **Décliner chaque programme en tâches** avant l'élaboration : un programme sans tâche ne peut pas transmettre son avant-projet.
6. **Saisir la paie, les paiements et les encaissements à l'écran.** Les modules Paie et Trésorerie n'appellent pas le budget. La SODEPA doit confirmer que cela lui convient.

## 7. Recommandation

1. Fusionner les deux PR de la campagne.
2. Faire rejouer à la main les parcours M3, M7 et M9 par une autre personne : Claude a écrit à la fois le code et les tests.
3. Organiser la recette avec la SODEPA (série N), en commençant par les règles posées en hypothèse.
4. Mesurer la charge sur un serveur de la taille prévue avant d'ouvrir l'application à toutes les unités.
