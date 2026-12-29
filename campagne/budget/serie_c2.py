"""Série C, suite — marchés, missions, réparations, études, paie, caisse B, régime transitoire, situation, alertes (US-BUD-212, 217 à 225)."""
from depenses import *
from serie_c import DGC, E, E1, annuler, be, csafc, direct, disponible, duo, sb, texte_pdf
import outil; outil._cas.clear()

PV = ('facture', 'serviceFait', 'pvReception')


def paie(role, mois, montants, ref='ETATS-2027-03', piece=True, annee=2027):
    return c(role).envoyer(f'/budget/paie/{annee}/{mois}', {'paie': {'reference': ref, 'lignes': imput(*montants, annee=annee)}}, [('document', 'etats.pdf', pdf())] if piece else None)


def caisse(role, ref, montants, piece=True):
    return c(role).envoyer('/budget/caisse-b/reapprovisionnements', {'reapprovisionnement': {'reference': ref, 'beneficiaire': 'Régisseur', 'imputations': imput(*montants)}}, [('document', 'demande.pdf', pdf())] if piece else None)


def justifier(role, bon, ref, montants, piece=True):
    return c(role).envoyer(f'/budget/caisse-b/reapprovisionnements/{bon}/justifications', {'justification': {'reference': ref, 'depenses': imput(*montants)}}, [('document', 'justificatifs.pdf', pdf())] if piece else None)


depart('executoire', '2027-02-01')


# ─── Marchés sur plusieurs exercices ─────────────────────────────────────────
@cas('TST-BUD-212-01', 'Marché de 80 000 000 sur deux exercices : BE de 50 000 000 en 2027, 30 000 000 à reprendre en 2028', 'H-11')
def _():
    d = disponible('D_VEHICULE'); r = reussi(direct('CSB', 'M-2027-01', [('D_VEHICULE', 50_000_000)], 'MARCHE', montantContrat=80_000_000, reprises=[{'annee': 2028, 'montant': 30_000_000}]))
    attend((r['engagement']['montant'], r['engagement']['support'], disponible('D_VEHICULE')), (50_000_000, 'MARCHE', d - 50_000_000)); x = [y for y in reussi(sb().get('/budget/engagements/reprises', annee=2028)).json]; attend([y['montant'] for y in x], [30_000_000]); globals()['MA'] = be(r)


@cas('TST-BUD-212-02', 'Tranches incohérentes : somme différente du contrat, année passée, deux fois la même année, contrat sous 15 000 000', 'H-11')
def _():
    for m, k, rep in ((50_000_000, 80_000_000, [(2028, 29_999_999)]), (50_000_000, 80_000_000, [(2026, 30_000_000)]), (50_000_000, 80_000_000, [(2027, 30_000_000)]), (50_000_000, 80_000_000, [(2028, 15_000_000), (2028, 15_000_000)]), (14_999_999, 14_999_999, [])):
        refus(direct('CSB', 'M-2027-02', [('D_VEHICULE', m)], 'MARCHE', montantContrat=k, reprises=[{'annee': a, 'montant': x} for a, x in rep]), 400)


@cas('TST-BUD-212-03', "Marché au-delà du crédit de l'exercice : refusé, rien n'est engagé ni à reprendre")
def _(): d = situation('D_VEHICULE'); refus(direct('CSB', 'M-2027-03', [('D_VEHICULE', 120_000_000)], 'MARCHE', montantContrat=150_000_000, reprises=[{'annee': 2028, 'montant': 30_000_000}]), 409); attend(situation('D_VEHICULE'), d); attend(len(sb().get('/budget/engagements/reprises', annee=2028).json), 1)


@cas('TST-BUD-212-04', 'Marché : circuit de la Direction Générale, contrat, dossier fiscal et attestation ARMP exigés ; pas de bon de commande', 'H-11')
def _():
    p = {x['type'] for x in E(MA)['piecesExigees']}; attend(p, {'CONTRAT', 'DOSSIER_FISCAL', 'ATTESTATION_ARMP'}); completer('CSB', MA); reussi(sb().post(f'/budget/engagements/{MA}/transmettre')); signer(MA, DGC); attend((E1(MA)['etat'], bool(E(MA)['bonCommande'])), ('SIGNE', False))


