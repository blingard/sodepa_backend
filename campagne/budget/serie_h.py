"""Série H — Droits : chaque route du budget appelée par chaque profil, comparée à la table attendue (spécification § 3 et stories).

La table ATTENDU s'écrit à partir de la procédure, pas des annotations du code. Un compte sans le droit doit recevoir 403 ; un compte qui l'a
reçoit autre chose (succès, objet introuvable, refus métier). Les corps des requêtes sont fabriqués d'après le contrat OpenAPI et passent
la validation de forme : sans cela, un 400 cacherait le contrôle du droit.
"""
import re
from concurrent.futures import ThreadPoolExecutor
from depenses import *

ROLES_H = ['DG', 'DAF', 'SDFBM', 'CSB', 'AGENT', 'DUO', 'CSAFC', 'MARCHES', 'TRESORERIE', 'COMITE', 'SECRETARIAT', 'PROGRAMME', 'DPD', 'CSPP', 'EVALUATION', 'LECTEUR', 'RIEN']
TOUS = set(ROLES_H) - {'RIEN'}
SB, ENGAGE = {'CSB', 'AGENT'}, {'CSB', 'AGENT', 'CSAFC'}
BUREAU, CONSOLIDE = {'CSPP', 'EVALUATION'}, {'DPD', 'CSPP', 'CSB'}   # président et secrétaire du groupe de travail ; consolidation
CAMPAGNE, SIGNE_BE = {'DPD', 'CSPP'}, {'DG', 'DAF', 'SDFBM', 'DUO'}
VALIDEURS = {'SDFBM', 'DAF', 'DG'}
TOUTE_SODEPA = TOUS - {'DUO', 'CSAFC', 'LECTEUR'}   # les autres ne lisent que leur structure : rien de ce qui réunit la SODEPA
DEMANDEURS = {'DG', 'DUO', 'DAF', 'SDFBM', 'MARCHES', 'TRESORERIE', 'SECRETARIAT', 'PROGRAMME', 'RIEN'}   # rédigent une expression de besoin (module Achats)
R = 'campagnes/{annee}/'
# (méthode, expression sur la route, profils admis) : la première règle qui convient l'emporte
ATTENDU = [
    ('*', r'anomalies', {'CSB'}),
    ('POST', r'bons-commande/', {'MARCHES'}),
    ('POST', r'caisse-b/', ENGAGE),
    # élaboration
    ('PUT', r'.*/etapes/\{numero\}/echeance', CAMPAGNE | {'DG'}),
    ('POST', r'.*/(groupe|lettre)/(signer|refuser)', {'DG'}),
    ('*W', r'.*/groupe/reunions', CAMPAGNE | BUREAU),
    ('*W', r'campagnes(/\{annee\}/(etapes|groupe|lettre).*)?$', CAMPAGNE),
    ('*W', r'.*/evaluation', CAMPAGNE | {'EVALUATION', 'CSB'}),
    ('*W', r'.*/programmation/.*/(valider|renvoyer)', BUREAU),
    ('*W', r'.*/programmation/', {'PROGRAMME'}),
    ('*W', r'.*/projets/\{numero\}/(valider|refuser)$', {'DG'}),
    ('*W', r'.*/projets/\{numero\}/valider-groupe', BUREAU),
    ('*W', r'.*/clore-debats', BUREAU),
    ('*W', r'.*/projets/plafonds', CONSOLIDE | BUREAU),
    ('*W', r'.*/projets/\{numero\}/lignes/', TOUS),   # dépend du programme et du groupe : éprouvé par H-08 sur un vrai projet
    ('*W', r'.*/projets', CONSOLIDE),
    ('*W', r'.*/propositions/.*/renvoyer', CONSOLIDE | BUREAU),
    ('*W', r'.*/propositions/PPA', {'PROGRAMME'}),
    ('*W', r'.*/propositions/.*/transmettre', {'DUO', 'CSB'}),
    ('*W', r'.*/propositions/', {'DUO', 'CSAFC', 'CSB'}),
    # suivi et clôture
    ('POST', r'ecarts/expliquer', ENGAGE | {'PROGRAMME'}),
    ('POST', r'indicateurs/valeurs', SB | {'PROGRAMME'}),
    ('POST', r'rapports/', ENGAGE | {'DUO'}),
    ('POST', r'.*/cloture/(valider|refuser|reports/decider)', {'DG'}),
    ('POST', r'.*/cloture/', {'CSB'}),
    ('POST', r'recettes/encaissements$', ENGAGE | {'TRESORERIE'}),
    ('POST', r'recettes/', ENGAGE),
    ('GET', r'recettes/rapprochement', SB | VALIDEURS),
    # dépenses
    ('POST', r'visas$', {'AGENT', 'CSAFC'}),
    ('POST', r'visas/\{id\}/abandonner', {'AGENT', 'CSAFC'}),
    ('POST', r'visas/\{id\}/autoriser', {'DG'}),
    ('POST', r'visas/\{id\}/liberer', ENGAGE | {'DUO'}),
    ('POST', r'visas/', ENGAGE),
    ('POST', r'engagements/\{id\}/(annuler|reduire)', {'CSB', 'DG', 'DUO'}),
    ('POST', r'engagements/\{id\}/liquidations', {'DG', 'DUO'}),
    ('POST', r'liquidations/\{id\}/complement', ENGAGE),   # le service d'engagement complète le dossier
    ('POST', r'engagements/\{id\}/(signer|refuser)', SIGNE_BE),
    ('*W', r'engagements', ENGAGE),
    ('POST', r'paie/.*/signer', SIGNE_BE),
    ('POST', r'paie/', SB),
    ('POST', r'paiements', {'TRESORERIE'}),
    # réallocations
    ('POST', r'reallocations$', ENGAGE | {'DUO'}),
    ('POST', r'.*/(abandonner|complement)$', ENGAGE | {'DUO'}),
    ('POST', r'.*/avis', {'COMITE'}),
    ('POST', r'.*/(decision)$', {'DG'}),
    ('POST', r'.*/mesure_conservatoire', {'DG'}),
    ('POST', r'reallocations/.*/(proposer|renvoyer)', {'DAF'}),
    ('POST', r'.*/executer', SB),
    ('POST', r'.*/(resolution|tutelles)', SB | {'SECRETARIAT'}),
    ('POST', r'reallocations/', SB | {'SDFBM', 'DAF'}),
    # référentiels et exercice
    ('POST', r'.*/rendre_executoire', {'DG'}),
    ('POST', r'(points-controle|versions)/validate_or_reject', VALIDEURS),
    ('POST', r'exercices/validate_or_reject', VALIDEURS),
    ('POST', r'.*/validate_or_reject', VALIDEURS),
    ('POST', r'nomenclature/(init_create|verifier-creation)', {'CSB', 'PROGRAMME'}),
    ('POST', r'lignes/', SB),
    ('POST', r'', {'CSB'}),
    # lectures
    ('GET', r'(exercices|versions|points-controle|plans-codification|lignes|natures|nomenclature|parametres|sources-financement|structures)/pending', VALIDEURS),
    ('GET', r'lignes/imputables', ENGAGE | DEMANDEURS),
    ('GET', r'engagements/a_signer', SIGNE_BE),
    ('GET', r'engagements/propositions', ENGAGE),
    ('GET', r'(plans-codification|versions)/modele', {'CSB'}),   # modèle à remplir avant l'import
    ('GET', r'reallocations/(classement|lignes)', ENGAGE | {'DUO'}),   # formulaire de demande
    ('GET', r'.*/propositions/AVANT_PROJET', TOUS - {'LECTEUR'}),   # le lecteur de la campagne n'est pas du ranch
    ('GET', r'versions|exercices/\{annee\}/cloture|campagnes/\{annee\}/(projets|versions|propositions/PPA)', TOUTE_SODEPA),
    ('GET', r'', TOUS),
]


