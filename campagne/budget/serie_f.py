"""Série F — Recettes, rapprochement, écarts, rapports, clôture et reports (US-BUD-401 à 408)."""
from depenses import *

ENC = '/budget/recettes/encaissements'
_cle = iter(range(1, 999))


def encaisser(role, montant, nature_='BOVINS', unite='RANCH_NDOKAYO', date=None, lieu='CAISSE_A', cle=None, ref=None, libre=None, **plus):
    n = next(_cle)
    return c(role).post(ENC, {'cle': cle or f'ENC-{n}', 'structureId': structure(unite) if unite else None, 'natureId': nature(nature_) if nature_ else None, 'nature': libre,
                              'montant': montant, 'dateEncaissement': date, 'lieu': lieu, 'reference': ref or f'QUIT-{n}', **plus})
def fiche_recettes(role, mois, **k): return reussi(c(role).get('/budget/recettes/fiche', annee=2027, mois=mois, **k))
def rapprochement(mois): return reussi(c('CSB').get('/budget/recettes/rapprochement', annee=2027, mois=mois))
def realise(cle, annee=2027): return situation(cle, annee)[5]
def ecarts(role, mois, **k): return reussi(c(role).get('/budget/ecarts', annee=2027, mois=mois, **k))
def expliquer(role, mois, cle, cause='Livraison reportée', pieces=('justificatif.pdf',)):
    q = urllib.parse.urlencode({'annee': 2027, 'mois': mois, 'ligneId': ligne(cle), 'cause': cause})
    return c(role).envoyer('/budget/ecarts/expliquer', {'annee': 2027, 'mois': mois, 'ligneId': ligne(cle), 'cause': cause}, [('pieces', p, pdf()) for p in pieces])
def rapports(role='CSB', **k): return reussi(c(role).get('/budget/rapports', size=100, **k)).contenu
def rapport(type_, periode, unite=None, role='CSB'):
    r = [x for x in rapports(role, type=type_, annee=2027, periode=periode) if unite is None or x['structureId'] == structure(unite)]
    vrai(r, f'rapport {type_} {periode} {unite or ""} absent'); return reussi(c(role).get(f"/budget/rapports/{r[0]['id']}")).json
def exporter(role, chemin, contient=(), **q):
    """Les deux formats s'ouvrent ; le classeur contient les textes attendus. Rend le texte du classeur."""
    p = reussi(c(role).get(chemin, format='PDF', **q)); vrai(p.brut[:4] == b'%PDF', 'PDF illisible')
    x = reussi(c(role).get(chemin, format='XLSX', **q)); w = openpyxl.load_workbook(io.BytesIO(x.brut)); t = '\n'.join(str(v) for f in w for l in f.iter_rows(values_only=True) for v in l if v is not None)
    for k in contient: vrai(k in t.replace('\u202f', ' ').replace('\xa0', ' '), f'« {k} » absent du classeur'); 
    return t
def depense(cle, montant, ref, liquide=None, paye=None, annee=2027, jour=None, type_='FORMATION'):
    """Une dépense engagée sur pièce, signée, puis liquidée et payée en partie. Rend (identifiant, numéro)."""
    role, sig = ('CSB', ['SDFBM', 'DAF', 'DG']) if cle.startswith('D_') else ('CSAFC', ['DUO']); jour = jour or datetime.now().strftime('%Y-%m-%d')
    i = signe(role, {'typeDepense': 'CONTRAT', 'referencePiece': ref, 'objet': f'Dépense {ref}', 'beneficiaire': 'Fournisseur de campagne', 'imputations': imput((cle, montant), annee=annee)}, sig)
    if liquide: reussi(liquider('DG' if cle.startswith('D_') else 'DUO', i, imput((cle, liquide), annee=annee), f'F-{ref}', date=jour))
    n = fiche('CSB', i)['engagement']['numero']
    if paye: reussi(payer('TRESORERIE', n, paye, f'VIR-{ref}', date=jour))
    return i, n


depart('executoire', '2027-03-10')


# ─── US-BUD-401 — les encaissements ──────────────────────────────────────────
@cas('TST-BUD-401-01', "Vente de bovins de 4 500 000 constatée par la Trésorerie : imputée sur sa ligne, avec le taux de réalisation", 'H-15')
def _():
    r = reussi(encaisser('TRESORERIE', 4_500_000)); attend((r['etat'], r['ligneId'], r['auDelaDesPrevisions']), ('IMPUTE', ligne('R_BOVINS'), False)); attend(realise('R_BOVINS'), 4_500_000)
    l = [x for x in fiche_recettes('CSAFC', 3)['lignes'] if x['ligneId'] == ligne('R_BOVINS')][0]['montants']; attend((l['prevision'], l['duMois'], l['cumul'], l['taux']), (210_000_000, 4_500_000, 4_500_000, round(4.5 / 210 * 100, 2)))


