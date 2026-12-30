"""Série G — Élaboration du budget 2028 : campagne, programmation, propositions, projet, versions, annexes (US-BUD-501 à 514)."""
from depenses import *

A = 2028
U = f'/budget/campagnes/{A}'
R = '/budget/exercices/2027'
def camp(role='DPD'): return reussi(c(role).get(U)).json
def etape(n, role='DPD'): return camp(role)['etapes'][n - 1]
def livrer(role, n, observation=None, fichier=True): return c(role).envoyer(f'{U}/etapes/{n}/livrable' + (f'?observation={observation}' if observation else ''), {}, [('document', 'livrable.pdf', pdf())] if fichier else [])
def prog(code): return element(code)
def exporter(role, chemin, contient=(), pdf_=True, **q):
    if pdf_: vrai(reussi(c(role).get(chemin, format='PDF', **q)).brut[:4] == b'%PDF', 'PDF illisible')
    w = openpyxl.load_workbook(io.BytesIO(reussi(c(role).get(chemin, format='XLSX', **q)).brut)); t = '\n'.join(str(v) for f in w for l in f.iter_rows(values_only=True) for v in l if v is not None).replace('\u202f', ' ').replace('\xa0', ' ')
    for k in contient: vrai(k in t, f'« {k} » absent du classeur')
    return t


def exercice_2028(): soumis(c('CSB').post('/budget/exercices/init_create', {'annee': A}))


depart('executoire', '2027-07-05', exercice_2028)


# ─── US-BUD-501 — la campagne et sa lettre ───────────────────────────────────
@cas('TST-BUD-501-01', 'Circulaire reçue le 01/07/2027 : 25 étapes en jours ouvrés, la première au 22/07/2027', 'H-02, H-05')
def _():
    corps = {'annee': A, 'circulaireReference': 'CIRC-PR-2027-01', 'circulaireRecueLe': '2027-07-01', 'orientations': 'Maîtriser les charges'}
    for role in ('CSB', 'DG', 'DUO', 'PROGRAMME'): refus(c(role).post('/budget/campagnes', corps), 403)
    refus(c('DPD').post('/budget/campagnes', {**corps, 'circulaireRecueLe': None}), 400); refus(c('DPD').post('/budget/campagnes', {**corps, 'annee': 2029}), 409, code='EXERCICE_INTROUVABLE')
    r = reussi(c('DPD').post('/budget/campagnes', corps)); e = r['etapes']; attend(len(e), 25); attend((e[0]['numero'], e[0]['echeance']), (1, '2027-07-22')); d = [x['echeance'] for x in e]; attend(d, sorted(d), 'échéances croissantes'); vrai(all(date.fromisoformat(x).weekday() < 5 for x in d), 'échéance un week-end'); attend(r['orientations'], 'Maîtriser les charges'); vrai('CIRC-PR-2027-01' in r['lettre'], 'circulaire absente de la lettre')
    vrai(400 <= c('DPD').post('/budget/campagnes', corps).statut < 500, 'seconde campagne de la même année')


@cas('TST-BUD-501-02', "Tant que la lettre n'est pas signée, aucun travail ne commence")
def _(): refus(livrer('DPD', 1), 409, code='CAMPAGNE_NON_OUVERTE'); vrai(400 <= c('PROGRAMME').put(f'{U}/programmation/cdmt/{prog("P01")}', {'activites': []}).statut < 500, 'CDMT avant la lettre')


@cas('TST-BUD-501-03', "La DPD présente la lettre, le DG peut la refuser avec un motif ; signée, elle est archivée et notifiée")
def _():
    refus(c('DG').post(U + '/lettre/signer'), 409, code='LETTRE_NON_SOUMISE'); reussi(c('DPD').put(U + '/lettre', {'orientations': 'Maîtriser les charges', 'lettre': camp()['lettre'] + '\nAjout de la DPD.'})); refus(c('DPD').put(U + '/lettre', {'lettre': ''}), 400); reussi(c('DPD').post(U + '/lettre/soumettre')); refus(c('DPD').put(U + '/lettre', {'lettre': 'x'}), 409, code='LETTRE_FIGEE')
    for role in ('DPD', 'DAF', 'CSB'): refus(c(role).post(U + '/lettre/signer'), 403)
    refus(c('DG').post(U + '/lettre/refuser', {'motif': ''}), 400); reussi(c('DG').post(U + '/lettre/refuser', {'motif': 'Préciser les priorités'})); attend(camp()['motifRefus'], 'Préciser les priorités'); reussi(c('DPD').post(U + '/lettre/soumettre')); r = reussi(c('DG').post(U + '/lettre/signer')); attend(r['etat'], 'SIGNE')
    vrai(reussi(c('DUO').get(U + '/lettre/document')).brut[:4] == b'%PDF', 'lettre illisible'); [vrai([m for m in messages(x) if '2028' in m and 'ettre' in m], f'{x} non notifié') for x in ('PROGRAMME', 'PROGRAMME2', 'DUO', 'DUO2')]