def attendu(m, route):
    for mm, rx, roles in ATTENDU:
        if (mm == m or mm == '*' or (mm == '*W' and m != 'GET')) and re.match(rx, route): return roles
    raise KeyError((m, route))


# ─── Requêtes fabriquées d'après le contrat ──────────────────────────────────
contrat = {}
def schema(s):
    while '$ref' in s: s = contrat['components']['schemas'][s['$ref'].split('/')[-1]]
    return s
def valeur(s, nom=''):
    s = schema(s); t = s.get('type')
    if s.get('enum'): return s['enum'][0]
    if t == 'object' or 'properties' in s: return {k: valeur(v, k) for k, v in s.get('properties', {}).items()}
    if t == 'array': return [valeur(s['items'], nom)]
    if t in ('integer', 'number'):
        if nom.lower().startswith('annee'): return 2027
        if nom in ('mois', 'trimestre'): return 1
        return max(int(s.get('minimum', 1)), 1)
    if t == 'boolean': return True
    f = s.get('format')
    if f == 'uuid': return structure('RANCH_NDOKAYO') if nom == 'structureId' else str(uuid.uuid4())   # le ranch : la structure du DUO et du CSAFC
    if f == 'date': return '2027-02-10'
    if f == 'date-time': return '2027-02-10T09:00:00Z'
    return {'compteCode': '6043', 'code': 'P09', 'moisDebut': '2027-01'}.get(nom, 'Essai des droits')


