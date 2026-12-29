"""Série L — Installation : base neuve, second démarrage, profils manquants, base d'une version antérieure, débit, dépendance arrêtée.

Cette série démarre et arrête elle-même l'API (port 8085) : ne rien lancer d'autre pendant ce temps.
VIEUX=<dossier> : copie compilée d'une version antérieure du dépôt, pour l'essai de mise à jour.
"""
import re, shutil
from depenses import *
import comptes, jeu

JOURNAL = os.path.join(RACINE, 'target', 'campagne', 'api.log')
BASH = shutil.which('bash') if os.name != 'nt' else r'C:\Program Files\Git\bin\bash.exe'
BUDGET = [x[0] for x in psql("select table_name from information_schema.tables where table_schema='public' and table_name like 'budget\\_%' order by 1")]
CONNUES = ('EmailChannelAdapter', 'NOTIF-DLQ', 'DiscoveryClient', 'memory limit exceeded')  # aucun serveur de courriel dans la pile ; ClickHouse y est bridé en mémoire (#284)
_api = []


def arreter():
    for l in subprocess.run(['netstat', '-ano'], capture_output=True, text=True, errors='replace').stdout.splitlines():
        if ':8085 ' in l and 'LISTEN' in l: subprocess.run(['taskkill', '/F', '/PID', l.split()[-1]] if os.name == 'nt' else ['kill', l.split()[-1]], capture_output=True)
    for p in _api: p.wait(20)
    _api.clear(); time.sleep(2)


def demarrer(**variables):
    """Démarre l'API et attend la fin du démarrage. Rend (secondes, lignes d'erreur inattendues)."""
    arreter(); d = time.time(); s = open(JOURNAL, 'w', encoding='utf-8'); shutil.copytree(os.path.join(RACINE, 'src', 'main', 'resources'), os.path.join(RACINE, 'target', 'classes'), dirs_exist_ok=True)
    _api.append(subprocess.Popen([BASH, os.path.join(ICI, 'serveur.sh')], stdout=s, stderr=subprocess.STDOUT, env={**os.environ, **variables})); outil_jetons()
    while time.time() - d < 420:
        t = lire()
        if 'Started ErpApplication' in t and 'ApplicationReady' in t: time.sleep(2); return time.time() - d, erreurs()
        if _api[-1].poll() is not None: raise Ecart('l\'API ne démarre pas : ' + t[-1500:])
        time.sleep(2)
    raise Ecart('démarrage trop long : ' + lire()[-800:])


def lire():
    with open(JOURNAL, encoding='utf-8', errors='replace') as f: return f.read()
def erreurs(): return [l[:260] for l in lire().splitlines() if ' ERROR ' in l and not any(k in l for k in CONNUES)]
def outil_jetons():
    import outil; outil._jetons.clear(); comptes._cache.clear()


def base_vide():
    subprocess.run(['docker', 'exec', '-i', 'campagne-pg', 'psql', '-U', env('DB_USERNAME'), '-d', 'postgres', '-c', 'drop database if exists sodepa (force)', '-c', 'create database sodepa template template0'], capture_output=True, check=True)
    subprocess.run(['docker', 'exec', 'campagne-redis', 'redis-cli', '-a', env('REDIS_PASSWORD'), 'flushall'], capture_output=True)