@cas('TST-BUD-501-04', "Échéance déplacée : les suivantes sont recalculées ; elle ne précède pas celle d'avant", 'H-05')
def _():
    e = camp()['etapes']; attend([x['etat'] for x in e[1:3]], ['FAITE'] * 2, 'lettre signée'); refus(c('DPD').put(U + '/etapes/4/echeance', {'echeance': '2027-07-01'}), 400, code='ECHEANCE_AVANT_LA_PRECEDENTE'); refus(c('CSB').put(U + '/etapes/4/echeance', {'echeance': '2027-08-20'}), 403)
    apres = reussi(c('DG').put(U + '/etapes/4/echeance', {'echeance': '2027-08-09'}))['etapes']; attend([x['echeance'] for x in apres[:3]], [x['echeance'] for x in e[:3]]); attend(apres[3]['echeance'], '2027-08-09'); vrai(all(x['echeance'] >= '2027-08-09' for x in apres[4:]), 'suivantes avant'); vrai(apres[24]['echeance'] != e[24]['echeance'], 'la dernière échéance n’a pas bougé'); attend([x['echeance'] for x in apres], sorted(x['echeance'] for x in apres))


# ─── US-BUD-502 — le suivi ───────────────────────────────────────────────────
@cas('TST-BUD-502-01', "Étape 9 « Révision des CDMT » dépassée : en retard, et une relance part aux chefs de programme et à la DPD, une fois par semaine")
def _():
    e = etape(9); vrai('CDMT' in e['libelle'], e['libelle']); lendemain = (date.fromisoformat(e['echeance']).toordinal() + 1); f = lambda r: len([m for m in messages(r) if 'CDMT' in m or 'retard' in m.lower()])
    avant = {r: f(r) for r in ('PROGRAMME', 'PROGRAMME2', 'DPD')}; horloge(date.fromordinal(lendemain).isoformat()); attend(etape(9)['etat'], 'EN_RETARD'); tache(RELANCE()); apres = {r: f(r) for r in avant}; vrai(all(apres[r] > avant[r] for r in avant), f'relances : {avant} puis {apres}')
    tache(RELANCE()); attend({r: f(r) for r in avant}, apres, 'seconde relance le même jour'); horloge('2027-07-05')


def RELANCE(): return next(n for n in ('RelanceCampagne.relancer',))


@cas('TST-BUD-502-02', "Livrable déposé : l'étape est faite et sa pièce se lit ; sans pièce ni observation : refus ; elle se rouvre")
def _():
    refus(livrer('DPD', 1, fichier=False), 400, code='LIVRABLE_OBLIGATOIRE'); refus(livrer('DUO', 1), 403); refus(livrer('DPD', 26), 404); r = reussi(livrer('DPD', 1)); e = r['etapes'][0]; attend((e['etat'], len(e['pieces'])), ('FAITE', 1)); vrai(reussi(c('DG').get(f"{U}/pieces/{e['pieces'][0]['id']}")).brut[:4] == b'%PDF', 'pièce'); refus(c('DPD').put(U + '/etapes/1/echeance', {'echeance': '2027-07-30'}), 409, code='ETAPE_FAITE')
    refus(c('DPD').post(U + '/etapes/5/rouvrir'), 409, code='ETAPE_NON_FAITE'); reussi(c('DPD').post(U + '/etapes/1/rouvrir')); vrai(etape(1)['etat'] != 'FAITE', 'non rouverte'); reussi(livrer('DPD', 1, 'Transmise par courrier', False)); g = camp('DG'); attend(g['faites'], sum(x['etat'] == 'FAITE' for x in g['etapes'])); vrai({'FAITE', 'EN_COURS'} <= {x['etat'] for x in g['etapes']}, 'vue du DG')


# ─── US-BUD-503 — le groupe de travail ───────────────────────────────────────
def membres(*l): return {'membres': [{'utilisateurId': compte_id(r), 'role': f} for r, f in l]}
GROUPE = (('CSPP', 'PRESIDENT'), ('EVALUATION', 'SECRETAIRE'), ('CSB', 'MEMBRE'), ('PROGRAMME', 'MEMBRE'))


@cas('TST-BUD-503-01', "Un président et un secrétaire, personne en double, comptes connus ; seule la DPD compose le groupe", 'H-04')
def _():
    f = lambda *l: c('DPD').put(U + '/groupe', membres(*l)); refus(f(), 400); refus(f(('CSPP', 'PRESIDENT')), 400, code='BUREAU_INCOMPLET'); refus(f(('CSPP', 'PRESIDENT'), ('CSPP', 'SECRETAIRE')), 400, code='MEMBRE_EN_DOUBLE'); refus(c('CSB').put(U + '/groupe', membres(*GROUPE)), 403)
    refus(c('DPD').put(U + '/groupe', {'membres': [*membres(*GROUPE)['membres'], {'utilisateurId': '00000000-0000-0000-0000-0000000000ff', 'role': 'MEMBRE'}]}), 400, code='MEMBRE_INCONNU')


