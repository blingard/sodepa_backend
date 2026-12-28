"""Outillage de la campagne de tests du budget : appels d'API, base, horloge, cas et résultats."""
import io, json, os, subprocess, sys, threading, time, traceback, urllib.error, urllib.parse, urllib.request, uuid, zlib
from datetime import date, datetime

import psycopg2

sys.stdout.reconfigure(encoding='utf-8', errors='replace')
ICI = os.path.dirname(os.path.abspath(__file__))
RACINE = os.path.dirname(os.path.dirname(ICI))
ETAT = os.path.join(RACINE, 'target', 'campagne', 'etat')
SORTIE = os.path.join(RACINE, 'target', 'campagne', 'resultats')
os.makedirs(ETAT, exist_ok=True); os.makedirs(SORTIE, exist_ok=True)
API = os.environ.get('CAMPAGNE_API', 'http://127.0.0.1:8085/api')


def env(cle):
    with open(os.path.join(RACINE, '.env'), encoding='utf-8') as f:
        for ligne in f:
            if ligne.startswith(cle + '='):
                return ligne.split('=', 1)[1].strip().strip('"\'')
    return ''


# ─── Base ────────────────────────────────────────────────────────────────────
def psql(sql, base='sodepa', echec=True):
    """Exécute du SQL dans la base jetable de la campagne ; rend les lignes en listes de textes (ou l'erreur, si echec=False)."""
    c = psycopg2.connect(host='127.0.0.1', port=5450, dbname=base, user=env('DB_USERNAME'), password=env('DB_PASSWORD'))
    c.autocommit = True
    try:
        with c.cursor() as k:
            k.execute(sql)
            return [['' if v is None else str(v) for v in l] for l in k.fetchall()] if k.description else []
    except psycopg2.Error as e:
        if echec: raise
        return str(e).strip()
    finally:
        c.close()


def un(sql):
    l = psql(sql)
    return l[0][0] if l else None


def photo(nom):
    """Copie de la base, à rendre plus tard avec rendre(nom)."""
    _copier('sodepa', 'photo_' + nom)


def rendre(nom):
    _copier('photo_' + nom, 'sodepa')
    subprocess.run(['docker', 'exec', 'campagne-redis', 'redis-cli', '-a', env('REDIS_PASSWORD'), 'flushall'], capture_output=True)


def _copier(source, cible):
    couper = "select pg_terminate_backend(pid) from pg_stat_activity where datname in ('%s','%s') and pid<>pg_backend_pid();" % (source, cible)
    for essai in range(8):
        r = subprocess.run(['docker', 'exec', '-i', 'campagne-pg', 'psql', '-U', env('DB_USERNAME'), '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-qtA'],
                           input=f'alter database {source} allow_connections false;\n' + couper + f'\ndrop database if exists {cible} (force);\ncreate database {cible} template {source};\nalter database {source} allow_connections true;',
                           capture_output=True, text=True, encoding='utf-8')
        if not r.returncode:
            time.sleep(0.5); return
        subprocess.run(['docker', 'exec', 'campagne-pg', 'psql', '-U', env('DB_USERNAME'), '-d', 'postgres', '-c', f'alter database {source} allow_connections true'], capture_output=True)
        time.sleep(1)
    raise RuntimeError(r.stderr)


# ─── Horloge et tâches planifiées ────────────────────────────────────────────
def horloge(quand=None):
    """horloge('2027-01-05') ou horloge('2027-01-05T06:00:00') ; sans argument, heure réelle."""
    f = os.path.join(ETAT, 'horloge')
    if quand is None:
        if os.path.exists(f): os.remove(f)
        return
    with open(f, 'w') as x:
        x.write(quand if 'T' in quand else quand + 'T09:00:00')


def tache(nom):
    """Lance une tâche planifiée du budget, par exemple tache('GenerationRapports.etablir')."""
    d, r = os.path.join(ETAT, 'declencher'), os.path.join(ETAT, 'declenche')
    if os.path.exists(r): os.remove(r)
    with open(d + '.tmp', 'w') as x: x.write(nom)
    os.replace(d + '.tmp', d)
    for _ in range(300):
        time.sleep(0.1)
        if os.path.exists(r):
            time.sleep(0.05); return open(r, encoding='utf-8').read().split(' ', 1)[1]
    raise RuntimeError('tâche sans réponse : ' + nom)


# ─── API ─────────────────────────────────────────────────────────────────────
class Reponse:
    def __init__(self, statut, brut, entetes):
        self.statut, self.brut, self.entetes = statut, brut, entetes
        try: self.json = json.loads(brut)
        except Exception: self.json = None

    @property
    def ok(self): return 200 <= self.statut < 300
    @property
    def code(self): return (self.json or {}).get('code') if isinstance(self.json, dict) else None
    @property
    def message(self): return (self.json or {}).get('message') if isinstance(self.json, dict) else None

    def __getitem__(self, k): return self.json[k]
    def get(self, k, d=None): return self.json.get(k, d) if isinstance(self.json, dict) else d
    @property
    def contenu(self): return self.json['content']
    def __str__(self): return f'{self.statut} {(json.dumps(self.json, ensure_ascii=False) if self.json is not None else repr(self.brut[:80]))[:420]}'