@cas('TST-BUD-401-02', 'Une recette ne consomme aucun crédit et ne touche pas les lignes de dépense')
def _(): attend(situation('R_BOVINS')[1:5], (0, 0, 0, 0)); attend(un("select count(*) from budget_mouvement m join budget_ligne l on l.id=m.ligne_id join budget_nature n on n.id=l.nature_id where m.type='RECETTE' and n.sens='DEPENSE'"), '0')


@cas('TST-BUD-401-03', "Réalisé au-delà de la prévision : l'encaissement suivant est imputé et la ligne est marquée")
def _():
    reussi(encaisser('TRESORERIE', 210_000_000)); r = reussi(encaisser('TRESORERIE', 1_000_000)); attend((r['etat'], r['auDelaDesPrevisions']), ('IMPUTE', True)); attend(realise('R_BOVINS'), 215_500_000)


@cas('TST-BUD-401-04', "Nature sans ligne de produits, ou inconnue : file « à imputer », visible du CSAFC et du SB, qui sont prévenus")
def _():
    a = globals()['A1'] = reussi(encaisser('TRESORERIE', 700_000, 'ABATTAGE'))['id']; b = globals()['A2'] = reussi(encaisser('TRESORERIE', 300_000, None, libre='Vente de fumier'))['id']
    for role in ('CSAFC', 'CSB', 'AGENT'): vrai({a, b} <= {x['id'] for x in reussi(c(role).get(ENC, etat='A_IMPUTER', size=50)).contenu}, f'{role} ne voit pas la file')
    vrai(b not in [x['id'] for x in reussi(c('CSAFC2').get(ENC, size=50)).contenu], "l'autre unité voit l'encaissement"); vrai([m for m in messages('CSAFC') if 'imputer' in m.lower()], 'CSAFC non prévenu'); attend(realise('R_BOVINS'), 215_500_000)


@cas('TST-BUD-401-05', "Le CSAFC impute l'encaissement en attente ; un changement de ligne et une annulation se retrouvent dans les montants")
def _():
    reussi(c('CSAFC').post(f'{ENC}/{A2}/imputer', {'ligneId': ligne('R_BOVINS')})); attend(realise('R_BOVINS'), 215_800_000); refus(c('CSAFC').post(f'{ENC}/{A2}/imputer', {'ligneId': ligne('R_BOVINS')}), 409, code='DEJA_IMPUTE')
    refus(c('CSAFC').post(f'{ENC}/{A2}/annuler', {'motif': ''}), 400); reussi(c('CSAFC').post(f'{ENC}/{A2}/annuler', {'motif': 'Saisi deux fois'})); attend(realise('R_BOVINS'), 215_500_000); refus(c('CSAFC').post(f'{ENC}/{A2}/imputer', {'ligneId': ligne('R_BOVINS')}), 409, code='ENCAISSEMENT_ANNULE')


@cas('TST-BUD-401-06', "Imputer sur une ligne de dépense, d'un autre exercice, d'une autre unité ou inconnue : refus")
def _():
    f = lambda l, role='CSAFC': c(role).post(f'{ENC}/{A1}/imputer', {'ligneId': l}); vrai(f(ligne('VACCINS')).statut in (400, 409), 'ligne de dépense acceptée'); refus(f(ligne('R_BOVINS', 2026)), 409, code='EXERCICE_DE_LA_RECETTE'); refus(f(ligne('A_ABATTAGE')), 403); refus(f(None), 400); refus(f('00000000-0000-0000-0000-0000000000ff'), 400)
    attend(reussi(c('CSB').post(f'{ENC}/{A1}/imputer', {'ligneId': ligne('A_ABATTAGE')}))['etat'], 'IMPUTE'); attend(realise('A_ABATTAGE'), 700_000)


@cas('TST-BUD-401-07', "Le même encaissement renvoyé ne compte qu'une fois ; même clé et autre montant : refus")
def _():
    a = realise('R_BOVINS'); [reussi(encaisser('TRESORERIE', 50_000, cle='ENC-X', ref='Q-X')) for _ in range(2)]; attend(realise('R_BOVINS'), a + 50_000); refus(encaisser('TRESORERIE', 60_000, cle='ENC-X', ref='Q-X'), 409, code='CLE_D_ENCAISSEMENT_REUTILISEE')
    ensemble([lambda: encaisser('TRESORERIE', 10_000, cle='ENC-Y', ref='Q-Y')] * 6); attend(realise('R_BOVINS'), a + 60_000, 'six envois simultanés')