# ─── Missions ────────────────────────────────────────────────────────────────
@cas('TST-BUD-217-01', 'Mission de 1 200 000 : engagée, avance de 780 000 proposée au paiement, solde de 420 000 en attente des justificatifs')
def _():
    v = vise('CSB', 'TDR-01', imput(('D_MISSION', 1_200_000)), 'MISSION', demandeur='AGENT'); i = signe('CSB', {'visaId': v['id'], 'beneficiaire': 'Agent en mission', 'imputations': imput(('D_MISSION', 1_200_000))}, DGC); globals()['MI'] = i
    e = E1(i); attend((e['montant'], e['montantLiquide'], e['resteALiquider'], e['resteAPayer']), (1_200_000, 780_000, 420_000, 780_000)); a = [x for x in reussi(c('TRESORERIE').get('/budget/liquidations', aPayer='true', size=100)).contenu if x['engagementId'] == i]; attend([(x['type'], x['montant']) for x in a], [('AVANCE', 780_000)])


@cas('TST-BUD-217-02', 'Le solde ne se liquide qu\'avec les pièces justificatives')
def _():
    r = liquider('DG', MI, imput(('D_MISSION', 420_000)), 'OM-01', True, ()); vrai(r.statut in (400, 409), str(r)); reussi(payer('TRESORERIE', E1(MI)['numero'], 780_000, 'AV-01')); r = liquider('DG', MI, imput(('D_MISSION', 420_000)), 'OM-01', True, ('justificatifs',)); reussi(r); e = E1(MI); attend((e['montantLiquide'], e['resteAPayer']), (1_200_000, 420_000)); controler_les_montants()


@cas('TST-BUD-217-03', 'Pas de crédit, pas d\'avance : visa refusé, aucun bon ni avance')
def _():
    i = be(reussi(direct('CSB', 'CONV-M', [('D_MISSION', disponible('D_MISSION') - 500_000)]))); v = reussi(visa('AGENT', 'MISSION', 'TDR-02', imput(('D_MISSION', 1_200_000)))); refus(sb().post(f"/budget/visas/{v['id']}/viser"), 409); refus(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'X', 'imputations': imput(('D_MISSION', 1_200_000))}), 409); reussi(annuler('CSB', i))


# ─── Réparations et études ───────────────────────────────────────────────────
@cas('TST-BUD-218-01', 'Réparation de 650 000 : visa, autorisation du DG, BE et bon de commande ; initiateur comptable-matières')
def _():
    v = vise('CSB', 'FE-01', imput(('D_ENTRETIEN', 650_000)), 'REPARATION_VEHICULE', demandeur='AGENT', usage='SERVICE'); corps = {'visaId': v['id'], 'beneficiaire': 'Garage', 'imputations': imput(('D_ENTRETIEN', 650_000))}; refus(engager('CSB', corps), 409); refus(c('DAF').post(f"/budget/visas/{v['id']}/autoriser"), 403)
    reussi(c('DG').post(f"/budget/visas/{v['id']}/autoriser")); i = signe('CSB', corps, DGC); d = E(i); vrai(d['bonCommande'], 'pas de bon de commande'); t = json.dumps(d.json, ensure_ascii=False).lower() + json.dumps(sb().get('/budget/visas/' + v['id']).json, ensure_ascii=False).lower(); vrai('comptable-matières' in t, 'initiateur absent du dossier')


@cas('TST-BUD-218-02', 'Réparation de 300 000 : seul un BE est établi')
def _(): v = vise('CSB', 'FE-02', imput(('D_ENTRETIEN', 300_000)), 'REPARATION_VEHICULE', demandeur='AGENT', autorise=False, usage='COMMERCIAL'); reussi(c('DG').post(f"/budget/visas/{v['id']}/autoriser")); i = signe('CSB', {'visaId': v['id'], 'beneficiaire': 'Garage', 'imputations': imput(('D_ENTRETIEN', 300_000))}, DGC); d = E(i); attend((d['engagement']['support'], bool(d['bonCommande'])), ('BON_ENGAGEMENT', False))


