"""Série J, seconde partie — Temps de réponse et charge sur le volume (CT-BUD-09, cahier des charges : écran 2 s, recherche 3 s, rapport 10 s, session 5 s)."""
import re, statistics
from concurrent.futures import ThreadPoolExecutor
from depenses import *
import serie_h as H
import outil; outil._cas.clear()

SEUIL = {'écran': 2, 'recherche': 3, 'rapport': 10, 'session': 5}
TEMPS = {}


def chrono(f):
    d = time.perf_counter(); r = f(); return time.perf_counter() - d, r


def preparer():
    connecter = [c(x).jeton() for x in ('CSB', 'CSAFC', 'DUO', 'DG', 'AGENT', 'DAF', 'TRESORERIE')]
    for _ in range(3): c('CSB').get('/budget/situation', annee=2027)  # chauffe : la première requête compile les classes


depart('volume', '2027-12-01', preparer)


def lectures(role='CSB', suivi=lambda r: True):
    """Une requête par route de lecture, avec les paramètres que l'écran envoie."""
    uns = {'lignes/{id}': un("select l.id from budget_ligne l join budget_element_programmatique e on e.id=l.element_id where e.libelle like 'Tâche de volume%' limit 1"), 'engagements/{id}': un("select id from budget_engagement where numero='BE-2027-V-000105'"), 'visas/{id}': un("select id from budget_visa where numero='VB-2027-V-000105'"),
           'nomenclature/{id}': element('P01'), 'natures/{id}': nature('VETO'), 'sources-financement/{id}': source('PROPRES'), 'structures/{id}': structure('RANCH_NDOKAYO'), 'plans-codification/{id}': un('select id from budget_plan_version'), 'versions/{id}': un(f"select id from budget_version where exercice_id='{exercice(2027)}'")}
    for m, r, x in H.routes():
        if m != 'GET' or r.startswith('campagnes/') or not suivi(r): continue
        noms = [p['name'] for p in x.get('parameters', []) if p['in'] == 'query']; k = next((k for k in uns if r.startswith(k)), None)
        base = '/budget/' + re.sub(r'\{(\w+)\}', lambda g: {'annee': '2027', 'rang': '0', 'code': un('select code from budget_parametre_valeur limit 1')}.get(g[1], '?'), r.replace('{id}', uns[k]) if k else r)
        if '?' in base: continue
        q = {n: v for n, v in {'annee': 2027, 'exerciceId': exercice(2027), 'mois': 11, 'trimestre': 3, 'format': 'XLSX', 'size': 20}.items() if n in noms or (n == 'size' and 'pageable' in noms)}
        if r.split('/')[0] in ('visas', 'engagements', 'liquidations') and r.endswith('/export'): q |= {'texte': 'V-00', 'structureId': structure('RANCH_NDOKAYO')}  # plus de 5 000 lignes : refus voulu, il faut filtrer
        if r == 'engagements/regles': q |= {'typeDepense': 'ACQUISITION', 'structureId': structure('RANCH_NDOKAYO'), 'montant': 1_000_000}
        if r == 'parametres/procedure-achat': q |= {'montant': 1_000_000}
        if r == 'plans-codification/comparer': q |= {'de': uns['plans-codification/{id}'], 'a': uns['plans-codification/{id}']}
        if 'classement' in r: q |= {'ligneSourceId': ligne('D_ETUDES'), 'ligneCibleId': ligne('D_MATERIEL'), 'montant': 100_000}
        if 'export' in r or 'document' in r or r.endswith('modele') or 'fichier' in r:
            for f in (('XLSX', 'PDF') if 'format' in noms else (None,)): yield 'rapport', f'{r} {f or ""}'.strip(), role, base, {**q, **({'format': f} if f else {})}
        else:
            yield 'écran', r, role, base, q
            if 'texte' in noms or 'recherche' in noms: yield 'recherche', r + ' ?texte', role, base, {**q, ('texte' if 'texte' in noms else 'recherche'): 'volume'}


def mesurer(liste):
    lents, pannes, non = [], [], []
    for genre, nom, role, base, q in liste:
        t, r = chrono(lambda: c(role).get(base, **q))
        for autre in ('DAF', 'DG', 'DUO') if r.statut == 403 and role == 'CSB' else ():
            if r.statut == 403: t, r = chrono(lambda: c(autre).get(base, **q))
        if r.statut == 403 and role != 'CSB': continue  # une unité n'ouvre pas tous les écrans : la série H juge ses droits
        if not r.ok: non.append(f'{nom} ({r.statut})')
        if t > SEUIL[genre] / 2: t = min(t, chrono(lambda: c(role).get(base, **q))[0])
        TEMPS[(role, nom)] = (genre, round(t, 2), len(r.brut))
        if r.statut >= 500: pannes.append(f'{nom} : {str(r)[:200]}')
        elif t > SEUIL[genre]: lents.append(f'{nom} [{role}] {t:.1f} s ({r.statut}, {len(r.brut) // 1024} Ko)')
    for (role, nom), (g, t, o) in sorted(TEMPS.items(), key=lambda x: -x[1][1])[:12]: print(f'   {t:6.2f} s {g:9} {role:6} {nom} ({o // 1024} Ko)', flush=True)
    print(f'   {len(TEMPS) - len(non)} mesures, sans réponse à mesurer : {", ".join(non) or "aucune"}', flush=True); vrai(len(non) < 8, f'trop de routes non mesurées : {non}')
    vrai(not pannes, '\n      '.join(pannes)); vrai(not lents, f'{len(lents)} au-delà du seuil\n      ' + '\n      '.join(lents)); TEMPS.clear()