@cas('TST-BUD-401-08', 'Montant nul, négatif, décimal, date future, référence absente, structure absente, nature de dépense, lieu absent : refus')
def _():
    for m in (0, -5, 10.5, None): refus(encaisser('TRESORERIE', m), 400)
    refus(encaisser('TRESORERIE', 5, date='2027-03-11'), 400, code='DATE_FUTURE'); refus(encaisser('TRESORERIE', 5, 'VETO'), 400); refus(encaisser('TRESORERIE', 5, unite=None), 400); refus(encaisser('TRESORERIE', 5, lieu=None), 400); refus(encaisser('TRESORERIE', 5, reference=''), 400)


@cas('TST-BUD-401-09', "Droits : une autre unité, un DUO ou un lecteur n'encaissent pas pour le ranch ; la Trésorerie n'impute pas")
def _():
    for r in ('CSAFC2', 'DUO', 'LECTEUR', 'RIEN'): refus(encaisser(r, 5), 403)
    refus(c('TRESORERIE').post(f'{ENC}/{A1}/imputer', {'ligneId': ligne('A_ABATTAGE')}), 403); refus(c('RIEN').get(ENC), 403)


# ─── US-BUD-402 — la fiche et le rapprochement ───────────────────────────────
@cas('TST-BUD-402-01', "Fiche de mars : prévision, réalisé du mois, cumul et taux, par nature et par unité ; février reste dans le cumul", 'H-15')
def _():
    m, a = fiche_recettes('CSB', 3)['total']['cumul'], realise('A_ABATTAGE'); reussi(encaisser('TRESORERIE', 2_000_000, 'ABATTAGE', 'ABAT_YDE', date='2027-02-15', lieu='BANQUE')); f = fiche_recettes('CSB', 3); attend((f['total']['cumul'], f['total']['duMois']), (m + 2_000_000, m), 'total'); g = fiche_recettes('CSB', 2); attend((g['total']['duMois'], g['total']['cumul']), (2_000_000, 2_000_000), 'février')
    attend(f['total']['prevision'], int(un("select sum(l.credit_initial) from budget_ligne l join budget_exercice x on x.id=l.exercice_id join budget_nature n on n.id=l.nature_id where x.annee=2027 and n.sens='RECETTE'")), 'prévision'); attend(sum(x['montants']['cumul'] for x in f['parNature']), f['total']['cumul'], 'par nature'); attend(sum(x['montants']['cumul'] for x in f['lignes']), f['total']['cumul'], 'par unité')
    attend({x['structureId'] for x in fiche_recettes('CSAFC', 3)['lignes']}, {structure('RANCH_NDOKAYO')}, 'périmètre'); exporter('CSB', '/budget/recettes/fiche/export', annee=2027, mois=3)


@cas('TST-BUD-402-02', 'Rapprochement de mars : budget, trésorerie et comptabilité pour les recettes et les dépenses, chaque écart avec sa pièce', 'H-15')
def _():
    globals()['X1'] = depense('VEAUX', 1_000_000, 'CT-402', liquide=800_000, jour='2027-03-10'); reussi(encaisser('TRESORERIE', 90_000, None, libre='Divers', ref='Q-DIVERS')); r = rapprochement(3)
    mars = int(un("select coalesce(sum(montant),0) from budget_encaissement where etat<>'ANNULE' and date_encaissement between '2027-03-01' and '2027-03-31'")); attend(r['recettes']['tresorerie'], mars, 'recettes en trésorerie'); attend(r['recettes']['budget'], mars - 90_000, 'recettes au budget'); attend((r['depenses']['budget'], r['depenses']['tresorerie']), (800_000, 0), 'dépenses')
    p = [(e['type'], e['piece']) for e in r['recettes']['ecarts'] + r['depenses']['ecarts']]; vrai(('ENCAISSEMENT_A_IMPUTER', 'Q-DIVERS') in p, str(p[:9])); vrai([x for x in p if x[0].startswith('LIQUIDATION')], f'liquidation non payée absente : {p[:9]}')
    exporter('CSB', '/budget/recettes/rapprochement/export', ['Q-DIVERS'], annee=2027, mois=3); refus(c('DUO').get('/budget/recettes/rapprochement', annee=2027, mois=3), 403); refus(c('CSB').get('/budget/recettes/rapprochement', annee=2027, mois=13), 400)