_jetons, _verrou = {}, threading.Lock()


def appel(methode, chemin, corps=None, jeton=None, type_=None, delai=90, entetes=None):
    h = {'X-Correlation-Id': str(uuid.uuid4()), **(entetes or {})}
    if jeton: h['Authorization'] = 'Bearer ' + jeton
    d = None
    if corps is not None:
        d = corps if isinstance(corps, bytes) else json.dumps(corps, default=str).encode()
        h['Content-Type'] = type_ or 'application/json'
    r = urllib.request.Request(API + urllib.parse.quote(chemin, safe='/?&=%,:+'), data=d, method=methode, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=delai) as x: return Reponse(x.status, x.read(), dict(x.headers))
    except urllib.error.HTTPError as e: return Reponse(e.code, e.read(), dict(e.headers))


class Compte:
    """Un utilisateur connecté : c.get(...), c.post(...), c.envoyer(...) pour un formulaire avec fichiers."""

    def __init__(self, identifiant, role=''): self.identifiant, self.role = identifiant, role

    def jeton(self):
        with _verrou:
            j = _jetons.get(self.identifiant)
            if j and time.time() - j[1] < 200: return j[0]
            r = appel('POST', '/auth/login', {'username': self.identifiant, 'password': env('KEYCLOAK_DEFAULT_PASSWORD')})
            if not r.ok: raise RuntimeError(f'connexion de {self.role or self.identifiant} : {r}')
            _jetons[self.identifiant] = (r.get('accessToken') or r.get('access_token'), time.time())
            return _jetons[self.identifiant][0]

    def appeler(self, m, p, corps=None, type_=None, **k): return appel(m, p, corps, self.jeton(), type_, **k)
    def get(self, p, **q):
        q = {k: v for k, v in q.items() if v is not None}
        return self.appeler('GET', p + (('&' if '?' in p else '?') + urllib.parse.urlencode(q) if q else ''))
    def post(self, p, corps=None): return self.appeler('POST', p, corps)
    def put(self, p, corps=None): return self.appeler('PUT', p, corps)
    def delete(self, p, corps=None): return self.appeler('DELETE', p, corps)

    def envoyer(self, p, champs=None, fichiers=None, methode='POST'):
        """champs : textes, ou dictionnaires envoyés en JSON ; fichiers : [(nom du champ, nom du fichier, contenu)]."""
        b, o = '----campagne' + uuid.uuid4().hex, b''
        for n, v in (champs or {}).items():
            if v is None: continue
            js = isinstance(v, (dict, list))
            o += f'--{b}\r\nContent-Disposition: form-data; name="{n}"\r\n'.encode() + (b'Content-Type: application/json\r\n' if js else b'') + b'\r\n' + (json.dumps(v, default=str) if js else str(v)).encode() + b'\r\n'
        for n, nom, data in fichiers or []:
            t = 'application/pdf' if nom.endswith('.pdf') else XLSX if nom.endswith('.xlsx') else 'application/octet-stream'
            o += f'--{b}\r\nContent-Disposition: form-data; name="{n}"; filename="{nom}"\r\nContent-Type: {t}\r\n\r\n'.encode() + data + b'\r\n'
        return self.appeler(methode, p, o + f'--{b}--\r\n'.encode(), 'multipart/form-data; boundary=' + b)


XLSX = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
PDF = b'%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj 2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj 3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF'


def pdf(texte='piece'): return PDF + b'\n% ' + texte.encode() + uuid.uuid4().hex.encode()


def ensemble(fonctions):
    """Lance toutes les fonctions au même instant et rend leurs résultats, dans l'ordre."""
    depart, res = threading.Barrier(len(fonctions)), [None] * len(fonctions)
    def un_(i, f):
        depart.wait()
        try: res[i] = f()
        except Exception as e: res[i] = e
    t = [threading.Thread(target=un_, args=(i, f)) for i, f in enumerate(fonctions)]
    [x.start() for x in t]; [x.join() for x in t]
    return res


# ─── Cas et résultats ────────────────────────────────────────────────────────
class Ecart(AssertionError): pass


_cas = []


def cas(id_, titre, hyp=''):
    def deco(f):
        _cas.append((id_, titre, hyp, f)); return f
    return deco


def depart(nom_photo, date=None, ensuite=None):
    """Les cas qui suivent partent de cette photo de la base, à cette date."""
    def poser():
        horloge(); rendre(nom_photo); ignorer_les_taches_en_cours()
        if date: horloge(date)
        if ensuite: ensuite()
    _cas.append((None, nom_photo, '', poser))


def attend(obtenu, attendu, quoi=''):
    if obtenu != attendu: raise Ecart(f'{quoi or "valeur"} : attendu {attendu!r}, obtenu {obtenu!r}')
    return obtenu


def vrai(condition, quoi):
    if not condition: raise Ecart(quoi)