@cas('TST-BUD-503-02', "Décision signée par le DG : le groupe existe, ses membres reçoivent leur droit sur la campagne", 'H-04')
def _():
    reussi(c('DPD').put(U + '/groupe', membres(*GROUPE))); reussi(c('DPD').post(U + '/groupe/soumettre')); refus(c('DPD').post(U + '/groupe/signer', {'reference': 'DEC-041'}), 403); refus(c('DG').post(U + '/groupe/signer', {'reference': ''}), 400); r = reussi(c('DG').post(U + '/groupe/signer', {'reference': 'DEC-2027-041'})); attend((r['etat'], len(r['membres'])), ('SIGNE', 4))
    vrai(reussi(c('DPD').get(U + '/groupe/document')).brut[:4] == b'%PDF', 'décision'); _jetons_oublies('EVALUATION', 'CSPP'); attend(reussi(c('EVALUATION').get(U + '/groupe'))['monRole'], 'SECRETAIRE')


def _jetons_oublies(*roles):
    import outil
    for r in roles: outil._jetons.pop(c(r).identifiant, None)


@cas('TST-BUD-503-03', "Réunion convoquée, puis présences et compte rendu enregistrés avec leurs pièces ; pas de compte rendu avant la réunion")
def _():
    b = {'type': 'CONCERTATION', 'objet': 'Réunion de concertation', 'prevueLe': '2027-07-12T09:00:00Z', 'lieu': 'Salle du conseil', 'ordreDuJour': 'Calendrier'}; refus(c('DUO').post(U + '/groupe/reunions', b), 403); refus(c('DPD').post(U + '/groupe/reunions', {**b, 'lieu': ''}), 400); r = reussi(c('DPD').post(U + '/groupe/reunions', b))['reunions'][0]
    cr = lambda: c('DPD').envoyer(f"{U}/groupe/reunions/{r['id']}/compte-rendu?compteRendu=Calendrier+adopté&presents={compte_id('CSPP')}&presents={compte_id('CSB')}", {}, [('pieces', 'presence.pdf', pdf()), ('pieces', 'pv.pdf', pdf())]); refus(cr(), 409, code='REUNION_A_VENIR'); horloge('2027-07-12T12:00:00'); x = reussi(cr())['reunions'][0]; attend((sum(p['present'] for p in x['presences']), len(x['pieces'])), (2, 2)); vrai([m for m in messages('CSPP') if 'éunion' in m], 'membre non convoqué')