def royaume(nom):
    """Un royaume Keycloak neuf, par le script d'initialisation du dépôt."""
    import hashlib; adm = hashlib.sha256((env('DB_PASSWORD') + 'campagne-budget').encode()).hexdigest()[:20]; kc = 'quay.io/keycloak/keycloak:26.0.0'
    subprocess.run(['docker', 'exec', '-e', 'P=' + adm, 'campagne-kc', 'bash', '-c', f'cd /opt/keycloak/bin && ./kcadm.sh config credentials --server http://localhost:8080 --realm master --user admin --password "$P" >/dev/null 2>&1; ./kcadm.sh delete realms/{nom} >/dev/null 2>&1; true'], capture_output=True, env={**os.environ, 'MSYS_NO_PATHCONV': '1'})
    r = subprocess.run(['docker', 'run', '--rm', '--network', 'campagne-budget', '-e', 'KEYCLOAK_URL=http://campagne-kc:8080', '-e', 'KEYCLOAK_ADMIN=admin', '-e', 'KEYCLOAK_ADMIN_PASSWORD=' + adm, '-e', 'KEYCLOAK_REALM=' + nom, '-e', 'KEYCLOAK_CLIENT_ID=sodepa', '-e', 'KEYCLOAK_CLIENT_SECRET=' + env('KEYCLOAK_CLIENT_SECRET'),
                        '-v', os.path.join(RACINE, 'scripts', 'keycloak-init.sh').replace('\\', '/') + ':/keycloak-init.sh:ro', '--entrypoint', '/bin/bash', kc, '/keycloak-init.sh'], capture_output=True, text=True, errors='replace')
    vrai(not r.returncode, 'royaume : ' + (r.stdout + r.stderr)[-400:])


DROITS = "select f.code, p.permission from iam_profils_fonctionnels f join {t} p on p.{k}=f.id order by 1,2"
def droits(base='sodepa'):
    t, k = psql("select c.table_name, c.column_name from information_schema.columns c where c.table_name in (select table_name from information_schema.columns where column_name='permission' and table_name like 'iam_profil%') and c.column_name like 'profil%id'", base)[0]
    return {tuple(x) for x in psql(DROITS.format(t=t, k=k), base)}
def points(base='sodepa'): return sorted(map(tuple, psql('select type_depense, libelle, actif from budget_point_controle', base)))
def parametres(base='sodepa'): return sorted(map(tuple, psql('select * from (select code, valeur from budget_parametre_valeur) x', base)))
def comptages():
    t = BUDGET + ['iam_profils_fonctionnels', 'iam_profils_postes', 'postes', 'affectations_postes', 'utilisateurs', 'unites_organisationnelles', 'rh_employes', 'workflows_definitions']
    presentes = {x[0] for x in psql("select table_name from information_schema.tables where table_schema='public'")}; return {x: int(un(f'select count(*) from {x}')) for x in t if x in presentes}


R = {'ROYAUME': 'sodepa-neuf'}


@cas('TST-BUD-L-01', "Base vide, Keycloak vide : l'application démarre et se peuple sans erreur ; le budget est prêt et sans donnée")
def _():
    arreter(); horloge(); royaume(R['ROYAUME']); base_vide(); t, e = demarrer(SEMER='true', **R); vrai(not e, '\n'.join(e[:6])); print(f'   démarrage et peuplement en {t:.0f} s', flush=True)
    n = comptages(); print('  ', {k: v for k, v in n.items() if v}, flush=True); vrai(set(BUDGET) <= set(n), f'tables absentes : {set(BUDGET) - set(n)}'); vrai(n['budget_point_controle'] and n['budget_parametre_valeur'] is not None and n['budget_exercice'] == 0, str(n))
    p = {x[0] for x in droits()}; vrai({x[1] for x in ROLES.values() if x[1]} | {x[2] for x in NOUVEAUX.values()} <= p, f'profils absents : {p}'); globals()['NEUVE'] = n


@cas('TST-BUD-L-02', "Second démarrage avec peuplement : rien de doublé, rien de modifié")
def _():
    a, d, p = comptages(), droits(), points(); t, e = demarrer(SEMER='true', **R); vrai(not e, '\n'.join(e[:6])); b = comptages(); attend({k: (a[k], b[k]) for k in a if a[k] != b[k]}, {}, 'nombres changés'); attend(droits(), d, 'droits'); attend(points(), p, 'points de contrôle'); print(f'   second démarrage en {t:.0f} s', flush=True)