@cas('TST-BUD-218-03', "Usage du véhicule obligatoire pour une réparation ; fiche d'entretien, diagnostic et pro forma exigés")
def _():
    r = visa('AGENT', 'REPARATION_VEHICULE', 'FE-03', imput(('D_ENTRETIEN', 300_000))); refus(r, 400); p = {x['type'] for x in sb().get('/budget/engagements/regles', typeDepense='REPARATION_VEHICULE', structureId=structure('DG'), montant=650_000).json['pieces']}; attend(p, {'FICHE_ENTRETIEN', 'DIAGNOSTIC', 'PRO_FORMA'})


@cas('TST-BUD-219-01', 'Étude de 8 000 000 : visa, autorisation du DG, BE et bon de commande ; le Service Financier est prévenu')
def _():
    v = vise('CSB', 'TDR-E1', imput(('D_ETUDES', 8_000_000)), 'ETUDE', demandeur='AGENT'); corps = {'visaId': v['id'], 'beneficiaire': 'Cabinet', 'imputations': imput(('D_ETUDES', 8_000_000))}; refus(engager('CSB', corps), 409); reussi(c('DG').post(f"/budget/visas/{v['id']}/autoriser")); n = len(messages('TRESORERIE')); i = signe('CSB', corps, DGC); vrai(E(i)['bonCommande'], 'pas de bon de commande')
    m = messages('TRESORERIE')[n:]; vrai(any(E1(i)['numero'] in x for x in m), f'Service Financier non prévenu : {m}')


# ─── Formation, foire, obsèques ──────────────────────────────────────────────
@cas('TST-BUD-220-01', 'Foire de 3 000 000 et formation : engagées sur TDR, signées, transmises au Service Financier, payables en espèces')
def _():
    for t, ref, l, m in (('FOIRE', 'TDR-F1', 'D_MATERIEL', 3_000_000), ('FORMATION', 'TDR-F2', 'D_FORMATION', 1_000_000)):
        d = disponible(l); i = be(reussi(direct('CSB', ref, [(l, m)], t))); completer('CSB', i); reussi(sb().post(f'/budget/engagements/{i}/transmettre')); n = len(messages('TRESORERIE')); signer(i, DGC); attend(disponible(l), d - m); attend([x['type'] for x in E(i)['piecesExigees']], ['TDR'], t); vrai(any(E1(i)['numero'] in x for x in messages('TRESORERIE')[n:]), f'{t} : Service Financier non prévenu')


@cas('TST-BUD-220-02', "Obsèques de 1 500 000 : décision et état récapitulatif exigés avant la signature")
def _():
    i = be(reussi(direct('CSB', 'DEC-O1', [('D_MATERIEL', 1_500_000)], 'OBSEQUES'))); attend({x['type'] for x in E(i)['piecesExigees']}, {'DECISION', 'ETAT_RECAPITULATIF'}); r = refus(sb().post(f'/budget/engagements/{i}/transmettre'), 409); vrai('récapitulatif' in json.dumps(r.json, ensure_ascii=False).lower(), str(r)); completer('CSB', i); reussi(sb().post(f'/budget/engagements/{i}/transmettre')); signer(i, DGC); attend(E1(i)['etat'], 'SIGNE')


# ─── Paie ────────────────────────────────────────────────────────────────────
@cas('TST-BUD-221-01', 'Paie de mars : un BE par structure et par nature, signés ensemble par le DG, liquidés aussitôt', 'H-20')
def _():
    globals()['PM'] = [('D_PAIE', 12_000_000), ('R_PAIE', 5_000_000), ('A_PAIE', 3_000_000)]; r = reussi(paie('CSB', 3, PM)); attend((r['dejaEngagee'], r['paie']['bons'], r['paie']['total'], r['paie']['aSigner']), (False, 3, 20_000_000, 3)); refus(sb().post('/budget/paie/2027/3/signer'), 403)
    for x in ('DAF', 'SDFBM', 'DUO'): vrai(not c(x).post('/budget/paie/2027/3/signer').ok, f'{x} signe la paie')
    p = reussi(c('DG').post('/budget/paie/2027/3/signer')); attend(p['aSigner'], 0); attend([situation(l)[2:4] for l, _ in PM], [(m, m) for _, m in PM]); controler_les_montants()