def remplacements():
    return {'annee': '2028', 'mois': '3', 'numero': '1', 'rang': '1', 'programmeId': element('P01'), 'type': 'TRESORERIE', 'code': 'SEUIL_ALERTE'}


def routes():
    global contrat
    contrat = json.loads(appel('GET', '/../v3/api-docs').brut) if False else json.loads(urllib.request.urlopen(urllib.request.Request(API.replace('/api', '') + '/v3/api-docs', headers={'X-Correlation-Id': 'h'})).read())
    for p, o in sorted(contrat['paths'].items()):
        if not p.startswith('/api/budget/'): continue
        for m, x in o.items():
            r = p[len('/api/budget/'):]
            if '/propositions/{type}/{objetId}' in r:
                for t, k in (('PPA', 'programme'), ('AVANT_PROJET', 'structure')): yield m.upper(), r.replace('{type}/{objetId}', f'{t}/{{{k}}}'), x
            else: yield m.upper(), r, x


def requete(m, route, x, remp):
    """(chemin, corps ou None, type) d'un appel bien formé."""
    noms = {**remp, 'programme': element('P01') if '{programme}' in route else '', 'structure': structure('RANCH_NDOKAYO') if '{structure}' in route else ''}
    chemin = '/budget/' + re.sub(r'\{(\w+)\}', lambda g: noms.get(g[1]) or str(uuid.uuid4()), route)
    q = {}
    for p in x.get('parameters', []):
        if p['in'] == 'query' and p.get('required'): q[p['name']] = valeur(p['schema'], p['name'])
    if q: chemin += '?' + urllib.parse.urlencode(q, doseq=True)
    c_ = x.get('requestBody', {}).get('content', {})
    if 'application/json' in c_: return chemin, valeur(c_['application/json']['schema']), 'json'
    if c_:
        s = schema(next(iter(c_.values()))['schema']); champs, fichiers = {}, []
        for k, v in s.get('properties', {}).items():
            v = schema(v); f = v if v.get('type') != 'array' else schema(v['items'])
            if f.get('format') == 'binary': fichiers.append((k, 'plan.xlsx' if k == 'fichier' else 'piece.pdf', classeur_plan() if k == 'fichier' else pdf()))
            else: champs[k] = valeur(v, k)
        for p in x.get('parameters', []):
            if p['in'] == 'query': pass
        return chemin, (champs, fichiers), 'form'
    return chemin, None, None


def appeler_(role, m, req):
    chemin, corps, t = req; k = c(role)
    if t == 'form': return k.envoyer(chemin, corps[0], corps[1], m)
    return k.appeler(m, chemin, corps)