@cas('TST-BUD-L-03', "Sur l'installation neuve : rattacher les profils, poser les référentiels, voter, rendre exécutoire, dépenser et payer")
def _():
    ignorer_les_taches_en_cours(); comptes.preparer(); outil_jetons(); m = [r for r in [*ROLES, *NOUVEAUX] if not (poste_de(r) and titulaire(poste_de(r)))]; vrai(not m, f'rôles sans titulaire : {m}')
    horloge('2026-12-28T09:00:00'); ignorer_les_taches_en_cours(); jeu.referentiels(); jeu.budgets(); horloge('2027-02-01'); attend(situation('VACCINS')[0], 10_000_000)
    i = signe('CSAFC', {'typeDepense': 'FORMATION', 'referencePiece': 'L03', 'objet': 'Formation', 'beneficiaire': 'Prestataire A', 'imputations': imput(('R_MISSION', 500_000))}, ['DUO']); reussi(liquider('DUO', i, imput(('R_MISSION', 500_000)), 'F-L03')); reussi(payer('TRESORERIE', un(f"select numero from budget_engagement where id='{i}'"), 500_000, 'L03')); attend(situation('R_MISSION')[1:5], (0, 500_000, 500_000, 500_000)); controler_les_montants()


@cas('TST-BUD-L-04', "La base des autres séries donne les mêmes droits et les mêmes points de contrôle qu'une installation neuve")
def _():
    a, b = droits(), droits('photo_executoire'); attend((sorted(a - b), sorted(b - a)), ([], []), 'droits (installation neuve, campagne)'); attend(points(), points('photo_executoire'), 'points de contrôle')


@cas('TST-BUD-L-05', "Profils supprimés d'une base remplie : recréés au démarrage avec leurs droits ; un profil modifié par l'administrateur n'est pas touché ; les données restent")
def _():
    d = droits(); t, k = psql("select c.table_name, c.column_name from information_schema.columns c where c.table_name in (select table_name from information_schema.columns where column_name='permission' and table_name like 'iam_profil%') and c.column_name like 'profil%id'")[0]
    for x in ('PROFIL_COMITE_REALLOCATION', 'PROFIL_LECTEUR_BUDGET'):
        for q in (f"delete from {t} where {k}=(select id from iam_profils_fonctionnels where code='{x}')", f"delete from iam_profils_postes where profil_id=(select id from iam_profils_fonctionnels where code='{x}')", f"delete from iam_profils_fonctionnels where code='{x}'"): psql(q)
    psql(f"delete from {t} where permission='VISER_BUDGET_ENGAGEMENT' and {k}=(select id from iam_profils_fonctionnels where code='PROFIL_AGENT_BUDGET')"); retire = d - droits(); m = controler_les_montants()
    _t, e = demarrer(SEMER='true', **R); vrai(not e, '\n'.join(e[:6])); n = droits(); attend({x for x in d - n}, {x for x in retire if x[0] == 'PROFIL_AGENT_BUDGET'}, 'droits perdus'); attend(n - d, set(), 'droits ajoutés'); attend(controler_les_montants(), m, 'montants')