# ─── US-BUD-403 — les écarts ─────────────────────────────────────────────────
@cas('TST-BUD-403-01', 'Le CSAFC voit les écarts de mars de son unité : dépassements, et lignes sous le seuil au prorata du mois', 'H-21')
def _():
    reussi(paie('CSB', 3, [('R_PAIE', 61_000_000)])); reussi(c('DG').post('/budget/paie/2027/3/signer')); depense('VACCINS', 2_000_000, 'CT-403', jour='2027-03-10'); horloge('2027-04-02')
    e = ecarts('CSAFC', 3); attend(e['seuilEconomie'], 50); d = {x['ligneId']: x for x in e['ecarts']}; attend({x['structureId'] for x in e['ecarts']}, {structure('RANCH_NDOKAYO')}, 'périmètre'); p = d[ligne('R_PAIE')]; attend((p['nature'], p['montant']), ('DEPASSEMENT', 1_000_000)); vrai(ligne('VACCINS') not in d, 'vaccins : 2 000 000 engagés pour 2 500 000 attendus, au-dessus du seuil')
    m = d[ligne('R_MATERIEL')]; attend((m['nature'], m['attendu'], m['consomme'], m['montant']), ('ECONOMIE', 1_000_000, 0, 1_000_000)); attend(d[ligne('VEAUX')]['nature'] if ligne('VEAUX') in d else None, None, 'veaux : 1 000 000 pour 1 625 000 attendus'); vrai(ligne('R_BOVINS') not in d, 'recette parmi les écarts')


def paie(role, mois, montants, ref=None): return c(role).envoyer(f'/budget/paie/2027/{mois}', {'paie': {'reference': ref or f'ETATS-{mois}', 'lignes': imput(*montants)}}, [('document', 'etats.pdf', pdf())])


@cas('TST-BUD-403-02', "Il saisit une cause et joint ses justificatifs ; la pièce se relit, et une autre unité ne la voit pas")
def _():
    r = reussi(expliquer('CSAFC', 3, 'R_PAIE', 'Recrutements de mars', ('etat.pdf', 'decision.pdf'))); attend((r['cause'], len(r['pieces'])), ('Recrutements de mars', 2)); u = f"/budget/ecarts/pieces/{r['pieces'][0]['id']}"; vrai(reussi(c('CSAFC').get(u)).brut[:4] == b'%PDF', 'pièce illisible'); refus(c('CSAFC2').get(u), 403)


@cas('TST-BUD-403-03', "Cause vide, ligne sans écart, autre unité, DUO ou lecteur : refus")
def _():
    refus(expliquer('CSAFC', 3, 'R_MATERIEL', ''), 400); refus(expliquer('CSAFC', 3, 'VACCINS'), 409, code='SANS_ECART'); refus(expliquer('CSAFC2', 3, 'R_MATERIEL'), 403); refus(expliquer('LECTEUR', 3, 'R_MATERIEL'), 403)


# ─── US-BUD-404 et 405 — les rapports mensuels ───────────────────────────────
@cas('TST-BUD-404-01', "Le 1er avril, le rapport de mars de chaque unité et celui de la SODEPA sont générés, une seule fois", 'H-21')
def _():
    n = len(psql("select distinct l.structure_id from budget_ligne l join budget_exercice x on x.id=l.exercice_id where x.annee=2027")); tache('GenerationRapports.genererLaPeriodeEcoulee'); f = lambda t: len(rapports(type=t, annee=2027, periode=3 if t != 'TRIMESTRIEL' else 1)); attend((f('MENSUEL_UNITE'), f('MENSUEL_SODEPA'), f('TRIMESTRIEL')), (n, 1, 1)); tache('GenerationRapports.genererLaPeriodeEcoulee'); attend((f('MENSUEL_UNITE'), f('MENSUEL_SODEPA'), f('TRIMESTRIEL')), (n, 1, 1), 'seconde exécution')
    for role in ('DUO', 'CSAFC', 'CSB'): vrai([m for m in messages(role) if 'apport' in m and 'mars 2027' in m], f'{role} non prévenu')