@cas('TST-BUD-221-02', 'Même paie engagée une seconde fois : sans effet', 'H-20')
def _(): r = reussi(paie('AGENT', 3, PM)); attend(r['dejaEngagee'], True); attend(situation('D_PAIE')[2], 12_000_000)


@cas('TST-BUD-221-03', 'Ligne insuffisante : la paie passe, le SB et la DAF sont alertés « dépassée de 4 500 000, réallocation à prévoir »', 'H-20')
def _():
    reussi(paie('CSB', 4, [('A_PAIE', disponible('A_PAIE') - 2_000_000)], 'ETATS-04')); attend(disponible('A_PAIE'), 2_000_000); reussi(paie('CSB', 5, [('A_PAIE', 6_500_000)], 'ETATS-05')); attend(disponible('A_PAIE'), -4_500_000)
    for r in ('CSB', 'DAF'): m = messages(r, 'réallocation à prévoir'); vrai(len(m) == 1 and 'dépassée de 4 500 000' in m[0], f'{r} : {m}')


@cas('TST-BUD-221-04', 'Paie sans état signé, mois inconnu, montant nul, ligne de recette, autre exercice, autre rôle : refus')
def _():
    refus(paie('CSB', 6, [('D_PAIE', 5)], piece=False), 400); refus(paie('CSB', 13, [('D_PAIE', 5)]), 400); refus(paie('CSB', 6, [('D_PAIE', 0)]), 400); vrai(paie('CSB', 6, [('R_BOVINS', 5)]).statut in (400, 409), 'recette'); vrai(paie('CSB', 6, [(ligne('D_PAIE', 2026), 5)]).statut in (400, 409), 'autre exercice')
    for r in ('CSAFC', 'DUO', 'LECTEUR'): refus(paie(r, 6, [('D_PAIE', 5)]), 403)


# ─── Caisse B ────────────────────────────────────────────────────────────────
@cas('TST-BUD-222-01', 'Réapprovisionnement de 1 500 000 : engagé sur la ligne de la caisse', 'H-16, H-17')
def _():
    r = reussi(caisse('CSAFC', 'RB-01', [('R_MATERIEL', 1_500_000)])); globals()['CB'] = be(r); attend(situation('R_MATERIEL')[2], 1_500_000); refus(justifier('CSAFC', CB, 'J-0', [('R_MISSION', 1000)]), 409); completer('CSAFC', CB); reussi(csafc().post(f'/budget/engagements/{CB}/transmettre')); signer(CB, ['DUO'])


@cas('TST-BUD-222-02', 'Plafond de 7 500 000 : atteint exactement, accepté ; un franc de plus, refusé', 'H-17')
def _():
    refus(caisse('CSAFC', 'RB-02', [('R_PAIE', 6_000_001)]), 409); d = disponible('R_PAIE'); i = be(reussi(caisse('CSAFC', 'RB-03', [('R_PAIE', 6_000_000)]))); refus(caisse('CSAFC', 'RB-04', [('R_PAIE', 1)]), 409); reussi(annuler('DUO', i)); attend(disponible('R_PAIE'), d)


@cas('TST-BUD-222-03', 'Justification de 1 380 000 sur trois lignes : chaque dépense sur sa ligne, caisse liquidée d\'autant', 'H-16')
def _():
    dep = [('R_MISSION', 400_000), ('R_ENTRETIEN', 600_000), ('VEAUX', 380_000)]; r = reussi(justifier('CSAFC', CB, 'J-1', dep)); attend(r['montant'], 1_380_000); attend([situation(l)[2:5] for l, _ in dep], [(m, m, m) for _, m in dep], 'engagé, liquidé, payé'); e = E1(CB, 'CSAFC')
    attend((situation('R_MATERIEL')[2], e['resteALiquider']), (120_000, 120_000), 'reste sur la caisse'); controler_les_montants()