@cas('TST-BUD-L-06', "Base remplie par la version d'avant les réallocations : la mise à jour garde les données et les montants ; ce que les profils n'ont pas reçu est connu")
def _():
    vieux = os.environ.get('VIEUX'); vrai(vieux and os.path.isdir(os.path.join(vieux, 'target', 'classes')), 'indiquer VIEUX=<copie compilée de la version antérieure>'); horloge(); royaume(R['ROYAUME']); base_vide()
    t, e = demarrer(SEMER='true', CODE=vieux, **R); print(f'   ancienne version prête en {t:.0f} s', flush=True); ignorer_les_taches_en_cours(); connus = {x[0] for x in droits()}
    for d in (comptes.ROLES, comptes.NOUVEAUX):
        for r in [r for r, x in d.items() if (x[1] if d is comptes.ROLES else x[2]) not in connus | {None}]: print('   rôle inconnu de l\'ancienne version :', r); d.pop(r)
    comptes.preparer(); outil_jetons(); horloge('2026-12-28T09:00:00'); ignorer_les_taches_en_cours(); jeu.referentiels(); jeu.budgets(); horloge('2027-02-01')
    i = signe('CSAFC', {'typeDepense': 'FORMATION', 'referencePiece': 'L06', 'objet': 'Formation', 'beneficiaire': 'Prestataire A', 'imputations': imput(('R_MISSION', 500_000))}, ['DUO']); reussi(liquider('DUO', i, imput(('R_MISSION', 300_000)), 'F-L06'))
    m, n, d = controler_les_montants(), comptages(), droits(); photo('ancienne'); t, e = demarrer(SEMER='true', **R); vrai(not e, '\n'.join(e[:6])); print(f'   mise à jour en {t:.0f} s', flush=True); attend(controler_les_montants(), m, 'montants'); b = comptages(); attend({k: (n[k], b[k]) for k in n if b.get(k, 0) < n[k]}, {}, 'lignes perdues')
    reussi(liquider('DUO', i, imput(('R_MISSION', 200_000)), 'F-L06b')); controler_les_montants(); neufs = droits('photo_executoire') - droits(); print(f'   droits absents des profils de la base mise à jour : {len(neufs)}', flush=True)
    for p in sorted({x[0] for x in neufs}): print('     ', p, ', '.join(sorted(x[1] for x in neufs if x[0] == p)), flush=True)


@cas('TST-BUD-L-07', "Limitation de débit active : au-delà de la limite, 429 avec un message clair, puis l'accès revient", 'CT-BUD-13')
def _():
    arreter(); rendre('executoire'); horloge('2027-02-01'); demarrer(DEBIT='true'); ignorer_les_taches_en_cours(); r = [c('CSB').get('/budget/lignes', exerciceId=exercice(2027)) for _ in range(400)]; x = [y for y in r if y.statut == 429]; vrai(x, 'jamais limité en 400 appels'); vrai(x[0].message and not re.search('exception|too many', x[0].message.lower()), str(x[0])); print('  ', len(r) - len(x), 'appels avant la limite :', str(x[0])[:260], flush=True)
    vrai({y.statut for y in r} <= {200, 429}, str({y.statut for y in r})); time.sleep(62); reussi(c('CSB').get('/budget/lignes', exerciceId=exercice(2027)))


@cas('TST-BUD-L-08', "Stockage des pièces arrêté : refus 503 clair et rien d'enregistré ; messagerie interne arrêtée : la dépense passe quand même", 'CT-BUD-06')
def _():
    arreter(); rendre('executoire'); horloge('2027-02-01'); demarrer(); ignorer_les_taches_en_cours(); [c(x).jeton() for x in ('AGENT', 'CSB')]
    n = int(un('select count(*) from budget_visa'))
    subprocess.run(['docker', 'stop', '-t', '2', 'campagne-minio'], capture_output=True)
    try: r = visa('AGENT', 'ACQUISITION', 'L08', imput(('D_MATERIEL', 500_000))); refus(r, 503); attend(int(un('select count(*) from budget_visa')), n, 'visas enregistrés')
    finally: subprocess.run(['docker', 'start', 'campagne-minio'], capture_output=True)
    for _i in range(20):
        r = visa('AGENT', 'ACQUISITION', 'L08', imput(('D_MATERIEL', 500_000)))
        if r.ok: break
        time.sleep(1)
    reussi(r); subprocess.run(['docker', 'stop', '-t', '5', 'campagne-rabbit'], capture_output=True)
    try: t = time.time(); v = c('CSB').post(f"/budget/visas/{r['id']}/viser"); print(f'   visa sans messagerie : {v.statut} en {time.time() - t:.1f} s', flush=True); reussi(v); attend(situation('D_MATERIEL')[1], 500_000); controler_les_montants()
    finally: subprocess.run(['docker', 'start', 'campagne-rabbit'], capture_output=True)


if __name__ == '__main__': jouer('L', 'Installation')