@cas('TST-BUD-404-02', "Le rapport du ranch : lignes, écarts avec leurs causes, engagements et exécution en valeur et en nombre")
def _():
    r = rapport('MENSUEL_UNITE', 3, 'RANCH_NDOKAYO', 'DUO'); k = r['contenu']; q = f"from budget_ligne l join budget_ligne_situation s on s.ligne_id=l.id join budget_nature n on n.id=l.nature_id where l.structure_id='{structure('RANCH_NDOKAYO')}' and n.sens='DEPENSE' and l.exercice_id='{exercice(2027)}'"
    attend(tuple(k['depenses'][x] for x in ('credit', 'engage', 'liquide', 'paye')), tuple(int(x) for x in psql(f'select sum(credit_ouvert),sum(engage),sum(liquide),sum(paye) {q}')[0]), 'exécution'); attend((k['nombres']['engagements'], k['nombres']['liquidations']), (3, 2), 'nombres'); attend(r['rapport']['echeance'], '2027-04-05')
    e = {x['ligneId']: x for x in k['ecarts']}; attend(e[ligne('R_PAIE')]['cause'], 'Recrutements de mars'); attend(k['ecartsSansExplication'], len([x for x in k['ecarts'] if not x['cause']])); attend(k['recettes']['cumul'], realise('R_BOVINS'), 'recettes')


@cas('TST-BUD-404-03', "Écart sans explication : « explication non fournie » dans le rapport exporté, en PDF et en Excel", 'H-21')
def _(): i = rapport('MENSUEL_UNITE', 3, 'RANCH_NDOKAYO')['rapport']['id']; t = exporter('DUO', f'/budget/rapports/{i}/export'); vrai('xplication non fournie' in t, 'mention absente'); vrai('Recrutements de mars' in t, 'cause absente'); refus(c('DUO2').get(f'/budget/rapports/{i}'), 403)


@cas('TST-BUD-404-04', "Le 4 avril, un rappel part au CSAFC dont des écarts restent sans explication ; un seul rappel")
def _():
    horloge('2027-04-04'); f = lambda: len([m for m in messages('CSAFC') if 'à remettre' in m and 'explication' in m]); a = f(); tache('GenerationRapports.rappeler'); attend(f(), a + 1); tache('GenerationRapports.rappeler'); attend(f(), a + 1, 'second rappel')


@cas('TST-BUD-405-01', "Le rapport consolidé additionne les unités et la Direction Générale, avec les réallocations et les alertes du mois ; il signale l'unité qui n'a pas expliqué", 'H-21')
def _():
    k = rapport('MENSUEL_SODEPA', 3)['contenu']; attend(k['depenses']['credit'], sum(x['depenses']['credit'] for x in k['structures'])); attend(k['depenses']['engage'], sum(x['depenses']['engage'] for x in k['structures'])); attend(len(k['structures']), len(rapports(type='MENSUEL_UNITE', annee=2027, periode=3))); vrai([x for x in k['structures'] if x['ecartsSansExplication']], 'aucune unité signalée'); attend(len(k['alertes']), int(un(f"select count(*) from budget_alerte a join budget_ligne l on l.id=a.ligne_id where l.exercice_id='{exercice(2027)}' and a.signalee_le < '2027-04-01'")), 'alertes'); vrai(k['alertes'], 'aucune alerte de consommation alors que la paie dépasse son crédit')
    vrai(isinstance(k['reallocations'], list), 'réallocations'); attend(rapport('MENSUEL_SODEPA', 3)['rapport']['echeance'], '2027-04-10'); refus(c('DUO').get(f"/budget/rapports/{rapport('MENSUEL_SODEPA', 3)['rapport']['id']}"), 403)


@cas('TST-BUD-405-02', "Remis, le rapport est figé : une opération enregistrée ensuite sur mars ne le change plus, ses explications non plus")
def _():
    r = rapport('MENSUEL_UNITE', 3, 'RANCH_NDOKAYO', 'DUO'); reussi(c('DUO').post(f"/budget/rapports/{r['rapport']['id']}/remettre")); refus(c('DUO').post(f"/budget/rapports/{r['rapport']['id']}/remettre"), 409, code='RAPPORT_REMIS'); a = rapport('MENSUEL_UNITE', 3, 'RANCH_NDOKAYO')['contenu']; reussi(encaisser('TRESORERIE', 123_000, date='2027-03-30')); attend(rapport('MENSUEL_UNITE', 3, 'RANCH_NDOKAYO')['contenu'], a, 'rapport remis'); refus(expliquer('CSAFC', 3, 'R_MATERIEL'), 409, code='RAPPORT_REMIS')
    vrai([m for m in messages('DG') if 'apport budgétaire remis' in m], 'DG non prévenu')


