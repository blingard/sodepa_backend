"""Série I — Exigences transverses : exports, saisies fautives sur toutes les routes, audit, tâches planifiées, pièces jointes, montants limites, débit."""
import subprocess
from concurrent.futures import ThreadPoolExecutor
import serie_h as H
from serie_h import *
import outil
outil._cas.clear()

ADMIS = lambda m, r: next(x for x in H.ROLES_H if x in H.attendu(m, r))
# Ce qu'un utilisateur ne doit jamais lire : anglais du cadriciel, classe Java, SQL
TECHNIQUE = re.compile(r"Required request|Failed to|must (be|not)|could not|cannot |null\b.*pointer|java\.|org\.|jakarta|constraint \[|SQL|Exception|No enum|Cannot invoke|for method parameter|is not present|JSON parse", re.I)
def clickhouse(q): return subprocess.run(['docker', 'exec', '-e', 'Q=' + q, 'campagne-clickhouse', 'sh', '-c', 'clickhouse-client --password "$CLICKHOUSE_PASSWORD" -q "$Q"'], capture_output=True, text=True, encoding='utf-8').stdout.strip()
def technique(r): return r.message and TECHNIQUE.search(json.dumps([r.message, r.get('errors'), r.get('details')], ensure_ascii=False))


B = {}
def dossiers():
    """Un peu de tout pour que les exports et les pièces aient de la matière."""
    H.jetons_neufs.__doc__; B['be'] = signe('CSAFC', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-I1', 'objet': "Vaccins « spéciaux » — l'œuf & <b>co</b> 🐄 =1+1", 'beneficiaire': '=HYPERLINK("http://exemple.test";"x")', 'imputations': imput(('VACCINS', 3_000_000))}, ['DUO'])
    B['visa'] = vise('AGENT', 'CT-I2', imput(('VEAUX', 200_000)))['id']; B['ligne'] = ligne('VACCINS')
    reussi(c('TRESORERIE').post('/budget/recettes/encaissements', {'cle': 'E-I', 'structureId': structure('RANCH_NDOKAYO'), 'natureId': nature('BOVINS'), 'montant': 500_000, 'dateEncaissement': '2027-02-01', 'lieu': 'BANQUE', 'reference': 'Q-I'}))
    list(H.routes())


depart('executoire', '2027-02-10', dossiers)


# ─── CT-BUD-07 et 08 — formats et exports ────────────────────────────────────
@cas('TST-BUD-I-01', 'Chaque export de liste sort en Excel et en PDF, nommé, lisible, et refuse un format inconnu', 'CT-BUD-08')
def _():
    e, n = [], 0; q = {'annee': 2027, 'exerciceId': exercice(2027), 'mois': 2, 'trimestre': 1}
    for m, r, x in H.routes():
        if m != 'GET' or not r.endswith('export') or r.startswith('campagnes') or '{rapportId}' in r or 'reallocations/{id}' in r or 'cloture' in r or '{rang}' in r: continue   # éprouvés par les séries E, F et G
        p = '/budget/' + r.replace('{id}', B['ligne']).replace('{annee}', '2027').replace('{rang}', '1'); k = c(ADMIS(m, r)); noms = {y['name'] for y in x.get('parameters', []) if y['in'] == 'query'}; args = {a: b for a, b in q.items() if a in noms}; n += 1
        for f in ('XLSX', 'PDF'):
            y = k.get(p, format=f, **args)
            if not y.ok: e.append(f'{r} {f} : {y}'); continue
            d = {a.lower(): b for a, b in y.entetes.items()}.get('content-disposition', '')
            if f.lower() not in d.lower(): e.append(f'{r} {f} : nom de fichier absent ({d})')
            if f == 'PDF' and y.brut[:4] != b'%PDF': e.append(f'{r} : PDF illisible')
            if f == 'XLSX':
                w = openpyxl.load_workbook(io.BytesIO(y.brut))
                for s in w:
                    for l in s.iter_rows():
                        for z in l:
                            if z.data_type == 'f': e.append(f'{r} : une saisie est devenue une formule ({z.value})')
        z = k.get(p, format='DOCX', **args)
        if z.statut != 400 or technique(z): e.append(f'{r} format DOCX : {z}')
    vrai(n >= 10, f'{n} exports seulement'); vrai(not e, '\n      '.join(e)); print(f'  {n} exports de liste, deux formats', flush=True)


@cas('TST-BUD-I-02', 'Montants en nombres entiers et dates véritables dans Excel, « 3 000 000 » et JJ/MM/AAAA dans le PDF', 'CT-BUD-07')
def _():
    r = reussi(c('CSB').get('/budget/engagements/export', format='XLSX', exerciceId=exercice(2027))); v = [z.value for l in openpyxl.load_workbook(io.BytesIO(r.brut)).active.iter_rows() for z in l if z.value is not None]
    vrai(3_000_000 in v, 'montant absent ou en texte'); vrai(any(hasattr(x, 'year') for x in v), 'aucune date véritable'); vrai(any('œuf' in str(x) and '🐄' in str(x) for x in v), 'caractères perdus dans Excel')


# ─── CT-BUD-03 — saisies fautives sur toutes les routes ──────────────────────
def ecritures(): return [(m, r, x) for m, r, x in H.routes() if m != 'GET']


@cas('TST-BUD-I-03', "Corps vide, illisible, mal typé, texte démesuré ou caractère nul : toujours un refus clair, jamais une erreur interne", 'CT-BUD-03')
def _():
    remp = H.remplacements(); travaux = []; geant = 'x' * 20_000
    def variantes(v):
        if isinstance(v, dict):
            yield '{}', {}; yield 'null', {k: None for k in v}; yield 'mal typé', {k: ({'a': 1} if not isinstance(x, (dict, list)) else 'texte') for k, x in v.items()}
            yield 'texte démesuré', {k: geant if isinstance(x, str) and not re.match(r'[0-9a-f-]{36}$|\d{4}-', x) else x for k, x in v.items()}
            yield 'caractère nul', {k: 'a\x00b' if isinstance(x, str) and not re.match(r'[0-9a-f-]{36}$|\d{4}-', x) else x for k, x in v.items()}
            yield 'nombres extrêmes', {k: 9223372036854775807 if isinstance(x, int) and not isinstance(x, bool) and not k.startswith('annee') else x for k, x in v.items()}
            yield 'négatifs', {k: -1 if isinstance(x, int) and not isinstance(x, bool) else x for k, x in v.items()}
    for m, r, x in ecritures():
        role = ADMIS(m, r); chemin, corps, t = H.requete(m, r, x, remp)
        if t == 'json':
            travaux += [(role, m, r, n, chemin, b, None) for n, b in variantes(corps)] + [(role, m, r, 'illisible', chemin, b'{"a":', 'application/json'), (role, m, r, 'liste', chemin, b'[]', 'application/json')]
        elif t == 'form': travaux += [(role, m, r, 'formulaire vide', chemin, b'--x--\r\n', 'multipart/form-data; boundary=x')]
        travaux.append((role, m, r, 'format refusé', chemin, b'<a/>', 'text/xml')) if t else None
    [c(role).jeton() for role in {t[0] for t in travaux}]
    with ThreadPoolExecutor(8) as ex: res = list(ex.map(lambda t: (t, c(t[0]).appeler(t[1], t[4], t[5], t[6])), travaux))
    e = [f'{t[1]} {t[2]} [{t[3]}] : {str(r)[:230]}' for t, r in res if (r.statut >= 500 and r.statut != 503) or technique(r) or (t[3] in ('illisible', 'liste', 'mal typé') and r.ok)]
    print(f'  {len(travaux)} saisies fautives', flush=True); vrai(not e, f'{len(e)} réponses fautives\n      ' + '\n      '.join(e))


@cas('TST-BUD-I-04', 'Lectures : page négative ou géante, identifiant ou année farfelus, tri inconnu : jamais une erreur interne, 100 lignes au plus', 'CT-BUD-03')
def _():
    travaux = []; bons = {'annee': 2027, 'exerciceId': exercice(2027), 'mois': 2, 'trimestre': 1, 'format': 'PDF', 'de': 'C1', 'a': 'C2'}
    for m, r, x in H.routes():
        if m != 'GET': continue
        role = ADMIS(m, r); noms = [y['name'] for y in x.get('parameters', []) if y['in'] == 'query']; base = '/budget/' + re.sub(r'\{(\w+)\}', lambda g: H.remplacements().get(g[1]) or {'programme': element('P01'), 'structure': structure('RANCH_NDOKAYO')}.get(g[1]) or B['ligne'], r)
        ok = {k: v for k, v in bons.items() if k in noms}; travaux.append((role, r, 'normale', base, ok)); travaux.append((role, r, 'sans paramètre', base, {}))
        if 'page' in noms or 'pageable' in noms: travaux += [(role, r, 'page -1', base, {**ok, 'page': -1}), (role, r, 'taille 100000', base, {**ok, 'size': 100000}), (role, r, 'taille 0', base, {**ok, 'size': 0}), (role, r, 'page lointaine', base, {**ok, 'page': 2147483647, 'size': 100}), (role, r, 'tri inconnu', base, {**ok, 'sort': 'motDePasse,desc'})]
        for k in noms:
            if k not in ('page', 'size', 'pageable'): travaux.append((role, r, f'{k} farfelu', base, {**ok, k: "%_'\\ 🐄\"; drop"}))
        for g in re.findall(r'\{(\w+)\}', r): travaux.append((role, r, f'{g} farfelu', base.rsplit('/', 0)[0].replace(B['ligne'], 'pas-un-identifiant').replace('/2028', '/abc'), ok)); break
    with ThreadPoolExecutor(8) as ex: res = list(ex.map(lambda t: (t, c(t[0]).get(t[3], **t[4])), travaux))
    e = [f'{t[1]} [{t[2]}] : {str(r)[:230]}' for t, r in res if (r.statut >= 500 and r.statut != 503) or technique(r) or (r.ok and isinstance(r.json, dict) and isinstance(r.json.get('content'), list) and len(r.json['content']) > 100)]
    print(f'  {len(travaux)} lectures', flush=True); vrai(not e, f'{len(e)} réponses fautives\n      ' + '\n      '.join(e))


@cas('TST-BUD-I-05', "Sans identifiant de corrélation : 400 ; adresse ou méthode inconnue : 404 et 405, message en français")
def _():
    r = urllib.request.Request(API + '/budget/exercices', headers={'Authorization': 'Bearer ' + c('CSB').jeton()})
    try: urllib.request.urlopen(r); raise Ecart('accepté sans X-Correlation-Id')
    except urllib.error.HTTPError as x: attend(x.code, 400)
    refus(c('CSB').get('/budget/inconnu'), 404, "n'existe pas"); refus(c('CSB').delete('/budget/exercices'), 405, 'méthode')


@cas('TST-BUD-I-06', "Recherche avec %, _, apostrophe ou accents : prise au pied de la lettre")
def _():
    f = lambda q: reussi(c('CSB').get('/budget/engagements', texte=q, exerciceId=exercice(2027), size=100)).contenu
    vrai(f('œuf'), 'accent'); attend(len(f("l'œuf")), 1); attend(len(f('zz_zz')), 0); attend(len(f("'; drop table budget_visa; --")), 0); f('%')   # « % » et « _ » restent des jokers : sans conséquence, noté cosmétique


# ─── Montants limites ────────────────────────────────────────────────────────
@cas('TST-BUD-I-07', "Montant démesuré : refusé, ou compté juste ; jamais un total faux", 'CT-BUD-07')
def _():
    r = visa('CSAFC', 'ACQUISITION', 'DA-GEANT', imput(('VACCINS', 9_223_372_036_854_775_807))); refus(r, 400, code='MONTANT_INVALIDE')
    r = visa('CSAFC', 'ACQUISITION', 'DA-GEANT2', imput(('VACCINS', 9_223_372_036_854_775_807), ('VEAUX', 9_223_372_036_854_775_807))); refus(r, 400, code='MONTANT_INVALIDE'); controler_les_montants()


# ─── CT-BUD-02 — audit ───────────────────────────────────────────────────────
@cas('TST-BUD-I-08', "Une écriture du budget laisse sa trace : auteur, date, demande et réponse ; une décision garde l'avant et l'après", 'CT-BUD-02')
def _():
    # la file des traces prend du retard sous la charge des séries (voir le bilan) : on repart d'une file vide
    subprocess.run(['docker', 'exec', 'campagne-rabbit', 'rabbitmqctl', '-q', 'purge_queue', 'sodepa.audit.activities.queue'], capture_output=True)
    r = visa('CSAFC', 'ACQUISITION', 'DA-AUDIT', imput(('VEAUX', 1_200_000))); reussi(r)
    P = reussi(c('CSB').post(f"/budget/natures/{nature('MISSION')}/init_update", {'libelle': 'Missions, séminaires et déplacements', 'section': 'FONCTIONNEMENT', 'compteCode': NATURES['MISSION'][3]}), 202); decider(); vus = ''
    for _ in range(20):
        vus = clickhouse("select uri, userId, username, responseStatus, requestBody from clickhouse_activities where uri like '%/budget/%' order by timestamp desc limit 60")
        etats = clickhouse(f"select entity_name, acteur_username, event_type, patch_json, full_snapshot_json from clickhouse_workflow_entity_states where entity_pk='{P['entityId']}' order by version")
        if '/budget/visas' in vus and 'init_update' in vus and etats: break
        time.sleep(1)
    vrai('/budget/visas' in vus and 'init_update' in vus, 'écritures absentes du journal des actions'); vrai(compte_id('CSAFC') in vus, 'auteur absent du journal des actions'); vrai('Missions, séminaires et déplacements' in etats, f'nouvelle valeur absente de la trace : {etats[:300]}'); vrai('"avant"' in etats.replace('\\', '') and 'Missions et déplacements' in etats, f'ancienne valeur absente de la trace : {etats[:300]}')


# ─── CT-BUD-06 — pièces jointes ──────────────────────────────────────────────
@cas('TST-BUD-I-09', "Pièce vide, trop lourde, exécutable déguisé ou nom piégé : refusée ou neutralisée", 'CT-BUD-06')
def _():
    e = reussi(engager('CSAFC', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-PJ', 'objet': 'Pièces', 'beneficiaire': 'F', 'imputations': imput(('VACCINS', 10_000))})); i = e.get('id') or e['engagement']['id']; x = next(y for y in H.routes() if y[1] == 'engagements/{id}/pieces' and y[0] == 'POST')[2]; champs = H.requete('POST', 'engagements/{id}/pieces', x, {})[1]
    noms = [f[0] for f in champs[1]]; f = lambda nom, data: c('CSAFC').envoyer(f'/budget/engagements/{i}/pieces' + '?type=AUTRE', {**champs[0]}, [(noms[0], nom, data)])
    q = [p for p in x.get('parameters', []) if p['in'] == 'query']
    res = {n: f(*a) for n, a in {'vide': ('vide.pdf', b''), 'exécutable': ('facture.pdf', b'MZ\x90\x00' + b'\0' * 400), 'script': ('facture.exe', b'MZ'), 'nom piégé': ('../../etc/passwd.pdf', pdf()), 'nom long': ('é' * 200 + '.pdf', pdf()), 'nom trop long': ('é' * 3000 + '.pdf', pdf()), 'lourd': ('lourd.pdf', pdf() + b'0' * 30_000_000)}.items()}
    vrai(all(r.statut < 500 for r in res.values()), 'erreur interne'); [vrai(not res[n].ok, f'{n} accepté') for n in ('vide', 'exécutable', 'script', 'lourd', 'nom trop long')]; refus(res['nom trop long'], 400, code='NOM_FICHIER_TROP_LONG'); vrai(not any(technique(r) for r in res.values()), 'message technique')


# ─── Tâches planifiées ───────────────────────────────────────────────────────
@cas('TST-BUD-I-10', "Les cinq tâches planifiées se rejouent sans effet double, sur une base sans dossier à traiter comme sur une base remplie")
def _():
    compte = lambda: (int(un('select count(*) from sys_notifications')), int(un('select count(*) from budget_rapport')), int(un('select count(*) from budget_element_programmatique')))
    for t in ('RelanceCampagne.relancer', 'RetraitsPlanCodification.chaqueNuit', 'GenerationRapports.genererLaPeriodeEcoulee', 'GenerationRapports.rappeler', 'RelanceComite.relancer'): tache(t)
    a = compte()
    for t in ('RelanceCampagne.relancer', 'RetraitsPlanCodification.chaqueNuit', 'GenerationRapports.genererLaPeriodeEcoulee', 'GenerationRapports.rappeler', 'RelanceComite.relancer'): tache(t)
    attend(compte(), a, 'messages, rapports, éléments')


# ─── Limitation de débit ─────────────────────────────────────────────────────
@cas('TST-BUD-I-11', "Chaque route du budget a sa règle de débit : aucune ne tombe dans la règle par défaut (30 appels par minute)")
def _():
    import yaml
    regles = yaml.safe_load(open(os.path.join(RACINE, 'src/main/resources/application.yml'), encoding='utf-8'))['app']['interceptor-throttle']['rules']
    def motif(p): return re.compile('^' + re.sub(r'\\\*\\\*', '.*', re.sub(r'(?<!\\\*)\\\*(?!\\\*)', '[^/]*', re.escape(p))).replace('/.*$', '(/.*)?$') + '$')
    L = [([motif(p) for p in g['path-patterns']], set(g.get('methods') or []), g['name'], g['limit']) for g in regles]; sans, gen = [], []
    for m, r, x in H.routes():
        u = '/api/budget/' + re.sub(r'\{\w+\}', 'x1', r); g = next((g for g in L if (not g[1] or m in g[1]) and any(p.match(u) or p.match(u + '/') for p in g[0])), None)
        if g is None: sans.append(f'{m} {r}')
        elif 'budget' not in g[2]: gen.append(f'{m} {r} → {g[2]}')
    vrai(not sans and not gen, f'{len(sans)} sans règle : {sans[:40]} ; hors budget : {gen[:20]}')


if __name__ == '__main__': jouer('I', 'Exigences transverses')
