# Campagne de tests du budget

Scripts rejouables de la campagne décrite dans `docs/budget/tests/`. Ils appellent
l'API réelle, sur une pile jetable et une horloge que l'on règle.

## Démarrer

```bash
./pile.sh demarrer                    # PostgreSQL, Keycloak, Redis, RabbitMQ, ClickHouse, MinIO (conteneurs campagne-*)
SEMER=true ./serveur.sh &             # premier lancement : API sur 8085, base peuplée
python comptes.py && python -c "from outil import *; photo('comptes')"
python jeu.py                         # photos « referentiels » et « executoire »
python volume.py                      # facultatif : photo « volume », pour serie_j2
```

Ensuite `./serveur.sh &` suffit. Prérequis : Docker, JDK 21, Python 3 avec
`psycopg2`, `openpyxl` et `pypdf`, et le `.env` du dépôt. `./pile.sh arreter`
supprime tout.

## Jouer

```bash
python serie_c.py            # une série entière
python serie_c.py 205-05     # un cas : son résultat remplace l'ancien
python traceabilite.py       # matrice scénario → cas ; échoue s'il en manque un
python cahier.py             # cahier de tests
```

Une seule série à la fois : elles partagent la base et l'horloge.

| Série | Objet |
|---|---|
| B | Référentiels, plan, import, exercice |
| C, C2 | Dépenses, du visa au paiement |
| D | Branchements avec les achats et la comptabilité |
| E | Réallocations |
| F | Recettes, rapports, clôture |
| G | Élaboration du budget |
| H | Droits : chaque route, chaque profil |
| I | Exports, saisies hostiles, audit, débit |
| J, J2 | Accès simultanés ; temps de réponse sur un gros volume |
| L | Installation, mise à jour, pannes (démarre l'API elle-même) |
| K, M | Écrans et parcours : dépôt du front, dossier `e2e/` |

## Écrire un cas

`@cas('TST-BUD-205-05', 'ce qui est vérifié', 'H-14')`, puis `reussi(…)`,
`refus(réponse, 409, code='…')`, `attend(obtenu, attendu)`. `depart(photo, date)`
dit de quelle copie de la base partent les cas suivants. `controler_les_montants()`
recalcule chaque compteur depuis le journal. Les personnes se désignent par leur
rôle (`c('DUO')`) : leur nom se lit en base.