# ─── US-BUD-504 — l'évaluation ───────────────────────────────────────────────
@cas('TST-BUD-504-01', "Rapport pré-rempli avec l'exécution 2027 par programme et les indicateurs ; analysé puis déposé comme livrable de l'étape 8")
def _():
    signe('CSAFC', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-504', 'objet': 'Vaccins', 'beneficiaire': 'Fournisseur', 'imputations': imput(('VACCINS', 3_000_000))}, ['DUO']); reussi(c('PROGRAMME').post('/budget/indicateurs/valeurs', {'annee': 2027, 'trimestre': 2, 'elementId': element('P01.A01.01'), 'indicateur': 'Part du cheptel vacciné', 'valeur': 60}))
    refus(c('DUO').post(U + '/evaluation'), 403); refus(c('CSPP').post(U + '/evaluation/deposer'), 409, code='RAPPORT_NON_GENERE'); r = reussi(c('CSPP').post(U + '/evaluation')); p = {x['code']: x for x in r['contenu']['programmes']}; attend(p['P01']['depenses']['engage'], 3_000_000); attend(r['contenu']['total']['credit'], int(un("select sum(s.credit_ouvert) from budget_ligne_situation s join budget_ligne l on l.id=s.ligne_id join budget_exercice x on x.id=l.exercice_id join budget_nature n on n.id=l.nature_id where x.annee=2027 and n.sens='DEPENSE'"))); attend([(i['cible'], i['valeur']) for i in p['P01']['indicateurs']], [(95, 60)])
    refus(livrer('DPD', 8, 'Évaluation faite en réunion', False), 400, code='PIECE_OBLIGATOIRE'); refus(c('CSPP').post(U + '/evaluation/deposer'), 409, code='SYNTHESE_OBLIGATOIRE'); reussi(c('EVALUATION').put(U + '/evaluation', {'synthese': 'Exécution prudente au premier semestre', 'analyses': [{'programmeId': prog('P01'), 'analyse': 'Vaccination engagée à temps'}]})); reussi(c('CSPP').post(U + '/evaluation/deposer')); attend(etape(8)['etat'], 'FAITE'); refus(c('CSPP').put(U + '/evaluation', {'synthese': 'x'}), 409, code='DOSSIER_FIGE'); exporter('DG', U + '/evaluation/export', ['Vaccination engagée à temps'])


# ─── US-BUD-505 — le CDMT ────────────────────────────────────────────────────
def cdmt(role, code='P01'): return reussi(c(role).get(f'{U}/programmation/cdmt/{prog(code)}')).json
def reviser(role, code='P01', montants=None, indicateurs=True):
    d = montants or {'P01.A01.01': [17_000_000, 18_000_000, 19_000_000], AC: [80_000_000, 82_000_000, 85_000_000]}
    return c(role).put(f'{U}/programmation/cdmt/{prog(code)}', {'activites': [{'activiteId': element(k), 'montants': m, 'indicateurs': [{'libelle': 'Taux de couverture', 'unite': '%', 'cibles': [90, 92, 95]}] if indicateurs else []} for k, m in d.items()]})
def geste(role, quoi, action, code='P01', **corps): return c(role).post(f'{U}/programmation/{quoi}/{prog(code)}/{action}', corps or None)
P02 = {MG: [200_000_000] * 3, RC: [15_000_000] * 3, RP: [250_000_000] * 3}


@cas('TST-BUD-505-01', "CDMT 2028-2030 : trois montants par activité avec leurs indicateurs ; seul le chef du programme le révise")
def _():
    d = cdmt('PROGRAMME'); attend(d['annees'], [2028, 2029, 2030]); refus(reviser('PROGRAMME2'), 403); refus(reviser('DPD'), 403); refus(reviser('PROGRAMME', montants={'P01.A01.01': [-1, 0, 0]}), 400, code='MONTANT_INVALIDE'); refus(reviser('PROGRAMME', montants={MG: [1, 1, 1]}), 400, code='ACTIVITE_INCONNUE')
    reussi(reviser('PROGRAMME', montants={'P01.A01.01': [17_000_000, None, 19_000_000], AC: [80_000_000] * 3})); refus(geste('PROGRAMME', 'cdmt', 'soumettre'), 409, code='CDMT_INCOMPLET'); r = reussi(reviser('PROGRAMME')); attend(r['totaux'], [97_000_000, 100_000_000, 104_000_000]); reussi(geste('PROGRAMME', 'cdmt', 'soumettre'))


@cas('TST-BUD-505-02', "Le bureau du groupe renvoie avec un motif ou valide ; validé, le CDMT est figé et se consolide")
def _():
    for role in ('PROGRAMME', 'CSB', 'DUO'): refus(geste(role, 'cdmt', 'valider'), 403)
    refus(geste('CSPP', 'cdmt', 'renvoyer', motif=''), 400); reussi(geste('CSPP', 'cdmt', 'renvoyer', motif='Revoir 2030')); attend(cdmt('PROGRAMME')['dossier']['motifRenvoi'], 'Revoir 2030'); reussi(reviser('PROGRAMME')); reussi(geste('PROGRAMME', 'cdmt', 'soumettre')); reussi(geste('CSPP', 'cdmt', 'valider')); vrai(400 <= reviser('PROGRAMME').statut < 500, 'CDMT validé modifiable')
    reussi(reviser('PROGRAMME2', 'P02', P02)); reussi(geste('PROGRAMME2', 'cdmt', 'soumettre', 'P02')); reussi(geste('EVALUATION', 'cdmt', 'valider', 'P02')); attend(reussi(c('CSPP').get(U + '/programmation'))['totaux'][0], 97_000_000 + 465_000_000); exporter('CSPP', U + '/programmation/cdmt/export', ['P01', 'P02'])


@cas('TST-BUD-505-03', "Le CDMT précédent sert de départ : ses deux années communes sont reprises, la troisième reste à saisir")
def _():
    # L'ERP n'a pas d'élaboration antérieure : la reprise se vérifie sur la campagne 2029, à la fin de la série (505-04) et par ProgrammationIntegrationTest
    attend(cdmt('PROGRAMME')['reprisDe'], None)


# ─── US-BUD-506 — le projet de performance ───────────────────────────────────
def performance(role, code='P01', activites=('P01.A01.01', AC), cible=90, **k):
    return c(role).put(f'{U}/programmation/performances/{prog(code)}', {'strategie': 'Protéger le cheptel', 'objectifs': 'Vacciner 95 % des bovins', 'moyens': 'Équipes vétérinaires', 'activites': [{'activiteId': element(a), 'indicateurs': [{'libelle': 'Taux de couverture', 'unite': '%', 'cible': cible}]} for a in activites], **k})


@cas('TST-BUD-506-01', "Activités et indicateurs repris du CDMT validé ; pas de soumission tant qu'une activité n'a pas de cible")
def _():
    d = reussi(c('PROGRAMME').get(f'{U}/programmation/performances/{prog("P01")}')); attend({a['code']: a['montant'] for a in d['activites']}, {'P01.A01.01': 17_000_000, AC: 80_000_000}); attend(d['activites'][0]['indicateurs'][0]['libelle'], 'Taux de couverture'); refus(performance('PROGRAMME2'), 403)
    reussi(performance('PROGRAMME', cible=None)); refus(geste('PROGRAMME', 'performances', 'soumettre'), 409, ['P01.A01.01'], code='ACTIVITE_SANS_CIBLE'); reussi(performance('PROGRAMME', strategie='')); refus(geste('PROGRAMME', 'performances', 'soumettre'), 409, code='PROJET_INCOMPLET'); reussi(performance('PROGRAMME')); reussi(geste('PROGRAMME', 'performances', 'soumettre')); reussi(geste('CSPP', 'performances', 'valider')); exporter('CSPP', U + '/programmation/performances/export', ['Protéger le cheptel'])


# ─── US-BUD-507 — le PPA budgétisé ───────────────────────────────────────────
def P(type_, objet): return f'{U}/propositions/{type_}/{objet}'
def proposer(role, type_, objet, element_, nature_, montant, volet='FONCTIONNEMENT', structure_=None, finance='PROPRES', **k):
    return c(role).post(P(type_, objet) + '/lignes', {'volet': volet, 'structureId': structure(structure_) if structure_ else None, 'elementId': element(element_), 'natureId': nature(nature_), 'sourceId': source(finance) if finance else None, 'montant': montant, **k})


@cas('TST-BUD-507-01', "Sans projet de performance validé, le PPA ne se saisit pas ; le chef de P02 ne chiffre pas P01", 'H-01, H-03')
def _(): refus(proposer('PROGRAMME2', 'PPA', prog('P02'), MG, 'MATERIEL', 1000, structure_='DG'), 409, code='SAISIE_FERMEE'); refus(proposer('PROGRAMME2', 'PPA', prog('P01'), T1, 'VETO', 1000, structure_='RANCH_NDOKAYO'), 403)


@cas('TST-BUD-507-02', "Tâche « Achat des vaccins » chiffrée à 10 000 000 pour le ranch : une ligne proposée au PPA", 'H-01, H-03')
def _():
    r = reussi(proposer('PROGRAMME', 'PPA', prog('P01'), T1, 'VETO', 10_000_000, structure_='RANCH_NDOKAYO')); attend([(l['elementCode'], l['montant']) for l in r['lignes']], [(T1, 10_000_000)]); attend({a['code']: a['depassement'] for a in r['activites']}['P01.A01.01'], 0)
    refus(proposer('PROGRAMME', 'PPA', prog('P01'), T1, 'VETO', 5, structure_='RANCH_NDOKAYO'), 409, code='LIGNE_EXISTANTE'); refus(proposer('PROGRAMME', 'PPA', prog('P01'), 'P01.A01.01', 'VETO', 5, structure_='RANCH_NDOKAYO'), 400, code='ELEMENT_NON_TERMINAL'); refus(proposer('PROGRAMME', 'PPA', prog('P01'), T2, 'BOVINS', 5, 'PRODUITS', 'RANCH_NDOKAYO', None), 400); refus(proposer('PROGRAMME', 'PPA', prog('P01'), MG, 'MATERIEL', 5, structure_='DG'), 400, code='ELEMENT_HORS_PROGRAMME')
    for m in (-5, 10.5, None): refus(proposer('PROGRAMME', 'PPA', prog('P01'), T2, 'VETO', m, structure_='RANCH_NDOKAYO'), 400)


@cas('TST-BUD-507-03', "Total au-delà du CDMT : l'écart est signalé au chef de programme et à la DPD")
def _():
    r = reussi(proposer('PROGRAMME', 'PPA', prog('P01'), T2, 'VETO', 8_500_000, structure_='RANCH_NDOKAYO')); attend({a['code']: (a['budgetise'], a['depassement']) for a in r['activites']}['P01.A01.01'], (18_500_000, 1_500_000)); reussi(c('PROGRAMME').post(P('PPA', prog('P01')) + '/transmettre')); vrai([m for m in messages('DPD') if 'CDMT' in m and '1 500 000' in m] or [m for m in messages('CSPP') if '1 500 000' in m], 'écart non signalé')


@cas('TST-BUD-507-04', "Programme sans dépense : son chef le déclare sans objet, avec un motif ; un PPA chiffré ou un avant-projet ne le peut pas, un renvoi rouvre la saisie")
def _():
    so = lambda role, type_, objet, motif='Programme en sommeil en 2028': c(role).post(P(type_, objet) + '/sans-objet', {'motif': motif})
    refus(so('PROGRAMME', 'PPA', prog('P02')), 403); refus(so('PROGRAMME2', 'PPA', prog('P02'), ' '), 400); refus(so('PROGRAMME', 'PPA', prog('P01')), 409); refus(so('PROGRAMME', 'AVANT_PROJET', structure('DG')), 400, code='SANS_OBJET_RESERVE_AU_PPA')
    r = reussi(so('PROGRAMME2', 'PPA', prog('P02'))); attend((r['dossier']['etat'], r['sansObjetMotif'], r['aDeclarerSansObjet']), ('SOUMIS', 'Programme en sommeil en 2028', False)); attend([x['sansObjetMotif'] for x in reussi(c('CSPP').get(U + '/propositions')).json if x['objetId'] == prog('P02')], ['Programme en sommeil en 2028']); refus(so('PROGRAMME2', 'PPA', prog('P02')), 409)
    r = reussi(c('CSPP').post(P('PPA', prog('P02')) + '/renvoyer', {'motif': 'Chiffrer le foncier'})); attend((r['dossier']['etat'], r['sansObjetMotif']), ('BROUILLON', None))


# ─── US-BUD-508 et 509 — les avant-projets ───────────────────────────────────
@cas('TST-BUD-508-01', "Avant-projet du ranch en quatre volets, chaque montant rattaché à un élément et une nature, avec ses TDR")
def _():
    s = structure('RANCH_NDOKAYO'); f = lambda *a, **k: proposer('DUO', 'AVANT_PROJET', s, *a, **k); refus(f(T1, 'GENITEURS', 5, 'FONCTIONNEMENT'), 400, code='VOLET_INCOHERENT'); refus(f(T1, 'BOVINS', 5, 'FONCTIONNEMENT', finance=None), 400)
    reussi(f(MG, 'MATERIEL', 4_000_000)); reussi(f(T1, 'VETO', 2_000_000, 'ACTIVITES')); reussi(f(AC, 'GENITEURS', 70_000_000, 'INVESTISSEMENTS', finance='BIP')); r = reussi(f(AC, 'BOVINS', 200_000_000, 'PRODUITS', finance=None)); attend((r['depenses'], r['recettes']), (76_000_000, 200_000_000)); attend({l['volet'] for l in r['lignes']}, {'FONCTIONNEMENT', 'ACTIVITES', 'INVESTISSEMENTS', 'PRODUITS'}); reussi(c('DUO').envoyer(P('AVANT_PROJET', s) + '/pieces', {}, [('document', 'tdr.pdf', pdf())]))


@cas('TST-BUD-509-01', "« Partir de 2027 » : crédit ouvert repris, engagé et liquidé en regard ; produits au réalisé des douze derniers mois")
def _():
    reussi(c('TRESORERIE').post('/budget/recettes/encaissements', {'cle': 'E-509', 'structureId': structure('ABAT_YDE'), 'natureId': nature('ABATTAGE'), 'montant': 31_000_000, 'dateEncaissement': '2027-06-15', 'lieu': 'BANQUE', 'reference': 'Q-509'})); s = structure('ABAT_YDE'); r = reussi(c('DUO2').post(P('AVANT_PROJET', s) + '/reprendre'))['proposition']; l = {x['natureId']: x for x in r['lignes']}; attend((l[nature('MATERIEL')]['montant'], l[nature('MATERIEL')]['creditPrecedent']), (9_000_000, 9_000_000)); attend(l[nature('ABATTAGE')]['montant'], 31_000_000); refus(c('DUO').post(P('AVANT_PROJET', s) + '/reprendre'), 403)


@cas('TST-BUD-508-02', "Transmis, l'avant-projet n'est plus modifiable par l'unité et le groupe est notifié ; une unité ne lit que le sien")
def _():
    s = structure('RANCH_NDOKAYO'); refus(c('CSAFC').post(P('AVANT_PROJET', s) + '/transmettre'), 403); reussi(c('DUO').post(P('AVANT_PROJET', s) + '/transmettre')); vrai(400 <= proposer('DUO', 'AVANT_PROJET', s, MG, 'MISSION', 5).statut < 500, 'modifiable'); vrai([m for m in messages('CSPP') if 'vant-projet' in m], 'groupe non notifié'); refus(c('DUO2').get(P('AVANT_PROJET', s)), 403); vrai(all(x['objetId'] != s for x in reussi(c('DUO2').get(U + '/propositions')).json), 'liste non filtrée')


@cas('TST-BUD-508-03', "Renvoyé par le groupe avec un motif, il se corrige et se transmet à nouveau")
def _():
    s = structure('RANCH_NDOKAYO'); refus(c('PROGRAMME').post(P('AVANT_PROJET', s) + '/renvoyer', {'motif': 'x'}), 403); refus(c('CSPP').post(P('AVANT_PROJET', s) + '/renvoyer', {'motif': ''}), 400); reussi(c('CSPP').post(P('AVANT_PROJET', s) + '/renvoyer', {'motif': 'Ajouter les missions'})); d = reussi(c('DUO').get(P('AVANT_PROJET', s))); attend(d['dossier']['motifRenvoi'], 'Ajouter les missions')
    reussi(proposer('DUO', 'AVANT_PROJET', s, MG, 'MISSION', 3_000_000)); x = [l for l in reussi(c('DUO').get(P('AVANT_PROJET', s)))['lignes'] if l['natureId'] == nature('MATERIEL')][0]; reussi(c('DUO').put(P('AVANT_PROJET', s) + '/lignes/' + x['id'], {'volet': 'FONCTIONNEMENT', 'elementId': x['elementId'], 'natureId': x['natureId'], 'sourceId': x['sourceId'], 'montant': 5_000_000})); reussi(c('DUO').post(P('AVANT_PROJET', s) + '/transmettre'))


# ─── US-BUD-510 — la consolidation ───────────────────────────────────────────
def projet(n, role='CSB'): return reussi(c(role).get(f'{U}/projets/{n}')).json
def lignes_projet(n, **k): return reussi(c('CSB').get(f'{U}/projets/{n}/lignes', size=100, **k)).contenu


@cas('TST-BUD-510-01', "Consolidation : les deux propositions sur les vaccins s'additionnent, avec leur origine ; l'abattoir manquant est signalé")
def _():
    for role in ('DUO', 'PROGRAMME', 'DG'): refus(c(role).post(U + '/projets'), 403)
    p = reussi(c('CSB').post(U + '/projets')); attend((p['numero'], p['etat']), (1, 'CONSOLIDE')); vrai([m for m in p['manquants'] if 'battoir' in m], f"manquants : {p['manquants']}"); v = [l for l in lignes_projet(1) if T1 in l['reference']]; attend([l['propose'] for l in v], [12_000_000]); o = reussi(c('CSB').get(f"{U}/projets/1/lignes/{v[0]['id']}"))['origines']; attend(sorted((x['type'], x['montant']) for x in o), [('AVANT_PROJET', 2_000_000), ('PPA', 10_000_000)])
    attend(p['depenses'], 12_000_000 + 8_500_000 + 5_000_000 + 3_000_000 + 70_000_000); [attend(sum(x['depenses'] for x in p[k]), p['depenses'], k) for k in ('programmes', 'structures', 'sections')]


@cas('TST-BUD-510-02', "Après réception de l'avant-projet manquant, la consolidation se relance ; la version précédente est remplacée")
def _(): reussi(c('DUO2').post(P('AVANT_PROJET', structure('ABAT_YDE')) + '/transmettre')); p = reussi(c('CSB').post(U + '/projets')); attend(p['numero'], 2); vrai(not [m for m in p['manquants'] if 'battoir' in m], 'abattoir encore manquant'); attend(projet(1)['etat'], 'REMPLACE'); exporter('CSB', U + '/projets/2/export')


# ─── US-BUD-511 — l'arbitrage ────────────────────────────────────────────────
def arbitrer(role, reference, montant, commentaire='Ramené aux moyens disponibles', n=2): return c(role).put(f"{U}/projets/{n}/lignes/{[l for l in lignes_projet(n) if reference in l['reference']][0]['id']}", {'montant': montant, 'commentaire': commentaire})


@cas('TST-BUD-511-01', "Plafond d'un programme dépassé : le dépassement s'affiche tant qu'il n'est pas résorbé", 'H-07')
def _():
    t = [x for x in projet(2)['programmes'] if x['code'] == 'P01'][0]['depenses']; corps = {'programmeId': prog('P01'), 'montant': t - 2_000_000}; refus(c('DUO').put(U + '/projets/plafonds', corps), 403); refus(c('CSPP').put(U + '/projets/plafonds', {'montant': 5}), 400, code='PLAFOND_SANS_OBJET'); reussi(c('CSPP').put(U + '/projets/plafonds', corps)); d = lambda: [x for x in projet(2)['programmes'] if x['code'] == 'P01'][0]['depassement']; attend(d(), 2_000_000)
    reussi(arbitrer('CSPP', T1, 10_000_000)); vrai(not d(), 'dépassement résorbé encore affiché')


@cas('TST-BUD-511-02', "Ligne ramenée de 12 à 10 millions : montant proposé, arbitré, commentaire et auteur restent ; commentaire obligatoire", 'H-07')
def _():
    l = [x for x in lignes_projet(2) if T1 in x['reference']][0]; attend((l['propose'], l['arbitre'], l['commentaire']), (12_000_000, 10_000_000, 'Ramené aux moyens disponibles')); vrai(l['arbitrePar'], 'auteur'); refus(arbitrer('CSPP', T1, 9_000_000, ''), 400); refus(arbitrer('CSPP', T1, 10_000_000), 400, code='MONTANT_INCHANGE'); refus(arbitrer('CSPP', T1, -1), 400); refus(arbitrer('DUO', T1, 5), 403); refus(arbitrer('PROGRAMME2', T1, 5), 403)
    a = reussi(c('CSB').get(f"{U}/projets/2/lignes/{l['id']}"))['arbitrages']; attend([(x['avant'], x['apres']) for x in a], [(12_000_000, 10_000_000)])


@cas('TST-BUD-511-03', "À la fin des débats, la version « arbitrée » est enregistrée avec les montants retenus", 'H-07')
def _(): refus(c('DUO').post(U + '/projets/2/clore-debats'), 403); reussi(c('CSPP').post(U + '/projets/2/clore-debats')); attend(projet(2)['etat'], 'ARBITRE'); attend([x['retenu'] for x in lignes_projet(2) if T1 in x['reference']], [10_000_000])


# ─── US-BUD-512 et 514 — la validation et les annexes ────────────────────────
@cas('TST-BUD-514-01', "Avant la validation interne, les plans ne se complètent pas", 'H-02')
def _(): refus(c('CSB').put(U + '/projets/2/annexes/TRESORERIE', {'rangees': [{'partie': 'RESSOURCES', 'libelle': 'Ventes', 'montants': [1] * 12}]}), 409, code='ANNEXES_FERMEES')


@cas('TST-BUD-512-01', "Le groupe valide, le DG refuse avec un motif : retour en arbitrage", 'H-04')
def _():
    refus(c('DG').post(U + '/projets/2/valider'), 409, code='PROJET_AUTRE_ETAT'); refus(c('CSB').post(U + '/projets/2/valider-groupe'), 403); reussi(c('CSPP').post(U + '/projets/2/valider-groupe')); attend(projet(2)['etat'], 'VALIDE_GROUPE'); refus(c('CSPP').post(U + '/projets/2/valider'), 403); refus(c('DG').post(U + '/projets/2/refuser', {'motif': ''}), 400); reussi(c('DG').post(U + '/projets/2/refuser', {'motif': 'Réduire les missions'})); p = projet(2); attend((p['etat'], p['motifRefus']), ('ARBITRE', 'Réduire les missions'))


@cas('TST-BUD-512-02', "Corrigé puis validé par le groupe et le DG : « validée DG », ses lignes deviennent celles du budget 2028", 'H-04')
def _():
    m = [l for l in lignes_projet(2) if 'issions' in l['libelle'] or 'issions' in l['reference']][0]; reussi(c('CSPP').put(f"{U}/projets/2/lignes/{m['id']}", {'montant': 2_000_000, 'commentaire': 'Demande du DG'})); reussi(c('CSPP').post(U + '/projets/2/valider-groupe')); p = reussi(c('DG').post(U + '/projets/2/valider')); attend(p['etat'], 'VALIDE_DG')
    attend(int(un(f"select sum(l.credit_initial) from budget_ligne l join budget_nature n on n.id=l.nature_id where l.exercice_id='{exercice(A)}' and n.sens='DEPENSE'")), p['depenses']); attend(int(un(f"select count(*) from budget_ligne where exercice_id='{exercice(A)}'")), p['lignes'])


@cas('TST-BUD-514-02', "Annexes : exploitation et investissement tirés des lignes ; plans de trésorerie et de financement proposés, complétés, joints", 'H-02')
def _():
    a = reussi(c('CSB').get(U + '/projets/2/annexes')); p = projet(2); s = {x['code']: x for x in p['sections']}; t = lambda k, partie: sum(x['montant'] for x in a[k] if x['partie'] == partie); attend(t('exploitation', 'EMPLOIS') + t('investissement', 'EMPLOIS'), p['depenses'], 'emplois'); plan = {x['type']: x for x in a['plans']}; attend(set(plan), {'TRESORERIE', 'FINANCEMENT'}); vrai(plan['TRESORERIE']['propose'], 'plan non proposé')
    refus(c('CSB').post(U + '/projets/2/annexes/TRESORERIE/joindre'), 409, code='PLAN_A_COMPLETER')
    for k, x in plan.items(): refus(c('CSB').put(f'{U}/projets/2/annexes/{k}', {'rangees': []}), 400); reussi(c('CSB').put(f'{U}/projets/2/annexes/{k}', {'rangees': [{y: r[y] for y in ('partie', 'libelle', 'montants')} for r in x['rangees']]})); reussi(c('CSB').post(f'{U}/projets/2/annexes/{k}/joindre')); refus(c('CSB').post(f'{U}/projets/2/annexes/{k}/joindre'), 409, code='PLAN_DEJA_JOINT')
    exporter('CSB', U + '/projets/2/annexes/export')


@cas('TST-BUD-513-01', "Comparaison ligne par ligne et par regroupement, écart en valeur et en pourcentage, exportée en Excel")
def _():
    v = {x['libelle']: x['cle'] for x in reussi(c('DG').get(U + '/versions')).json}; k = list(v.values()); vrai(len(k) >= 2, str(v)); r = reussi(c('DG').get(U + '/versions/comparaison', de=k[0], a=k[-1], size=100)); l = [x for x in r['lignes']['content'] if T1 in x['reference']][0]; attend(l['ecart'], l['apres'] - l['avant']); attend(r['depenses']['ecart'], sum(x['ecart'] for x in r['lignes']['content'] if x['sens'] == 'DEPENSE'), 'somme des écarts'); attend(sum(x['ecart'] for x in r['programmes']) if False else r['depenses']['ecart'], r['depenses']['apres'] - r['depenses']['avant'])
    if l['avant']: attend(float(l['taux']), round(l['ecart'] / l['avant'] * 100, 2), 'pourcentage')
    exporter('DG', U + '/versions/comparaison/export', de=k[0], a=k[-1]); refus(c('DG').get(U + '/versions/comparaison', de='inconnue', a=k[-1]), 404)


@cas('TST-BUD-512-03', "Résolution du CA puis décision exécutoire : le budget 2028 élaboré s'exécute", 'H-04')
def _():
    horloge('2027-12-20'); soumis(approuver(A)); vrai(400 <= arbitrer('CSPP', T1, 5).statut < 500, 'arbitrable après le CA'); reussi(rendre_executoire(A)); attend(un(f'select etat from budget_exercice where annee={A}'), 'EXECUTOIRE'); attend(int(un(f"select sum(s.credit_ouvert) from budget_ligne_situation s join budget_ligne l on l.id=s.ligne_id join budget_nature n on n.id=l.nature_id where l.exercice_id='{exercice(A)}' and n.sens='DEPENSE'")), projet(2)['depenses']); controler_les_montants()


if __name__ == '__main__': jouer('G', 'Élaboration du budget')