MESURE = {}


def mesurer():
    remp = remplacements(); lot = [(m, r, requete(m, r, x, remp)) for m, r, x in routes()]
    [c(role).jeton() for role in ROLES_H]
    # d'abord les refus attendus : une action réussie par un compte admis ne change pas ce que voient les autres
    travaux = sorted(((m, r, q, role) for m, r, q in lot for role in ROLES_H), key=lambda t: (t[3] in attendu(t[0], t[1]), t[0] != 'GET'))
    def un_(t): return (t[0], t[1], t[3]), appeler_(t[3], t[0], t[2])
    with ThreadPoolExecutor(8) as ex: MESURE.update(ex.map(un_, travaux))
    print(f'  {len(lot)} routes × {len(ROLES_H)} comptes = {len(MESURE)} appels', flush=True)


GROUPE_H = {'CSPP', 'EVALUATION', 'CSB'}


def campagne_2028():
    soumis(c('CSB').post('/budget/exercices/init_create', {'annee': 2028})); u = '/budget/campagnes/2028'
    reussi(c('DPD').post('/budget/campagnes', {'annee': 2028, 'circulaireReference': 'CIRC-H', 'circulaireRecueLe': '2027-07-01', 'orientations': 'x'})); reussi(c('DPD').post(u + '/lettre/soumettre')); reussi(c('DG').post(u + '/lettre/signer'))
    reussi(c('DPD').put(u + '/groupe', {'membres': [{'utilisateurId': compte_id(r), 'role': f} for r, f in (('CSPP', 'PRESIDENT'), ('EVALUATION', 'SECRETAIRE'), ('CSB', 'MEMBRE'))]})); reussi(c('DPD').post(u + '/groupe/soumettre')); reussi(c('DG').post(u + '/groupe/signer', {'reference': 'DEC-H'}))
    import outil; outil._jetons.clear(); mesurer()


depart('executoire', '2027-07-05', campagne_2028)


def bilan(filtre):
    """Compare la mesure à la table pour les routes choisies ; rend les écarts en clair."""
    e = []
    for (m, r) in sorted({k[:2] for k in MESURE}):
        if not filtre(m, r): continue
        rep = {role: MESURE[m, r, role] for role in ROLES_H}; a = attendu(m, r)
        forme = [role for role in a if rep[role].statut == 400 and (rep[role].get('errors') or rep[role].code == 'REQUETE_INVALIDE')]
        indus = [f'{x}:{rep[x].statut}' for x in ROLES_H if x not in a and rep[x].statut != 403]; prives = [x for x in ROLES_H if x in a and rep[x].statut == 403]; pannes = [f'{x}:{rep[x].statut}' for x in ROLES_H if rep[x].statut >= 500 and rep[x].statut != 503]
        if indus: e.append(f'{m} {r} : ouvert à tort à {indus}')
        if prives: e.append(f'{m} {r} : refusé à tort à {prives}')
        if pannes: e.append(f'{m} {r} : erreur interne {pannes}')
        if forme: e.append(f'{m} {r} : requête mal formée, droit non éprouvé pour {forme} ({rep[forme[0]].message} {rep[forme[0]].get("errors")})')
    vrai(not e, f'{len(e)} écart(s)\n      ' + '\n      '.join(e))


for rang, (titre, f) in enumerate({
    'Lectures': lambda m, r: m == 'GET',
    'Référentiels et exercice': lambda m, r: m != 'GET' and re.match('exercices|lignes|natures|nomenclature|parametres|plans|points|sources|structures|versions', r),
    'Dépenses': lambda m, r: m != 'GET' and re.match('anomalies|bons|caisse|engagements|liquidations|paie|visas', r),
    'Réallocations': lambda m, r: m != 'GET' and r.startswith('reallocations'),
    'Recettes, écarts, rapports': lambda m, r: m != 'GET' and re.match('recettes|ecarts|rapports|indicateurs', r),
    'Élaboration': lambda m, r: m != 'GET' and r.startswith('campagnes'),
}.items(), 1): cas(f'TST-BUD-H-{rang:02}', f'{titre} : chaque route, chaque profil', 'H-04')(lambda f=f: bilan(f))