def reussi(r, statut=None):
    if not r.ok or (statut and r.statut != statut): raise Ecart(f'attendu {statut or "un succès"}, obtenu {r}')
    return r


def refus(r, statut, contient=None, code=None):
    """Refus attendu : bon statut, code stable, message destiné à l'utilisateur."""
    if r.statut != statut: raise Ecart(f'attendu un refus {statut}, obtenu {r}')
    if code and r.code != code: raise Ecart(f'attendu le code {code}, obtenu {r}')
    if not r.message: raise Ecart(f'refus sans message : {r}')
    texte = json.dumps(r.json, ensure_ascii=False).lower()
    for x in ([contient] if isinstance(contient, str) else contient or []):
        if x.lower() not in texte: raise Ecart(f'message sans « {x} » : {r}')
    return r


def jouer(serie, titre):
    choix, res, debut, poser = sys.argv[1:], [], time.time(), None
    for id_, t, hyp, f in _cas:
        if id_ is None: poser = f; continue
        if choix and not any(c in id_ for c in choix): continue
        if poser: poser(); poser = None
        d = time.time()
        try: f(); etat, detail = 'REUSSI', ''
        except Ecart as e: etat, detail = 'ECHEC', str(e)
        except Exception as e:
            etat, detail = 'ERREUR', f'{type(e).__name__}: {e} @ ' + ' < '.join(f'{x.name}:{x.lineno}' for x in reversed(traceback.extract_tb(e.__traceback__)[-3:]))
        res.append({'id': id_, 'titre': t, 'hypotheses': hyp, 'etat': etat, 'detail': detail, 'duree': round(time.time() - d, 2)})
        if etat != 'REUSSI': print(f'✗ {id_} {t}\n    {etat} {detail[:int(os.environ.get("DETAIL", 480))]}', flush=True)
    n = {e: sum(1 for r in res if r['etat'] == e) for e in ('REUSSI', 'ECHEC', 'ERREUR')}
    print(f'Série {serie} — {titre} : {len(res)} cas, {n["REUSSI"]} réussis, {n["ECHEC"]} échecs, {n["ERREUR"]} erreurs, {time.time() - debut:.0f} s')
    f, t = os.path.join(SORTIE, f'serie_{serie.lower()}.json'), datetime.now().isoformat(timespec='minutes')
    for r in res: r['joueLe'] = t
    if choix:  # un cas rejoué seul remplace son ancien résultat, les autres restent
        if not os.path.exists(f): return
        with open(f, encoding='utf-8') as x: anciens = json.load(x)['cas']
        neufs = {r['id']: r for r in res}; res = [neufs.pop(r['id'], r) for r in anciens] + list(neufs.values())
    with open(f, 'w', encoding='utf-8') as x:
        json.dump({'serie': serie, 'titre': titre, 'joueLe': t, 'cas': res}, x, ensure_ascii=False, indent=1)


# ─── Circuits de validation ──────────────────────────────────────────────────
_etrangeres = None


def ignorer_les_taches_en_cours():
    """Les tâches déjà en attente (peuplement, autres séries) ne concernent pas la suite."""
    global _etrangeres
    _etrangeres = {x[0] for x in psql("select id from workflows_taches where statut='PENDING'")}


def decider(motif='BUDGET%', decision='APPROUVED', commentaire='Vu en séance', tours=12, seulement=None):
    """Décide les tâches en attente, chacune par la personne à qui le circuit l'a confiée. Rend [(entité, identifiant, réponse)]."""
    faits, vus, decision = [], set(_etrangeres or ()), {'REJECTED': 'REJETE'}.get(decision, decision)
    for _ in range(tours):
        l = [x for x in psql("select t.id,i.entity_name,coalesce(u.username,''),i.id from workflows_taches t join workflows_instances i on i.id=t.workflow_instance_id "
                             f"left join utilisateurs u on u.id=t.assigne_utilisateur_id where i.entity_name like '{motif}' and t.statut='PENDING' order by t.date_creation") if x[0] not in vus]
        if not l: break
        for id_, entite, qui, _i in l:
            vus.add(id_)
            if not qui: faits.append((entite, None, None)); continue
            r = Compte(qui).post('/workflows/task/decision', {'workflowTaskId': id_, 'decision': decision, 'commentaire': commentaire})
            faits.append((entite, qui, r))
    return faits


def en_attente(r, texte=None):
    """Une soumission acceptée, laissée en attente. Rend (demande, objet)."""
    reussi(r, 202); return r['requestId'], r['entityId']


def soumis(r, decision='APPROUVED', commentaire='Vu en séance', motif='BUDGET%'):
    """Une soumission acceptée (202), puis sa décision par le circuit réel. Rend l'identifiant de l'objet."""
    reussi(r, 202)
    faits = decider(motif, decision, commentaire)
    vrai(faits, 'aucune tâche de validation créée')
    for e, qui, x in faits:
        if x is None: raise Ecart(f'{e} : tâche sans destinataire')
        if not x.ok: raise Ecart(f'{e} : décision refusée {x}')
    return r['entityId']