@cas('TST-BUD-405-03', "Rapport d'un mois en cours, d'un mois ou d'un type inconnu, ou de la SODEPA par une unité : refus ; généré à la demande une fois le mois fini")
def _():
    g = lambda role, t, p, a=2027: c(role).post('/budget/rapports/generer', {'type': t, 'annee': a, 'periode': p}); refus(g('CSB', 'MENSUEL_SODEPA', 4), 409, code='PERIODE_EN_COURS'); refus(g('CSB', 'MENSUEL_SODEPA', 13), 400); refus(g('CSB', 'TRIMESTRIEL', 5), 400); refus(g('DUO', 'MENSUEL_SODEPA', 2), 403); refus(g('LECTEUR', 'MENSUEL_UNITE', 2), 403); refus(g('CSB', 'MENSUEL_UNITE', 2, 2030), 404); attend(reussi(g('DUO', 'MENSUEL_UNITE', 2))['crees'], 1); attend(reussi(g('DUO', 'MENSUEL_UNITE', 2))['crees'], 0)


# ─── US-BUD-406 — le rapport trimestriel ─────────────────────────────────────
def indicateur(role, valeur, trimestre=1, libelle='Part du cheptel vacciné', element_=None): return c(role).post('/budget/indicateurs/valeurs', {'annee': 2027, 'trimestre': trimestre, 'elementId': element_ or element('P01.A01.01'), 'indicateur': libelle, 'valeur': valeur})


@cas('TST-BUD-406-01', 'Indicateur non saisi : « non renseigné » dans le rapport du 1er trimestre')
def _(): vrai('on renseigné' in exporter('CSB', f"/budget/rapports/{rapport('TRIMESTRIEL', 1)['rapport']['id']}/export"), 'mention absente')


@cas('TST-BUD-406-02', "Le chef de programme saisit 41 % pour une cible de 95 % : le rapport croise le taux d'exécution et le taux d'atteinte")
def _():
    r = reussi(indicateur('PROGRAMME', 41)); attend(r['tauxAtteinte'], 43.16); e = [x for x in rapport('TRIMESTRIEL', 1)['contenu']['elements'] if x['code'] == 'P01.A01.01'][0]; attend(e['indicateurs'][0]['valeur'], 41); attend(e['indicateurs'][0]['tauxAtteinte'], 43.16); d = e['depenses']; attend(d['engage'], situation('VACCINS')[2] + situation('VEAUX')[2]); attend(d['tauxExecution'], round(d['liquide'] / d['credit'] * 100, 2))


@cas('TST-BUD-406-03', "Un autre chef de programme, un trimestre à venir, un indicateur inconnu, une valeur négative ou absente : refus")
def _(): refus(indicateur('PROGRAMME2', 50), 403); refus(indicateur('PROGRAMME', 50, 3), 409, code='TRIMESTRE_A_VENIR'); refus(indicateur('PROGRAMME', 50, libelle='Autre'), 404); refus(indicateur('PROGRAMME', -1), 400); refus(indicateur('PROGRAMME', None), 400); refus(indicateur('PROGRAMME', 50, 5), 400); refus(indicateur('LECTEUR', 50), 403)


@cas('TST-BUD-406-04', 'Les montants restent justes : chaque compteur se retrouve dans le journal')
def _(): controler_les_montants()


# ─── US-BUD-407 — la clôture ─────────────────────────────────────────────────
CLO = '/budget/exercices/2026/cloture'
def cloture(role='CSB'): return reussi(c(role).get(CLO)).json
def restes(role='CSB', **page): return reussi(c(role).get(CLO + '/restes', **page)).contenu


def restes_de_2026():
    """Au 15 décembre 2026 : une mise de côté, un bon liquidé en partie, un bon liquidé non payé, un bon soldé."""
    global V0, BP, BL
    V0 = vise('AGENT', 'DA-26', imput(('VACCINS', 600_000), annee=2026))['id']; BP = depense('VEAUX', 2_300_000, 'CT-26-1', liquide=1_500_000, paye=1_500_000, annee=2026, jour='2026-12-15')
    BL = depense('R_ENTRETIEN', 400_000, 'CT-26-2', liquide=400_000, annee=2026, jour='2026-12-15'); depense('R_MATERIEL', 250_000, 'CT-26-3', liquide=250_000, paye=250_000, annee=2026, jour='2026-12-15')


depart('executoire', '2026-12-15', restes_de_2026)