@cas('TST-BUD-H-07', "Sans jeton, ou avec un jeton falsifié : 401 sur toutes les routes")
def _():
    remp = remplacements(); lot = [(m, r, requete(m, r, x, remp)[0]) for m, r, x in routes()]
    with ThreadPoolExecutor(8) as ex: e = [f'{m} {r} : {s}' for (m, r, _), s in zip(lot, ex.map(lambda t: (appel(t[0], t[2]).statut, appel(t[0], t[2], jeton='eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4In0.').statut), lot)) if s != (401, 401)]
    vrai(not e, '\n      '.join(e[:20]))


@cas('TST-BUD-H-08', "Arbitrer une ligne de P02 : les membres du groupe de travail, personne d'autre (ni le chef de P01)", 'H-07')
def _():
    u, s = '/budget/campagnes/2028', structure('RANCH_NDOKAYO'); src = un("select id from budget_source_financement where actif limit 1")
    x = (c('DUO').post(f'{u}/propositions/AVANT_PROJET/{s}/lignes', {'volet': 'FONCTIONNEMENT', 'elementId': element(MG), 'natureId': nature('MATERIEL'), 'sourceId': src, 'montant': 4_000_000})); vrai(x.ok or x.code == 'LIGNE_EXISTANTE', str(x))   # la matrice a pu reprendre 2027
    reussi(c('DUO').post(f'{u}/propositions/AVANT_PROJET/{s}/transmettre')); n = reussi(c('CSB').post(u + '/projets'))['numero']; l = [x for x in reussi(c('CSB').get(f'{u}/projets/{n}/lignes', size=100)).contenu if 'P02' in x['reference']][0]['id']; e = []
    for i, role in enumerate(sorted(ROLES_H, key=lambda r: r in GROUPE_H)):
        r = c(role).put(f'{u}/projets/{n}/lignes/{l}', {'montant': 1_000_000 + i, 'commentaire': 'Essai des droits'}); juste = r.ok if role in GROUPE_H else r.statut == 403
        if not juste: e.append(f'{role} : {r.statut} {r.code}')
    vrai(not e, str(e))