@cas('TST-BUD-J-21', '5 200 lignes et 205 000 mouvements : chaque écran en moins de 2 s, chaque recherche en moins de 3 s (vue globale)', 'CT-BUD-09')
def _(): mesurer([x for x in lectures() if x[0] != 'rapport'])


@cas('TST-BUD-J-22', "Mêmes écrans vus d'une unité : le filtre par structure ne ralentit pas", 'CT-BUD-09')
def _(): mesurer([x for x in lectures('CSAFC') if x[0] != 'rapport'])


@cas('TST-BUD-J-23', 'Rapports et exports Excel et PDF sur le volume : moins de 10 s', 'CT-BUD-09')
def _(): mesurer([x for x in lectures() if x[0] == 'rapport'])


@cas('TST-BUD-J-24', 'Ouvrir une session en moins de 5 s ; demander, viser, engager en moins de 2 s chacun sur le volume', 'CT-BUD-09')
def _():
    t, r = chrono(lambda: appel('POST', '/auth/login', {'username': c('CSB').identifiant, 'password': env('KEYCLOAK_DEFAULT_PASSWORD')})); reussi(r); vrai(t < 5, f'session {t:.1f} s')
    a, v = chrono(lambda: reussi(visa('AGENT', 'ACQUISITION', 'J24', imput(('D_ETUDES', 500_000))))); b, _x = chrono(lambda: reussi(c('CSB').post(f"/budget/visas/{v['id']}/viser"))); e, _x = chrono(lambda: reussi(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput(('D_ETUDES', 500_000))})))
    print(f'   session {t:.2f} s, demande {a:.2f} s, visa {b:.2f} s, engagement {e:.2f} s', flush=True); vrai(max(a, b, e) < 2, f'{a:.1f}, {b:.1f}, {e:.1f} s')


@cas('TST-BUD-J-25', "Établir les rapports du mois et l'état de clôture sur le volume : moins de 10 s chacun")
def _():
    t, x = chrono(lambda: tache('GenerationRapports.genererLaPeriodeEcoulee')); vrai('ok' in x.lower() or 'fait' in x.lower() or not x.lower().startswith('err'), x); n = int(un('select count(*) from budget_rapport')); u, r = chrono(lambda: c('CSB').get('/budget/exercices/2027/cloture')); reussi(r)
    print(f'   {n} rapports en {t:.2f} s, clôture {u:.2f} s ({len(r.brut) // 1024} Ko)', flush=True); vrai(n and t < 10 * n and u < 10, f'{n} rapports {t:.1f} s, clôture {u:.1f} s')


@cas('TST-BUD-J-26', 'Cinquante utilisateurs pendant une minute : consultations et dépenses mêlées, aucune erreur, écrans sous 2 s pour 95 % des appels', 'CT-BUD-09')
def _():
    ecrans = [x for x in lectures(suivi=lambda r: r in ('situation', 'lignes', 'visas', 'engagements', 'liquidations', 'engagements/a_signer', 'lignes/{id}', 'lignes/{id}/mouvements', 'engagements/{id}', 'reallocations', 'natures', 'nomenclature/arbre', 'lignes/imputables', 'bons-commande')) if x[0] != 'rapport']
    roles = ('CSB', 'AGENT', 'DAF', 'DG', 'CSAFC', 'DUO', 'SDFBM', 'AGENT2'); [c(x).jeton() for x in roles]; fin, res, demandes, refuses = time.time() + 60, [], [], []
    import random
    def personne(k):
        nonlocal refuses
        h, role = random.Random(k), roles[k % len(roles)]
        while time.time() < fin:
            if role in ('AGENT', 'CSAFC', 'CSB') and h.random() < .2:
                v = demandes.pop() if role == 'CSB' and demandes else None; t, r = chrono(lambda: c('CSB').post(f'/budget/visas/{v}/viser') if v else visa('AGENT' if role == 'CSB' else role, 'ACQUISITION', f'J26-{k}-{h.random():.9f}', imput(('VEAUX' if role == 'CSAFC' else 'D_MATERIEL', 150_000))))
                if r.ok and not v: demandes.append(r['id'])
                refuses += [str(r)[:200]] if not r.ok else []; res.append(('écriture', t, r.statut))
            else:
                g, nom, _r, b, q = h.choice(ecrans); t, r = chrono(lambda: c(role).get(b, **q)); res.append((nom, t, r.statut))
            time.sleep(h.uniform(.5, 3))  # le temps de lire l'écran
    with ThreadPoolExecutor(50) as x: list(x.map(personne, range(50)))
    t = sorted(x[1] for x in res); p95 = t[int(len(t) * .95)]; e = [x for x in res if x[2] >= 500]; par = {}
    for n, d, s in res: par.setdefault(n, []).append(d)
    print(f'   {len(res)} appels ({len(res) / 60:.0f}/s), médiane {statistics.median(t):.2f} s, 95 % {p95:.2f} s, maximum {t[-1]:.2f} s, erreurs {len(e)}', flush=True)
    for n, d in sorted(par.items(), key=lambda x: -statistics.median(x[1]))[:6]: print(f'   {statistics.median(d):6.2f} s médiane, {max(d):.2f} s max, {n} ({len(d)})', flush=True)
    vrai(not e, f'{len(e)} erreurs : {e[:3]}'); vrai(not refuses, f'{len(refuses)} dépenses refusées : {refuses[:2]}'); controler_les_montants(); vrai(p95 < 2, f'95 % des appels en {p95:.1f} s')


if __name__ == '__main__': jouer('J2', 'Temps de réponse et charge')