@cas('TST-BUD-222-04', "Justifier plus que le reste, sur la ligne de caisse, sur une autre structure, sans pièce : refus", 'H-16')
def _():
    for m, p, st in (([('R_MISSION', 120_001)], True, 409), ([('R_MATERIEL', 1000)], True, 400), ([('A_MATERIEL', 1000)], True, 400), ([('R_MISSION', 1000)], False, 400)): r = justifier('CSAFC', CB, 'J-2', m, p); vrai(r.statut in (st, 400, 403, 409) and not r.ok, f'{m} : {r}')
    controler_les_montants(); x = [y for y in reussi(csafc().get('/budget/caisse-b')).json if y['bons']]; attend((x[0]['plafond'], x[0]['encours'], x[0]['possible']), (7_500_000, 120_000, 7_380_000))


# ─── Situation et alertes ────────────────────────────────────────────────────
@cas('TST-BUD-224-01', "Sept regroupements : chaque total est la somme exacte des lignes, égale à la base")
def _():
    ex = exercice(2027); dep = [k for k, v in LIGNES.items() if NATURES[v[2]][2] == 'DEPENSE']; t = [sum(x) for x in zip(*(situation(k) for k in dep))]
    for axe in ('PROGRAMME', 'ACTION', 'ACTIVITE', 'TACHE', 'STRUCTURE', 'NATURE', 'SOURCE', 'LIGNE'):
        s = reussi(sb().get('/budget/situation', exerciceId=ex, axe=axe)); g = lambda x: [x['creditOuvert'], x['misDeCote'], x['engage'], x['liquide'], x['paye'], x['disponible']]; attend(g(s['depenses']), [*t[:5], t[6]], f'{axe} : dépenses')
        m = s['groupes']; attend([sum(g(y['depenses'])[k] for y in m) for k in range(6)], [*t[:5], t[6]], f'{axe} : somme des groupes'); attend(sum(y['recettes']['creditOuvert'] for y in m), 300_000_000, f'{axe} : prévisions de recettes')


@cas('TST-BUD-224-02', "Temps réel : un bon signé figure aussitôt ; taux d'engagement et d'exécution exacts")
def _():
    f = lambda: reussi(sb().get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE', structureId=structure('DG')))['depenses']; a = f(); i = be(reussi(direct('CSB', 'CONV-T', [('D_FERIES', 1000)]))); b = f(); attend(b['engage'], a['engage'] + 1000); vrai(abs(b['tauxEngagement'] - 100 * b['engage'] / b['creditOuvert']) < 0.06 and abs(b['tauxExecution'] - 100 * b['liquide'] / b['creditOuvert']) < 0.06, f"taux {b['tauxEngagement']} / {b['tauxExecution']}"); reussi(annuler('CSB', i))


@cas('TST-BUD-224-03', "Export Excel et PDF : mêmes filtres et même périmètre que l'écran")
def _():
    q = dict(exerciceId=exercice(2027), axe='LIGNE', section='INVESTISSEMENT'); s = reussi(sb().get('/budget/situation', **q)); w = openpyxl.load_workbook(io.BytesIO(reussi(sb().get('/budget/situation/export', format='XLSX', **q)).brut)); v = [x for l in w.active.iter_rows(values_only=True) for x in l]; vrai(s['depenses']['creditOuvert'] in v, f"total {s['depenses']['creditOuvert']} absent"); vrai('Petit matériel' not in ' '.join(str(x) for x in v), 'hors filtre exporté')
    vrai(reussi(sb().get('/budget/situation/export', format='PDF', **q)).brut[:4] == b'%PDF', 'PDF'); w = openpyxl.load_workbook(io.BytesIO(reussi(csafc().get('/budget/situation/export', format='XLSX', exerciceId=exercice(2027), axe='LIGNE')).brut)); t = ' '.join(str(x) for l in w.active.iter_rows(values_only=True) for x in l if x); vrai('Abattoir' not in t, "le CSAFC exporte l'abattoir")


@cas('TST-BUD-224-04', "Périmètre : le CSAFC ne voit que son unité, le SB voit tout")
def _(): s = reussi(csafc().get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE')); attend((len(s['groupes']), s['perimetreGlobal']), (1, False)); attend(len(sb().get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE')['groupes']), 3)