@cas('TST-BUD-H-09', "Étanchéité : l'abattoir ne lit ni n'ouvre un seul dossier du ranch, objet par objet", 'H-31')
def _():
    b = signe('CSAFC', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-H9', 'objet': 'Vaccins du ranch H9', 'beneficiaire': 'Fournisseur', 'imputations': imput(('VACCINS', 3_000_000))}, ['DUO']); v = vise('AGENT', 'CT-H9V', imput(('VEAUX', 200_000)))
    e = reussi(c('TRESORERIE').post('/budget/recettes/encaissements', {'cle': 'E-H9', 'structureId': structure('RANCH_NDOKAYO'), 'natureId': nature('BOVINS'), 'montant': 500_000, 'dateEncaissement': '2027-06-15', 'lieu': 'BANQUE', 'reference': 'Q-H9'}))
    piece = un(f"select id from budget_engagement_piece where engagement_id='{b}' limit 1") if un("select to_regclass('budget_engagement_piece')") else None; L = ligne('VACCINS')
    fautes = []
    for p in [f"/budget/engagements/{b}", f"/budget/engagements/{b}/document", f"/budget/engagements/{b}/paiements", f"/budget/visas/{v['id']}", f"/budget/visas/{v['id']}/document", f'/budget/lignes/{L}', f'/budget/lignes/{L}/mouvements', f'/budget/lignes/{L}/mouvements/export?format=PDF', f"/budget/campagnes/2028/propositions/AVANT_PROJET/{structure('RANCH_NDOKAYO')}"] + ([f"/budget/engagements/{b}/pieces/{piece}"] if piece else []):
        x = c('DUO2').get(p), c('CSAFC2').get(p), c('DUO').get(p)
        if x[0].statut not in (403, 404) or x[1].statut not in (403, 404) or not x[2].ok: fautes.append(f'{p} : {[y.statut for y in x]}')
    marque = [structure('RANCH_NDOKAYO'), 'Ndokayo', 'H9']
    for p in ('visas', 'engagements', 'liquidations', 'reallocations', 'recettes/encaissements', f'lignes?exerciceId={exercice(2027)}', f'situation?exerciceId={exercice(2027)}', 'bons-commande', 'ecarts?annee=2027&mois=6', 'rapports', 'caisse-b?annee=2027', 'paie?annee=2027', 'lignes/imputables', 'recettes/fiche?annee=2027&mois=6', 'campagnes/2028/propositions', 'reallocations/etat?annee=2027', 'reallocations/lignes?annee=2027'):
        for role in ('DUO2', 'CSAFC2'):
            r = c(role).get('/budget/' + p); t = json.dumps(r.json, ensure_ascii=False)
            if r.ok and any(m in t for m in marque): fautes.append(f'{role} voit le ranch dans {p}')
            if r.statut not in (200, 403): fautes.append(f'{role} {p} : {r.statut} {r.message}')
    vrai(not fautes, '\n      '.join(fautes))


def jetons_neufs():
    """Les droits d'un compte restent en mémoire cinq secondes : un changement s'applique au plus tard à ce moment."""
    import outil; outil._jetons.clear(); time.sleep(5.2)


@cas('TST-BUD-H-10', "Délégation : le délégataire reçoit les droits et le périmètre du délégant, et les perd à l'échéance", 'H-04')
def _():
    from datetime import datetime, timedelta, timezone
    horloge(); jetons_neufs(); lire = lambda: c('RIEN').get('/budget/engagements', size=100); refus(lire(), 403); t = datetime.now(timezone.utc); iso = lambda d: (t + timedelta(days=d)).strftime('%Y-%m-%dT%H:%M:%SZ')
    reussi(MAKER.post('/organigramme/delegations', {'delegantId': compte_id('DUO'), 'delegataireId': compte_id('RIEN'), 'typeDelegation': 'TOTALE', 'dateDebut': iso(-1), 'dateFin': iso(5)})); vrai(decider('DELEGATION%'), 'délégation sans circuit'); vrai(un('select count(*) from delegations_pouvoir') == '1', 'délégation non créée'); jetons_neufs(); r = reussi(lire()); vrai(r.contenu, 'aucun dossier'); attend({x.get('structure') or x.get('structureLibelle') for x in r.contenu}, {x.get('structure') or x.get('structureLibelle') for x in c('DUO').get('/budget/engagements', size=100).contenu}, 'dossiers du délégataire et du délégant')
    psql(f"update delegations_pouvoir set date_debut=now()-interval '3 day', date_fin=now()-interval '1 day' where delegataire_id='{compte_id('RIEN')}'"); time.sleep(5.2); refus(lire(), 403); jetons_neufs(); refus(lire(), 403)


@cas('TST-BUD-H-11', "Affectation échue : l'ancien titulaire ne lit plus rien, cinq secondes plus tard au plus")
def _():
    reussi(c('DUO2').get('/budget/engagements')); a = un(f"select a.id from affectations_postes a join rh_employes e on e.id=a.employe_id where e.utilisateur_id='{compte_id('DUO2')}' and a.statut='ACTIF' limit 1"); psql(f"update affectations_postes set date_debut=current_date-30, date_fin=current_date-1 where employe_id=(select employe_id from affectations_postes where id='{a}')")
    r = c('DUO2').get('/budget/engagements'); vrai(r.statut == 403 or not r.contenu, 'dossiers encore visibles'); time.sleep(5.2); refus(c('DUO2').get('/budget/engagements'), 403); jetons_neufs(); refus(c('DUO2').get('/budget/engagements'), 403)


if __name__ == '__main__':
    jouer('H', 'Droits : routes × profils')
