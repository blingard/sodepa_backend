"""Série J, première partie — Concurrence et rejeu (US-BUD-113, 240, CT-BUD-11, 12)."""
from depenses import *
from serie_c import direct, annuler, be
from serie_c2 import caisse
import serie_e as E
import serie_f as F
import outil; outil._cas.clear()

ok = lambda l: [r for r in l if isinstance(r, Reponse) and r.ok]


def nets(l, attendus=None):
    """Aucune réponse perdue ni erreur interne ; un refus sous concurrence reste un refus métier, avec son message."""
    p = [str(r) for r in l if not isinstance(r, Reponse) or r.statut >= 500 or (not r.ok and not r.message)]; vrai(not p, f'{len(p)} réponses anormales : {p[:3]}')
    if attendus is not None: attend(len(ok(l)), attendus, f'réussites ({[str(r)[:160] for r in l if not r.ok][:2]})')
    controler_les_montants(); return ok(l)


def connecter(*roles): [c(r).jeton() for r in roles]


depart('executoire', '2027-02-01', lambda: connecter('CSB', 'AGENT', 'AGENT2', 'CSAFC', 'DUO', 'DUO2', 'DG', 'DAF', 'SDFBM', 'TRESORERIE', 'CSAFC2'))


# ─── Une ligne, plusieurs dépenses à la fois ─────────────────────────────────
@cas('TST-BUD-J-01', 'Vingt visas de 1 000 000 au même instant sur une ligne de 10 000 000 : dix passent, dix refus, disponible à zéro', 'RG-BUD-013')
def _():
    v = [reussi(visa('AGENT', 'ACQUISITION', f'J01-{i}', imput(('VACCINS', 1_000_000))))['id'] for i in range(20)]
    r = ensemble([lambda i=i, k=k: c(('CSB', 'AGENT2', 'CSAFC')[k % 3]).post(f'/budget/visas/{i}/viser') for k, i in enumerate(v)]); nets(r, 10); attend(situation('VACCINS'), (10_000_000, 10_000_000, 0, 0, 0, 0, 0))


@cas('TST-BUD-J-02', 'Le même visa accordé par trois personnes au même instant : une seule mise de côté')
def _():
    v = reussi(visa('AGENT', 'ACQUISITION', 'J02', imput(('VEAUX', 700_000))))['id']; r = ensemble([lambda x=x: c(x).post(f'/budget/visas/{v}/viser') for x in ('CSB', 'AGENT2', 'CSAFC') * 2]); nets(r); vrai(len(ok(r)) >= 1, str(r[0])); attend(situation('VEAUX')[1], 700_000)


@cas('TST-BUD-J-03', "Double clic sur l'envoi d'une demande de visa : pas deux visas pour la même pièce")
def _():
    r = ensemble([lambda: visa('AGENT', 'ACQUISITION', 'J03', imput(('VEAUX', 100_000)))] * 4); nets(r); attend((len(ok(r)), int(un("select count(*) from budget_visa where reference_piece='J03'"))), (1, 1), 'visas de la même pièce')


@cas('TST-BUD-J-04', "Visas croisés sur deux lignes (A puis B, B puis A) : aucun blocage mutuel, montants exacts")
def _():
    avant = [situation(x)[1] for x in ('D_MATERIEL', 'D_ETUDES')]
    v = [reussi(visa('AGENT', 'ACQUISITION', f'J04-{i}', imput(*((('D_MATERIEL', 100_000), ('D_ETUDES', 50_000))[::1 if i % 2 else -1]))))['id'] for i in range(16)]
    d = time.time(); r = ensemble([lambda i=i: c('CSB').post(f'/budget/visas/{i}/viser') for i in v]); nets(r, 16); attend([situation(x)[1] for x in ('D_MATERIEL', 'D_ETUDES')], [avant[0] + 1_600_000, avant[1] + 800_000]); vrai(time.time() - d < 15, f'{time.time() - d:.0f} s')