@cas('TST-BUD-407-01', "État des restes : mises de côté, engagements non liquidés et liquidations non payées, avec leurs montants", 'H-28')
def _():
    e = cloture(); r = {(x['nature'], x['objetId']): x['montant'] for x in restes()}; attend(r, {('MISE_DE_COTE', V0): 600_000, ('ENGAGEMENT', BP[0]): 800_000, ('PAIEMENT', BL[0]): 400_000}); attend((e['restes'], e['nonTraites'], e['montantNonTraite']), (3, 3, 1_800_000)); attend(sorted(x['objetId'] for p in range(3) for x in restes(page=p, size=1)), sorted((V0, BP[0], BL[0])), 'page par page'); refus(c('CSB').get(CLO + '/restes', size=101), 400); exporter('CSB', CLO + '/export', [BP[1], BL[1]]); refus(c('DUO').get(CLO), 403); refus(c('DUO').get(CLO + '/restes'), 403)


@cas('TST-BUD-407-02', "Avant le 31 décembre : clôture refusée ; au 31, refusée tant que des restes ne sont pas traités, et ils sont listés")
def _():
    refus(c('CSB').post(CLO + '/demander'), 409, code='CLOTURE_PREMATUREE'); horloge('2027-01-05'); refus(c('CSB').post(CLO + '/demander'), 409, [BP[1], BL[1]], code='RESTES_NON_TRAITES'); refus(c('DG').post(CLO + '/valider'), 409, code='CLOTURE_NON_DEMANDEE')
    for role in ('DG', 'DAF', 'AGENT', 'DUO'): refus(c(role).post(CLO + '/demander'), 403)


# ─── US-BUD-408 — les reports ────────────────────────────────────────────────
def proposer(role='CSB', *restes): return c(role).post(CLO + '/reports', {'restes': [{'engagementId': i, 'nature': n} for i, n in restes]})
def trancher(role, ids, accepter=True, motif=None): return c(role).post(CLO + '/reports/decider', {'reportIds': ids, 'accepter': accepter, 'motif': motif})


@cas('TST-BUD-408-01', "Le SB propose le report des 800 000 restants ; le DG peut le refuser avec un motif, et il se propose à nouveau", 'H-28')
def _():
    refus(proposer('AGENT', (BP[0], 'ENGAGEMENT')), 403); r = reussi(proposer('CSB', (BP[0], 'ENGAGEMENT'))).json[0]; attend((r['montant'], r['etat'], r['ligneADesigner']), (800_000, 'PROPOSE', False)); refus(proposer('CSB', (BP[0], 'ENGAGEMENT')), 409, code='REPORT_DEJA_PROPOSE')
    refus(trancher('CSB', [r['id']]), 403); refus(trancher('DG', [r['id']], False), 400); reussi(trancher('DG', [r['id']], False, 'Précisez le besoin')); attend(situation('VEAUX', 2026)[2], 2_300_000); globals()['R1'] = reussi(proposer('CSB', (BP[0], 'ENGAGEMENT'))).json[0]['id']


@cas('TST-BUD-408-02', "Report décidé : 800 000 désengagés en 2026 et engagés en 2027 sur la ligne correspondante, avec la référence du bon d'origine", 'H-28')
def _():
    a = situation('VEAUX')[2]; r = reussi(trancher('DG', [R1])).json[0]; attend(r['etat'], 'DECIDE'); attend(situation('VEAUX', 2026)[2:5], (1_500_000,) * 3); attend(situation('VEAUX')[2], a + 800_000); f = json.dumps(fiche('CSB', r['engagementReporteId']).json, ensure_ascii=False); vrai(BP[1] in f, 'référence du bon d’origine absente'); refus(trancher('DG', [R1]), 409, code='REPORT_DEJA_DECIDE'); controler_les_montants()


@cas('TST-BUD-408-03', "Ligne absente l'année suivante : report bloqué jusqu'à la désignation d'une ligne de la même unité", 'H-28')
def _():
    horloge('2026-12-20'); i, n = depense('R_MISSION', 500_000, 'CT-26-4', annee=2026, jour='2026-12-20'); horloge('2027-01-05'); l27 = ligne('R_MISSION'); libre = un(f"select id from budget_nature where sens='DEPENSE' and id not in (select nature_id from budget_ligne where exercice_id='{exercice(2027)}' and structure_id='{structure('RANCH_NDOKAYO')}') limit 1"); avant = nature('MISSION'); psql(f"update budget_ligne set nature_id='{libre}' where id='{l27}'")
    try:
        r = reussi(proposer('CSB', (i, 'ENGAGEMENT'))).json[0]; attend(r['ligneADesigner'], True); refus(trancher('DG', [r['id']]), 409, code='LIGNE_A_DESIGNER'); d = lambda cible: c('CSB').post(f"{CLO}/reports/{r['id']}/ligne", {'ligneSourceId': ligne('R_MISSION', 2026), 'ligneCibleId': cible})
        for x in (ligne('D_MISSION'), ligne('R_BOVINS'), ligne('R_MATERIEL', 2026)): refus(d(x), 400, code='LIGNE_DE_REPORT_INVALIDE')
        a = situation('R_MATERIEL')[2]; reussi(d(ligne('R_MATERIEL'))); reussi(trancher('DG', [r['id']])); attend(situation('R_MATERIEL')[2], a + 500_000)
    finally: psql(f"update budget_ligne set nature_id='{avant}' where id='{l27}'")


