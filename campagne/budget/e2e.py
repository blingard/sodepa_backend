"""Pont entre la campagne et les tests d'écran (dépôt du front, dossier e2e/) : pose la base et l'horloge, et dit qui est qui.

  python e2e.py photos [nom…]            construit les photos des écrans et des parcours (ecrans, elaboration, transitoire, restes)
  python e2e.py poser <photo> [date]     rend une photo de la base, règle l'horloge, écrit target/campagne/e2e.json
  python e2e.py horloge [date]           règle l'horloge (heure réelle sans date)
  python e2e.py tache <Classe.methode>   lance une tâche planifiée
  python e2e.py decider [APPROUVED]      fait décider les demandes en attente par les personnes désignées
  python e2e.py a_decider                identifiants des personnes qui ont une demande à décider (JSON)
  python e2e.py completer                crée les référentiels qui manquent (sauf le plan de codification)
  python e2e.py situation <ligne>…       montants des lignes du jeu, lus en base (JSON)
  python e2e.py classeur <plan|budget> <fichier> [année]   écrit un classeur à importer
"""
import sys
from depenses import *

FICHE = os.path.join(RACINE, 'target', 'campagne', 'e2e.json')


def ecrire(photo_, date=None):
    r = {'photo': photo_, 'horloge': date, 'comptes': {k: c(k).identifiant for k in [*ROLES, *NOUVEAUX] if poste_de(k) and titulaire(poste_de(k))}, 'taches': list(outil_taches())}
    if photo_ == 'ecrans':
        import ecrans; r['objets'] = ecrans.objets()
    with open(FICHE, 'w', encoding='utf-8') as f: json.dump(r, f, ensure_ascii=False, indent=1)


def outil_taches():
    """Tâches de validation du peuplement : elles ne concernent pas les tests."""
    return [x[0] for x in psql("select id from workflows_taches where statut='PENDING'")]


def _elaboration(): rendre('referentiels'); ignorer_les_taches_en_cours(); horloge('2026-07-01'); budgets((2026,))
def _transitoire(): rendre('referentiels'); ignorer_les_taches_en_cours(); horloge('2026-12-28'); budgets((2026,)); soumis(importer(2027, classeur_budget(annee=2027))); horloge('2027-01-10')
def _restes():
    import serie_f; rendre('executoire'); ignorer_les_taches_en_cours(); horloge('2026-12-15'); serie_f.restes_de_2026()
def _ecrans():
    import ecrans; ecrans.construire()
PHOTOS = {'elaboration': _elaboration, 'transitoire': _transitoire, 'restes': _restes, 'ecrans': _ecrans}


def completer_referentiels():
    """Ce que le parcours « démarrer par import » n'a pas créé à l'écran."""
    sb = c('CSB')
    for a in (2026, 2027):
        if not exercice(a): soumis(sb.post('/budget/exercices/init_create', {'annee': a}))
    for k, (t, l, b) in SOURCES.items():
        if not source(k): soumis(sb.post('/budget/sources-financement/init_create', {'type': t, 'libelle': l, 'bailleur': b}))
    for code, (poste, service) in STRUCTURES.items():
        if not structure(code): soumis(sb.post('/budget/structures/init_create', {'uniteId': unite_id(code), 'ordonnateurPosteId': poste_id(poste), 'serviceEngagementUniteId': unite_id(service)}))
    for k, (l, s, sens, cpt) in NATURES.items():
        if not nature(k): soumis(sb.post('/budget/natures/init_create', {'libelle': l, 'section': s, 'sens': sens, 'compteCode': cpt}))


def reprendre_les_taches():
    import outil
    with open(FICHE, encoding='utf-8') as f: outil._etrangeres = set(json.load(f)['taches'])


def main(ordre, *a):
    if ordre == 'photos':
        for n in a or PHOTOS:
            horloge(); PHOTOS[n](); photo(n); print('photo', n, flush=True)
        return
    if ordre == 'poser':
        horloge(); rendre(a[0]); ecrire(*a[:2]); a[1:] and horloge(a[1])
    elif ordre == 'horloge':
        horloge(*a)
        with open(FICHE, encoding='utf-8') as f: r = json.load(f)
        with open(FICHE, 'w', encoding='utf-8') as f: json.dump({**r, 'horloge': a[0] if a else None}, f, ensure_ascii=False, indent=1)
    elif ordre == 'tache': print(tache(a[0]))
    elif ordre == 'decider':
        reprendre_les_taches(); l = decider(decision=a[0] if a else 'APPROUVED'); mauvais = [f'{e} : {r}' for e, _q, r in l if r is None or not r.ok]; print(len(l), 'décision(s)'); vrai(l and not mauvais, str(mauvais or 'aucune demande en attente'))
    elif ordre == 'a_decider':
        with open(FICHE, encoding='utf-8') as f: v = set(json.load(f)['taches'])
        print(json.dumps(sorted({x[1] for x in psql("select t.id, u.username from workflows_taches t join utilisateurs u on u.id=t.assigne_utilisateur_id where t.statut='PENDING'") if x[0] not in v})))
    elif ordre == 'completer': reprendre_les_taches(); completer_referentiels()
    elif ordre == 'situation': print(json.dumps({k: dict(zip(('ouvert', 'misDeCote', 'engage', 'liquide', 'paye', 'realise', 'disponible'), situation(*k.split(':')) if ':' in k else situation(k))) for k in a}))
    elif ordre == 'classeur':
        with open(a[1], 'wb') as f: f.write(classeur_plan() if a[0] == 'plan' else classeur_budget(annee=int(a[2])))
    else: sys.exit(__doc__)


if __name__ == '__main__': main(*sys.argv[1:])