@cas('TST-BUD-225-01', 'Seuil de 80 % : à 81 %, une notification au CSAFC et au chef du budget, une seule fois ; puis une à 100 %')
def _():
    m = lambda r: messages(r, 'Consommation du crédit'); n = {r: len(m(r)) for r in ('CSB', 'CSAFC')}; reste = lambda r: m(r)[n[r]:]; reussi(direct('CSAFC', 'CV-1', [('VACCINS', 7_900_000)])); attend([len(reste(r)) for r in n], [0, 0], 'à 79 %'); reussi(direct('CSAFC', 'CV-2', [('VACCINS', 200_000)]))
    attend([len(reste(r)) for r in n], [1, 1], 'à 81 %'); vrai('81 %' in reste('CSAFC')[0], reste('CSAFC')[0]); reussi(direct('CSAFC', 'CV-3', [('VACCINS', 100_000)])); attend(len(reste('CSB')), 1, 'à 82 %'); reussi(direct('CSAFC', 'CV-4', [('VACCINS', 1_800_000)])); attend(len(reste('CSB')), 2, 'à 100 %'); vrai('100 %' in reste('CSB')[1], reste('CSB')[1]); attend(messages('CSAFC2', 'Achat des vaccins'), [], 'autre unité prévenue')


# ─── Régime transitoire ──────────────────────────────────────────────────────
def avant_la_decision(): budgets((2026,)); soumis(importer(2027, classeur_budget(annee=2027))); horloge('2027-01-10')


depart('referentiels', '2026-12-28T09:00:00', avant_la_decision)
REG = '/budget/exercices/2027/regime_transitoire'


@cas('TST-BUD-223-01', "Sans autorisation, rien ne s'engage avant la décision exécutoire ; seul le chef du budget autorise", 'H-06')
def _():
    refus(paie('CSB', 1, [('D_PAIE', 1000)], 'P-01'), 409); corps = {'referenceActe': 'DG-2027-001', 'motif': 'Budget non exécutoire', 'natures': [nature('PAIE')]}; [refus(c(r).post(REG, corps), 403) for r in ('AGENT', 'DAF', 'DUO')]; refus(sb().post(REG, {**corps, 'referenceActe': ''}), 400); refus(sb().post(REG, {**corps, 'natures': []}), 400); refus(sb().post(REG, {**corps, 'natures': [nature('BOVINS')]}), 400); r = reussi(sb().post(REG, corps)); vrai(r['enVigueur'], str(r))


@cas('TST-BUD-223-02', 'Salaires de janvier : acceptés jusqu\'au douzième exact de 2026, refusés un franc au-dessus', 'H-06')
def _(): m = 140_000_000 // 12; refus(paie('CSB', 1, [('D_PAIE', m + 1)], 'P-01'), 409); reussi(paie('CSB', 1, [('D_PAIE', m)], 'P-01')); attend(situation('D_PAIE')[2], m); globals()['JAN'] = m


@cas('TST-BUD-223-03', "Dépense non obligatoire : achat d'équipement refusé", 'H-06')
def _(): v = visa('AGENT', 'ACQUISITION', 'DA-T1', imput(('D_MATERIEL', 600_000))); r = sb().post(f"/budget/visas/{v['id']}/viser") if v.ok else v; refus(r, 409); refus(direct('CSB', 'CT-1', [('D_MATERIEL', 600_000)]), 409); attend(situation('D_MATERIEL')[1:3], (0, 0))


@cas('TST-BUD-223-04', 'En février, le plafond est de deux douzièmes cumulés', 'H-06')
def _(): horloge('2027-02-10'); refus(paie('CSB', 2, [('D_PAIE', 140_000_000 * 2 // 12 - JAN + 1)], 'P-02'), 409); reussi(paie('CSB', 2, [('D_PAIE', 5_000_000)], 'P-02'))


@cas('TST-BUD-223-05', "Budget exécutoire : les engagements du régime restent sur leurs lignes 2027, le disponible en tient compte", 'H-06')
def _():
    soumis(approuver(2027)); reussi(rendre_executoire(2027)); s = situation('D_PAIE'); attend((s[0], s[2], s[6]), (144_000_000, JAN + 5_000_000, 144_000_000 - JAN - 5_000_000)); controler_les_montants(); refus(sb().post(REG, {'referenceActe': 'X', 'natures': [nature('PAIE')]}), 409); reussi(direct('CSB', 'CT-2', [('D_MATERIEL', 600_000)]))


if __name__ == '__main__': jouer('C2', 'Dépenses, suite')