@cas('TST-BUD-408-04', "Liquidation non payée : la dette est reportée sans toucher les crédits de 2027 ; elle se paie encore après la clôture", 'H-28')
def _(): a = situation('R_ENTRETIEN'); r = reussi(proposer('CSB', (BL[0], 'PAIEMENT'))).json[0]; reussi(trancher('DG', [r['id']])); attend(situation('R_ENTRETIEN'), a, 'ligne 2027'); attend([x['traite'] for x in restes() if x['objetId'] == BL[0]], [True])


@cas('TST-BUD-407-03', "Restes traités : le SB demande, le DG peut refuser avec un motif, puis valide ; personne d'autre ne clôt", 'H-28')
def _():
    reussi(c('CSB').post(f'/budget/visas/{V0}/liberer', {'motif': 'Clôture 2026'})); attend(cloture()['nonTraites'], 0); reussi(c('CSB').post(CLO + '/demander')); refus(c('CSB').post(CLO + '/demander'), 409, code='CLOTURE_DEJA_DEMANDEE'); vrai([m for m in messages('DG') if 'lôture' in m], 'DG non prévenu')
    for role in ('CSB', 'DAF', 'SDFBM'): refus(c(role).post(CLO + '/valider'), 403)
    refus(c('DG').post(CLO + '/refuser', {'motif': ''}), 400); reussi(c('DG').post(CLO + '/refuser', {'motif': 'Attendre la banque'})); reussi(c('CSB').post(CLO + '/demander')); globals()['CREDITS'] = cloture()['creditsNonConsommes']; attend(reussi(c('DG').post(CLO + '/valider'))['etat'], 'CLOS')


@cas('TST-BUD-407-04', "Clos, l'exercice n'accepte plus aucune opération : visa, bon, paie, réallocation, recette, ligne ; seule la dette reportée se paie")
def _():
    I = imput(('VACCINS', 200_000), annee=2026); vrai(visa('CSAFC', 'ACQUISITION', 'DA-CLOS', I).statut in (400, 409), 'visa'); vrai(engager('CSAFC', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-CLOS', 'objet': 'x', 'beneficiaire': 'y', 'imputations': I}).statut in (400, 409), 'bon'); vrai(c('CSB').envoyer('/budget/paie/2026/12', {'paie': {'reference': 'E', 'lignes': imput(('D_PAIE', 1000), annee=2026)}}, [('document', 'e.pdf', pdf())]).statut in (400, 409), 'paie')
    attend(reussi(encaisser('TRESORERIE', 40_000, date='2026-12-30'))['etat'], 'A_IMPUTER'); refus(c('CSB').post(CLO + '/demander'), 409, code='EXERCICE_CLOS'); a = situation('R_ENTRETIEN', 2026); reussi(payer('TRESORERIE', BL[1], 400_000, 'VIR-DETTE', date='2027-01-05')); attend(situation('R_ENTRETIEN', 2026)[4], a[4] + 400_000)


@cas('TST-BUD-408-05', "Les crédits non engagés de 2026 sont annulés et n'alimentent pas 2027", 'H-28')
def _():
    e = cloture(); attend(e['creditsNonConsommes'], CREDITS); attend(CREDITS, int(un(f"select sum(s.credit_ouvert-s.engage) from budget_ligne_situation s join budget_ligne l on l.id=s.ligne_id join budget_nature n on n.id=l.nature_id where l.exercice_id='{exercice(2026)}' and n.sens='DEPENSE'")), 'crédits non consommés')
    attend(un(f"select count(*) from budget_ligne_situation s join budget_ligne l on l.id=s.ligne_id where l.exercice_id='{exercice(2027)}' and s.credit_ouvert<>l.credit_initial"), '0', 'crédits 2027 modifiés'); controler_les_montants()


if __name__ == '__main__': jouer('F', 'Recettes, rapports, clôture et reports')