@cas('TST-BUD-J-05', "Un visa engagé deux fois au même instant : un seul bon d'engagement")
def _():
    v = vise('CSB', 'J05', imput(('D_MATERIEL', 500_000)), demandeur='AGENT'); r = ensemble([lambda x=x: engager(x, {'visaId': v['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput(('D_MATERIEL', 500_000))}) for x in ('CSB', 'AGENT') * 2]); nets(r, 1); attend(int(un(f"select count(*) from budget_engagement where visa_id='{v['id']}'")), 1)


@cas('TST-BUD-J-06', "Douze engagements directs au même instant : douze numéros distincts, sans trou, crédit tenu")
def _():
    a = situation('D_ETUDES')[2]; r = ensemble([lambda i=i: direct(('CSB', 'AGENT')[i % 2], f'J06-{i}', [('D_ETUDES', 100_000)]) for i in range(12)]); o = nets(r, 12); n = sorted(int(re_num(x['engagement']['numero'])) for x in o)
    attend(len(set(n)), 12, 'numéros'); attend(n[-1] - n[0], 11, f'numéros sans trou {n}'); attend(situation('D_ETUDES')[2] - a, 1_200_000)


def re_num(n): return ''.join(ch for ch in n.split('-')[-1] if ch.isdigit())


@cas('TST-BUD-J-07', "Signature demandée deux fois, signature pendant une annulation : un seul effet, jamais les deux")
def _():
    i = be(reussi(direct('CSAFC', 'J07', [('R_MATERIEL', 400_000)]))); completer('CSAFC', i); reussi(c('CSAFC').post(f'/budget/engagements/{i}/transmettre')); r = ensemble([lambda: c('DUO').post(f'/budget/engagements/{i}/signer')] * 3); nets(r); attend(len(ok(r)), 1, 'signatures')
    k = be(reussi(direct('CSAFC', 'J07b', [('R_MATERIEL', 300_000)]))); completer('CSAFC', k); reussi(c('CSAFC').post(f'/budget/engagements/{k}/transmettre')); a = situation('R_MATERIEL')[2]
    nets(ensemble([lambda: c('DUO').post(f'/budget/engagements/{k}/signer'), lambda: annuler('DUO', k)])); e = un(f"select etat from budget_engagement where id='{k}'"); attend(situation('R_MATERIEL')[2], a - 300_000 if e.startswith('ANNUL') else a, e)


@cas('TST-BUD-J-08', 'Quatre liquidations de 400 000 au même instant sur un bon de 1 000 000 : deux passent, jamais plus que l\'engagé')
def _():
    i = signe('CSAFC', {'typeDepense': 'FORMATION', 'referencePiece': 'J08', 'objet': 'Formation', 'beneficiaire': 'Prestataire A', 'imputations': imput(('R_MISSION', 1_000_000))}, ['DUO']); globals()['B8'] = i
    r = ensemble([lambda k=k: liquider('DUO', i, imput(('R_MISSION', 400_000)), f'F-J08-{k}') for k in range(4)]); nets(r, 2); attend(situation('R_MISSION')[3], 800_000)
    r = ensemble([lambda: liquider('DUO', i, imput(('R_MISSION', 100_000)), 'F-J08-D')] * 3); nets(r); attend((len(ok(r)), situation('R_MISSION')[3]), (1, 900_000), 'même facture trois fois')


@cas('TST-BUD-J-09', 'Même paiement envoyé six fois au même instant : payé une fois ; paiements différents : jamais plus que le liquidé', 'CT-BUD-12')
def _():
    n = un(f"select numero from budget_engagement where id='{B8}'"); r = ensemble([lambda: payer('TRESORERIE', n, 300_000, 'J09')] * 6); nets(r); attend(situation('R_MISSION')[4], 300_000, 'payé une fois'); attend(len(ok(r)), 6, 'le rejeu rend la même réponse')
    r = ensemble([lambda k=k: payer('TRESORERIE', n, 200_000, f'J09-{k}') for k in range(6)]); nets(r, 3); attend(situation('R_MISSION')[4], 900_000)


@cas('TST-BUD-J-10', "Une réallocation s'exécute pendant qu'un visa prend le même crédit : un seul des deux, jamais de disponible négatif", 'RG-BUD-013')
def _():
    d = situation('R_ENTRETIEN')[6]; i = E.decidee('DUO', 'R_ENTRETIEN', 'R_MATERIEL', 500_000); v = reussi(visa('AGENT', 'ACQUISITION', 'J10', imput(('R_ENTRETIEN', d - 100_000))))['id']
    x = E.R(i)['reallocation']; r = ensemble([lambda: c('CSB').post(f'/budget/visas/{v}/viser'), lambda: c('CSB').post(f'{E.U}/{i}/executer')]); nets(r); s = situation('R_ENTRETIEN'); vrai(s[6] >= 0, str(s)); attend(len(ok(r)), 1, f'{x["etat"]} : {[str(y)[:200] for y in r]}')


@cas('TST-BUD-J-11', 'La même réallocation exécutée trois fois au même instant : les crédits bougent une fois')
def _():
    i = E.decidee('DUO', 'VEAUX', 'R_MATERIEL', 200_000); a = [situation(x)[0] for x in ('VEAUX', 'R_MATERIEL')]; r = ensemble([lambda x=x: c(x).post(f'{E.U}/{i}/executer') for x in ('CSB', 'AGENT2', 'CSB')]); nets(r); attend([situation(x)[0] for x in ('VEAUX', 'R_MATERIEL')], [a[0] - 200_000, a[1] + 200_000])


@cas('TST-BUD-J-12', 'Caisse B : deux réapprovisionnements au même instant ne dépassent pas ensemble le plafond', 'H-16')
def _():
    p = next(x for x in reussi(c('CSAFC').get('/budget/caisse-b')).json if x['possible']); m = p['possible'] * 2 // 3; r = ensemble([lambda k=k: caisse('CSAFC', f'J12-{k}', [('R_PAIE', m)]) for k in range(3)]); nets(r, 1); p = next(x for x in reussi(c('CSAFC').get('/budget/caisse-b')).json if x['encours']); vrai(p['encours'] <= p['plafond'], str(p))


@cas('TST-BUD-J-13', "Recette encaissée cinq fois avec la même clé : comptée une fois")
def _():
    a = situation('R_BOVINS')[5]; r = ensemble([lambda: F.encaisser('CSAFC', 1_250_000, cle='J13', ref='Q-J13')] * 5); nets(r); attend(situation('R_BOVINS')[5] - a, 1_250_000)


@cas('TST-BUD-J-14', "Deux valideurs décident la même demande au même instant : un seul effet ; deux créations identiques : une seule demande")
def _():
    r = reussi(c('CSB').post(f"/budget/natures/{nature('MISSION')}/init_update", {'libelle': 'Missions J14', 'section': 'FONCTIONNEMENT', 'compteCode': NATURES['MISSION'][3]}), 202)
    t = psql("select t.id,u.username from workflows_taches t join workflows_instances i on i.id=t.workflow_instance_id join utilisateurs u on u.id=t.assigne_utilisateur_id where i.entity_name like 'BUDGET%' and t.statut='PENDING' order by t.date_creation desc limit 1")[0]
    x = ensemble([lambda: Compte(t[1]).post('/workflows/task/decision', {'workflowTaskId': t[0], 'decision': 'APPROUVED', 'commentaire': 'Vu'})] * 3); p = [str(y) for y in x if y.statut >= 500]; vrai(not p, str(p)); attend(len(ok(x)), 1, f'décisions {[str(y)[:150] for y in x]}'); decider()
    attend(un(f"select libelle from budget_nature where id='{r['entityId']}'"), 'Missions J14'); r = ensemble([lambda: c('CSB').post('/budget/sources-financement/init_create', {'type': 'SUBVENTION', 'libelle': 'Dotation J14'})] * 3); p = [str(y) for y in r if y.statut >= 500]; vrai(not p, str(p)); decider(); attend(int(un("select count(*) from budget_source_financement where libelle='Dotation J14'")), 1, 'sources créées')


@cas('TST-BUD-J-15', 'Mêlée : 60 gestes au hasard, huit comptes, douze à la fois ; journal et situation restent égaux', 'CT-BUD-11')
def _():
    import random; from concurrent.futures import ThreadPoolExecutor; h = random.Random(2027); L = ['A_MATERIEL', 'A_ENTRETIEN', 'D_ENTRETIEN', 'D_FORMATION', 'D_MISSION']
    def geste(k):
        l = h.choice(L); m = h.randrange(1, 40) * 50_000; r = visa('AGENT', 'ACQUISITION', f'J15-{k}', imput((l, m)))
        if not r.ok: return r
        r2 = c('CSB').post(f"/budget/visas/{r['id']}/viser")
        if not r2.ok or k % 3 == 0: return r2
        if k % 3 == 1: return c('CSB').post(f"/budget/visas/{r['id']}/liberer", {'motif': 'Mêlée'})
        return engager('CSB', {'visaId': r['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput((l, m))})
    with ThreadPoolExecutor(12) as x: r = list(x.map(geste, range(60)))
    nets(r); vrai(len(ok(r)) > 30, f'{len(ok(r))} gestes seulement'); vrai(all(situation(l)[6] >= 0 for l in L), 'disponible négatif')


# ─── Étapes de l'exercice ────────────────────────────────────────────────────
def approuve(): importe = soumis(importer(2027, classeur_budget(annee=2027))); soumis(approuver(2027)); connecter('DG')


depart('referentiels', '2026-12-28', approuve)


@cas('TST-BUD-J-16', 'Décision exécutoire envoyée trois fois au même instant : crédits ouverts une fois')
def _():
    r = ensemble([lambda: rendre_executoire(2027)] * 3); nets(r, 1); attend((situation('VACCINS')[0], int(un("select count(*) from budget_operation"))), (10_000_000, 1))


depart('executoire', '2026-12-15', F.restes_de_2026)


@cas('TST-BUD-J-17', "Clôture validée pendant qu'une dépense part sur l'exercice : après la clôture, plus aucun mouvement", 'RG-BUD-034')
def _():
    horloge('2027-01-05'); a = lambda: int(un(f"select count(*) from budget_mouvement m join budget_ligne l on l.id=m.ligne_id where l.exercice_id='{exercice(2026)}'"))
    reussi(F.trancher('DG', [x['id'] for x in reussi(F.proposer('CSB', (F.BP[0], 'ENGAGEMENT'), (F.BL[0], 'PAIEMENT'))).json])); reussi(c('CSB').post(f'/budget/visas/{F.V0}/liberer', {'motif': 'Clôture'})); reussi(c('CSB').post(F.CLO + '/demander')); connecter('DG', 'AGENT', 'CSB')
    r = ensemble([lambda: c('DG').post(F.CLO + '/valider'), lambda: c('DG').post(F.CLO + '/valider'), lambda: visa('AGENT', 'ACQUISITION', 'J17', imput(('VACCINS', 100_000), annee=2026)), lambda: direct('CSB', 'J17b', [(ligne('D_ETUDES', 2026), 100_000)])]); nets(r); attend(un('select statut from budget_exercice where annee=2026'), 'CLOS')
    n = a(); refus(direct('CSB', 'J17c', [(ligne('D_ETUDES', 2026), 100_000)]), 409); attend(a(), n, 'mouvements après la clôture')


if __name__ == '__main__': jouer('J', 'Concurrence et rejeu')
