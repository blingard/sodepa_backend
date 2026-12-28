"""Série E — Réallocations (US-BUD-301 à 309)."""
from depenses import *

POINTS = ('OBJET_SOCIAL', 'TRESORERIE', 'PASSATION_MARCHES', 'PERFORMANCE', 'EQUILIBRE')
U = '/budget/reallocations'
FICHE = dict(objet='Renforcer la prophylaxie', justification='Crédit non consommé', urgence='NORMALE', impact='Vaccination complète', risques='Épizootie')


def demander(role, source, cible, montant, pieces=True, **plus):
    corps = {**FICHE, 'ligneSourceId': ligne(source) if source in LIGNES else source, 'ligneCibleId': ligne(cible) if cible in LIGNES else cible, 'montant': montant, **plus}
    return c(role).envoyer(U, {'demande': corps}, [('pieces', 'rapport.pdf', pdf())] if pieces else None)


def demande(role, source, cible, montant, **k): return reussi(demander(role, source, cible, montant, **k))['reallocation']['id']
def R(i, role='CSB'): return reussi(c(role).get(f'{U}/{i}'))
def etat(i): return R(i)['reallocation']['etat']
def geste(role, i, action, **corps): return c(role).post(f'{U}/{i}/{action}', corps or None)
def analyser(role, i, non=(), note=True, synthese='Situation des deux lignes'): return c(role).envoyer(f'{U}/{i}/analyser', {'analyse': {'synthese': synthese, 'points': [{'point': p, 'satisfait': p not in non, 'observation': 'Voir la note' if p in non else None} for p in POINTS]}}, [('note', 'note.pdf', pdf())] if note else None)
def avis(role, i, sens='FAVORABLE', membres=('Président du comité', 'Secrétaire'), **k): return c(role).envoyer(f'{U}/{i}/avis', {'avis': {'seanceLe': '2027-02-01', 'membres': list(membres), 'sens': sens, 'opportunite': 'Oui', 'regularite': 'Oui', 'soutenabilite': 'Oui', 'priorite': 'Oui', 'financement': 'Oui', **k}}, [('procesVerbal', 'pv.pdf', pdf())])
def acte(role, i, action, ref, date='2027-02-01', fichier=True, **q): return c(role).envoyer(f'{U}/{i}/{action}?' + '&'.join(f'{k}={v}' for k, v in {**q, 'reference': ref, 'date': date}.items()), {}, [('document', 'acte.pdf', pdf())] if fichier else None)
def decider_dg(i, decision='APPROUVER', commentaire=None, role='DG'): return geste(role, i, 'decision', decision=decision, commentaire=commentaire)
def dans_la_boite(role, i): return i in [x['id'] for x in reussi(c(role).get(U + '/a_traiter', size=100)).contenu]


def proposee(role, source, cible, montant, **k):
    """Demandée, analysée par le SB et proposée par la DAF."""
    i = demande(role, source, cible, montant, **k); reussi(analyser('AGENT', i)); reussi(geste('DAF', i, 'proposer', texte='Avis favorable')); return i


def decidee(role, source, cible, montant):
    i = proposee(role, source, cible, montant)
    if etat(i) == 'AU_COMITE': reussi(avis('COMITE', i))
    reussi(decider_dg(i)); return i


depart('executoire', '2027-02-01')


# ─── Demander ────────────────────────────────────────────────────────────────
@cas('TST-BUD-301-01', 'Demande complète du DUO : soumise, numérotée, dans la boîte de la DAF, de la SDFBM et du SB')
def _():
    i = demande('DUO', 'R_ENTRETIEN', 'VACCINS', 150_000); globals()['R1'] = i; r = R(i); attend(r['reallocation']['etat'], 'SOUMISE'); vrai(r['reallocation']['numero'] and r['pieces'] and r['impact'] and r['risques'], str(r)); attend([dans_la_boite(x, i) for x in ('DAF', 'SDFBM', 'CSB', 'AGENT')], [True] * 4, 'boîtes de réception'); attend(dans_la_boite('DG', i), False, 'chez le DG trop tôt')


@cas('TST-BUD-301-02', 'Rubriques manquantes : refus, et toutes sont signalées à la fois')
def _():
    r = refus(demander('DUO', 'R_ENTRETIEN', 'VACCINS', 1000, justification='', impact=''), 400); t = json.dumps(r.json, ensure_ascii=False).lower(); vrai('justification' in t and 'impact' in t, t)
    for k in ('objet', 'risques', 'urgence'): refus(demander('DUO', 'R_ENTRETIEN', 'VACCINS', 1000, **{k: None}), 400)
    refus(demander('DUO', 'R_ENTRETIEN', 'VACCINS', 1000, pieces=False), 400)


@cas('TST-BUD-301-03', 'Même ligne, ligne de recette, montant nul, négatif, décimal, ligne inconnue, exercice clos ou autre : refus')
def _():
    refus(demander('DUO', 'VACCINS', 'VACCINS', 1000), 400, code='LIGNES_IDENTIQUES'); refus(demander('DUO', 'VACCINS', 'R_BOVINS', 1000), 400); refus(demander('DUO', ligne('VACCINS', 2026), 'VACCINS', 1000), 400)
    for m in (0, -1, 10.5, None): refus(demander('DUO', 'R_ENTRETIEN', 'VACCINS', m), 400)
    vrai(demander('DUO', '00000000-0000-0000-0000-0000000000ff', 'VACCINS', 1000).statut in (400, 404), 'ligne inconnue')


@cas('TST-BUD-301-04', "Périmètre : le DUO ne demande rien entre deux lignes d'une autre structure ; un lecteur ne demande pas")
def _(): refus(demander('DUO', 'A_MATERIEL', 'A_ENTRETIEN', 1000), 403); refus(demander('LECTEUR', 'R_ENTRETIEN', 'VACCINS', 1000), 403)


# ─── Analyser ────────────────────────────────────────────────────────────────
@cas('TST-BUD-302-01', 'Contrôle du disponible : 8 000 000 (A) engagés à 5 000 000, 1 500 000 demandés : suffisant', 'H-25')
def _():
    reussi(engager('CSB', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-E1', 'objet': 'Contrat', 'beneficiaire': 'X', 'imputations': imput(('A_MATERIEL', 6_000_000))})); i = demande('DUO2', 'A_MATERIEL', 'A_ENTRETIEN', 1_500_000); globals()['R2'] = i; v = R(i)['recevabilite']; attend((v['source']['disponible'], v['suffisant'], v['transferable']), (3_000_000, True, 3_000_000))


@cas('TST-BUD-302-02', 'Prélèvement sur des crédits engagés : 3 500 000 demandés, non recevable, au plus 3 000 000 transférables', 'H-25')
def _(): i = demande('DUO2', 'A_MATERIEL', 'A_ENTRETIEN', 3_500_000); v = R(i)['recevabilite']; attend((v['suffisant'], v['transferable']), (False, 3_000_000)); r = refus(analyser('CSB', i), 409, code='DEMANDE_NON_RECEVABLE'); vrai('3 000 000' in r.message.replace('\u202f', ' ').replace('\xa0', ' '), r.message); reussi(geste('DUO2', i, 'abandonner', texte='Montant trop élevé'))


@cas('TST-BUD-302-03', 'Note technique enregistrée : demande analysée, note au dossier ; note, synthèse et réponses obligatoires')
def _():
    refus(analyser('AGENT', R1, note=False), 400); refus(analyser('AGENT', R1, synthese=' '), 400); refus(analyser('LECTEUR', R1), 403); reussi(analyser('AGENT', R1)); r = R(R1); attend(r['reallocation']['etat'], 'ANALYSEE'); vrai(r['note']['analyseeParNom'] and any('NOTE' in p['type'] for p in r['pieces']), str(r['pieces']))


# ─── Classer ─────────────────────────────────────────────────────────────────
def niveau(s, d, m): return reussi(c('CSB').get(U + '/classement', ligneSourceId=ligne(s), ligneCibleId=ligne(d), montant=m))


@cas('TST-BUD-303-01', 'Tableau du guide : 4 % même direction, 8 %, deux directions, investissement vers fonctionnement', 'H-22, H-23')
def _(): attend([niveau(*x)['niveau'] for x in (('VACCINS', 'VEAUX', 400_000), ('VACCINS', 'VEAUX', 800_000), ('VACCINS', 'A_MATERIEL', 300_000), ('R_GENITEURS', 'VACCINS', 1_000_000))], [1, 2, 2, 3])


@cas('TST-BUD-303-02', 'Limite du seuil de 5 % : 500 000 exactement et un franc de plus', 'H-22, H-23')
def _(): a, b = niveau('VACCINS', 'VEAUX', 500_000), niveau('VACCINS', 'VEAUX', 500_001); attend((a['niveau'], b['niveau'], float(a['taux'])), (1, 2, 5.0))


@cas('TST-BUD-303-03', "Cumul sur l'exercice : 3 % puis 3 % font 6 %, la seconde demande est de niveau 2", 'H-23')
def _():
    i = demande('DUO', 'VEAUX', 'R_MATERIEL', 195_000); attend(R(i)['reallocation']['niveau'], 1); n = niveau('VEAUX', 'R_MATERIEL', 195_000); attend((float(n['taux']), n['niveau'], n['dejaRealloue']), (6.0, 2, 195_000)); reussi(geste('DUO', i, 'abandonner', texte='x')); attend(niveau('VEAUX', 'R_MATERIEL', 195_000)['niveau'], 1, 'après abandon')


@cas('TST-BUD-303-04', "Seuil porté à 10 % avec date d'effet : les demandes suivantes sont reclassées, les anciennes gardent leur niveau", 'H-22')
def _():
    i = demande('DUO', 'R_MISSION', 'R_MATERIEL', 240_000); attend(R(i)['reallocation']['niveau'], 2); soumis(c('CSB').post('/budget/parametres/REALLOCATION_SEUIL_SIMPLE/init_programmer', {'valeur': 10, 'dateEffet': '2027-03-01', 'acteReference': 'NS-2027-02'})); attend(niveau('VACCINS', 'VEAUX', 800_000)['niveau'], 2, 'avant la date')
    horloge('2027-03-01'); n = niveau('VACCINS', 'VEAUX', 800_000)['niveau']; ancien = R(i)['reallocation']['niveau']; horloge('2027-02-01'); attend((n, ancien), (1, 2)); reussi(geste('DUO', i, 'abandonner', texte='x'))


# ─── Circuit ─────────────────────────────────────────────────────────────────
@cas('TST-BUD-304-01', 'Niveau 1 : la DAF propose, le DG décide ; ordre imposé', 'H-22')
def _():
    refus(decider_dg(R1), 409); reussi(geste('DAF', R1, 'proposer', texte='Favorable')); attend((etat(R1), dans_la_boite('DG', R1), dans_la_boite('COMITE', R1)), ('A_DECIDER', True, False)); refus(decider_dg(R1, role='DAF'), 403); reussi(decider_dg(R1)); attend(etat(R1), 'A_EXECUTER')


@cas('TST-BUD-304-02', "Niveau 2 : avis motivé du comité et liste des membres, puis le DG avec l'avis", 'H-22, H-26')
def _():
    i = proposee('DUO2', 'A_MATERIEL', 'A_ENTRETIEN', 1_000_000); globals()['R3'] = i; attend((etat(i), dans_la_boite('COMITE', i)), ('AU_COMITE', True)); refus(decider_dg(i), 409); refus(avis('COMITE', i, membres=()), 400); refus(avis('COMITE', i, opportunite=''), 400); refus(avis('CSB', i), 403); reussi(avis('COMITE', i, 'RESERVE')); r = R(i, 'DG'); attend((r['reallocation']['etat'], len(r['avis']['membres']), r['avis']['sens']), ('A_DECIDER', 2, 'RESERVE'))


@cas('TST-BUD-304-03', 'Délai du comité de 5 jours ouvrés dépassé : relance au comité et à la DAF, une seule fois', 'H-26')
def _():
    i = proposee('DUO2', 'A_MATERIEL', 'A_ENTRETIEN', 900_000); globals()['R4'] = i; attend(R(i)['reallocation']['echeanceAvis'], '2027-02-08', 'échéance'); n = {r: len(messages(r, 'en retard')) for r in ('COMITE', 'DAF')}; f = lambda: [len(messages(r, 'en retard')) - n[r] for r in n]
    horloge('2027-02-08'); tache('RelanceComite.relancer'); a = f(); horloge('2027-02-09'); tache('RelanceComite.relancer'); b = f(); horloge('2027-02-10'); tache('RelanceComite.relancer'); x = f(); horloge('2027-02-01'); attend((a, b, x), ([0, 0], [1, 1], [1, 1]))


@cas('TST-BUD-304-04', 'Complément demandé par le DG : retour au demandeur avec la question, puis reprise au même niveau')
def _():
    refus(decider_dg(R3, 'DEMANDER_COMPLEMENT', ''), 400); reussi(decider_dg(R3, 'DEMANDER_COMPLEMENT', 'Quel calendrier ?')); r = R(R3); attend((r['reallocation']['etat'], r['question']), ('COMPLEMENT_DEMANDE', 'Quel calendrier ?')); vrai(dans_la_boite('DUO2', R3), 'pas chez le demandeur'); vrai(not c('DUO').envoyer(f'{U}/{R3}/complement?reponse=Mars', {}, [('pieces', 'p.pdf', pdf())]).ok, 'complété par un autre')
    reussi(c('DUO2').envoyer(f'{U}/{R3}/complement?reponse=En mars', {}, [('pieces', 'p.pdf', pdf())])); r = R(R3)['reallocation']; attend((r['etat'], r['niveau']), ('A_DECIDER', 2))


@cas('TST-BUD-304-05', "Aucune dépense avant exécution : la ligne bénéficiaire n'est pas augmentée, un visa sur le montant demandé est refusé")
def _():
    attend(situation('A_ENTRETIEN')[0], 5_000_000); v = reussi(visa('CSAFC2', 'ACQUISITION', 'DA-E1', imput(('A_ENTRETIEN', 5_500_000)))); refus(c('CSB').post(f"/budget/visas/{v['id']}/viser"), 409)


@cas('TST-BUD-304-06', 'Une personne ne franchit pas deux étapes : celui qui analyse n\'exécute pas ; le demandeur n\'analyse pas')
def _(): r = geste('AGENT', R1, 'executer'); refus(r, 409, code='DEUX_ETAPES_MEME_PERSONNE'); i = demande('CSB', 'D_MATERIEL', 'D_ENTRETIEN', 1000); refus(analyser('CSB', i), 409, code='REALLOCATION_PAR_SON_AUTEUR'); reussi(geste('CSB', i, 'abandonner', texte='x'))


# ─── Décider, urgences, tutelles ─────────────────────────────────────────────
def texte_pdf(b):
    import pypdf; return ' '.join(p.extract_text() for p in pypdf.PdfReader(io.BytesIO(b)).pages).replace('\u202f', ' ').replace('\xa0', ' ')


@cas('TST-BUD-305-01', 'Décision du DG : générée en quatre articles, numérotée, archivée ; montant et lignes exacts', 'H-02, H-22')
def _():
    r = R(R1); vrai(r['decision']['numero'] and r['decision']['decideeParNom'], str(r['decision'])); p = [x for x in r['pieces'] if 'DECISION' in x['type']]; vrai(p, f"décision absente des pièces : {r['pieces']}"); t = texte_pdf(reussi(c('CSB').get(f"{U}/{R1}/pieces/{p[0]['id']}")).brut); vrai(all(f'Article {k}' in t or f'ARTICLE {k}' in t for k in ('1', '2', '3', '4')) or all(k in t for k in ('Article premier', 'Article 4')), t[:900]); vrai('150 000' in t and r['decision']['numero'] in t.replace('\n', '').replace('- RANCH', '-RANCH'), t[:900])


@cas('TST-BUD-305-02', 'Niveau 3 : approuvée par le DG, elle attend la résolution du CA, puis devient exécutable', 'H-22')
def _():
    i = proposee('AGENT2', 'R_GENITEURS', 'D_ENTRETIEN', 1_000_000); globals()['R5'] = i
    if etat(i) == 'AU_COMITE': reussi(avis('COMITE', i))
    reussi(decider_dg(i)); attend(etat(i), 'EN_ATTENTE_CA'); vrai(not geste('CSB', i, 'executer').ok, 'exécutée sans CA'); refus(acte('CSB', i, 'resolution', 'RES-CA-2027-04', fichier=False), 400); refus(acte('CSB', i, 'resolution', 'RES-CA-2027-04', date='2027-06-01'), 400); refus(acte('DAF', i, 'resolution', 'RES'), 403); reussi(acte('SECRETARIAT', i, 'resolution', 'RES-CA-2027-04')); r = R(i); attend((r['reallocation']['etat'], r['reallocation']['resolutionReference']), ('A_EXECUTER', 'RES-CA-2027-04'))


@cas('TST-BUD-305-03', 'Rejet du DG : motif obligatoire, demande close, le demandeur est prévenu')
def _(): i = proposee('DUO', 'R_ENTRETIEN', 'VACCINS', 10_000); refus(decider_dg(i, 'REJETER', ''), 400); n = len(messages('DUO')); reussi(decider_dg(i, 'REJETER', 'Non prioritaire')); r = R(i); attend((r['reallocation']['etat'], r['motifCloture']), ('REJETEE', 'Non prioritaire')); vrai(len(messages('DUO')) > n, 'demandeur non prévenu'); vrai(not geste('CSB', i, 'executer').ok, 'rejetée puis exécutée')


@cas('TST-BUD-306-01', 'Urgence vétérinaire de niveau 3 : exécutée aussitôt, « à régulariser CA », suivie jusqu\'à la résolution', 'H-24')
def _():
    a, b = situation('R_GENITEURS')[0], situation('VACCINS')[0]; i = demande('DUO', 'R_GENITEURS', 'VACCINS', 2_000_000, urgence='VETERINAIRE'); refus(geste('DG', i, 'mesure_conservatoire', justification=' ', regularisationCa=False), 400); [refus(geste(r, i, 'mesure_conservatoire', justification='Foyer', regularisationCa=False), 403) for r in ('DAF', 'CSB', 'DUO')]; attend(situation('VACCINS')[0], b)
    reussi(geste('DG', i, 'mesure_conservatoire', justification='Foyer de fièvre aphteuse', regularisationCa=False)); attend((situation('R_GENITEURS')[0], situation('VACCINS')[0], etat(i)), (a - 2_000_000, b + 2_000_000, 'A_REGULARISER_CA')); l = lambda: [x['id'] for x in c('CSB').get(U, etat='A_REGULARISER_CA').contenu]; vrai(i in l(), 'absente du suivi'); reussi(acte('SECRETARIAT', i, 'resolution', 'RES-CA-2027-05')); attend((etat(i), i in l()), ('EXECUTEE', False)); controler_les_montants()


@cas('TST-BUD-306-02', 'Mesure conservatoire de niveau 1 : simplement exécutée ; sans urgence prévue par la procédure : refusée', 'H-24')
def _():
    i = demande('DUO', 'R_PAIE', 'R_ENTRETIEN', 100_000, urgence='PANNE_GRAVE'); reussi(geste('DG', i, 'mesure_conservatoire', justification='Groupe électrogène en panne', regularisationCa=False)); attend(etat(i), 'EXECUTEE'); i = demande('DUO', 'R_PAIE', 'R_ENTRETIEN', 100_000); refus(geste('DG', i, 'mesure_conservatoire', justification='x', regularisationCa=False), 409); reussi(geste('DUO', i, 'abandonner', texte='x'))


@cas('TST-BUD-309-01', 'Saisine de la tutelle : « en attente de la tutelle » ; réponse jointe, le circuit reprend où il était', 'H-27')
def _():
    i = proposee('CSB', 'D_MATERIEL', 'D_ENTRETIEN', 2_000_000); refus(acte('CSAFC', i, 'tutelles', 'C-1', tutelle='TECHNIQUE'), 403); reussi(acte('SECRETARIAT', i, 'tutelles', 'C-1', tutelle='TECHNIQUE')); r = R(i); attend(r['reallocation']['etat'], 'EN_ATTENTE_TUTELLE'); refus(decider_dg(i), 409); s = r['tutelles'][0]['id']; refus(acte('SECRETARIAT', i, f'tutelles/{s}/reponse', 'R-1', fichier=False), 400); refus(acte('SECRETARIAT', i, f'tutelles/{s}/reponse', 'R-1', date='2027-01-15'), 400)
    reussi(acte('SECRETARIAT', i, f'tutelles/{s}/reponse', 'R-1')); attend((etat(i), R(i)['tutelles'][0]['referenceReponse']), ('A_DECIDER', 'R-1')); globals()['R6'] = i


# ─── Exécuter et suivre ──────────────────────────────────────────────────────
@cas('TST-BUD-307-01', "Exécution : −/+ le montant exact, version rectifiée, la version initiale reste intacte", 'H-25')
def _():
    a, b = situation('R_ENTRETIEN'), situation('VACCINS'); nb = lambda: [(x['rang'], x) for x in reussi(c('CSB').get('/budget/exercices/2027/versions')).json]; v0 = nb(); reussi(geste('CSB', R1, 'executer')); attend((situation('R_ENTRETIEN')[0], situation('VACCINS')[0], etat(R1)), (a[0] - 150_000, b[0] + 150_000, 'EXECUTEE')); attend(len(nb()), len(v0) + 1, 'versions'); controler_les_montants()
    m = [x for x in reussi(c('CSB').get(f"/budget/lignes/{ligne('VACCINS')}/mouvements")).contenu if x['type'] == 'REALLOCATION']; attend(m[0]['montant'], 150_000); attend(un(f"select credit_initial from budget_ligne where id='{ligne('VACCINS')}'"), '10000000', 'crédit initial'); vrai(not geste('CSB', R1, 'executer').ok, 'double exécution'); attend(situation('VACCINS')[0], b[0] + 150_000)


@cas('TST-BUD-307-02', 'Disponible changé entre-temps : 409, la demande revient au SB, aucun crédit ne bouge', 'H-25')
def _():
    reussi(avis('COMITE', R4)); reussi(decider_dg(R4)); d = situation('A_MATERIEL')[6]; reussi(engager('CSB', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-E2', 'objet': 'Contrat', 'beneficiaire': 'X', 'imputations': imput(('A_MATERIEL', d - 500_000))})); s = (situation('A_MATERIEL'), situation('A_ENTRETIEN')); refus(geste('CSB', R4, 'executer'), 409); attend(((situation('A_MATERIEL'), situation('A_ENTRETIEN')), etat(R4)), (s, 'A_REVOIR')); vrai(dans_la_boite('CSB', R4) or dans_la_boite('AGENT', R4), 'pas revenue au SB')


@cas('TST-BUD-307-03', 'Tableau type : les neuf colonnes, montants du jour, en Excel et PDF', 'H-25')
def _():
    t = R(R1)['execution']['tableau']; attend((t['montantInitial'], t['montantTransfere'], t['creditInitial']), (3_500_000, 150_000, 10_000_000)); attend(t['nouveauCredit'], situation('VACCINS')[0]); w = openpyxl.load_workbook(io.BytesIO(reussi(c('CSB').get(f'{U}/{R1}/tableau/export', format='XLSX')).brut)); vrai(150_000 in [x for l in w.active.iter_rows(values_only=True) for x in l], 'montant absent'); vrai(reussi(c('CSB').get(f'{U}/{R1}/tableau/export', format='PDF')).brut[:4] == b'%PDF', 'PDF')


@cas('TST-BUD-307-04', 'Crédit reçu : engageable aussitôt ; exécution par la DAF, le DG ou le DUO : refus')
def _():
    for r in ('DAF', 'DG', 'DUO'): refus(geste(r, R5, 'executer'), 403)
    d = situation('D_ENTRETIEN')[6]; reussi(geste('CSB', R5, 'executer')); attend(situation('D_ENTRETIEN')[6], d + 1_000_000); reussi(engager('CSB', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-E3', 'objet': 'Contrat', 'beneficiaire': 'X', 'imputations': imput(('D_ENTRETIEN', d + 1_000_000))})); attend(situation('D_ENTRETIEN')[6], 0)


@cas('TST-BUD-308-01', 'État consolidé : nombre et montant par niveau et par état, égaux à la base ; export')
def _():
    r = reussi(c('DG').get(U + '/etat', annee=2027)); b = {(int(n[-1]), e): (int(k), int(m)) for n, e, k, m in psql('select niveau,etat,count(*),sum(montant) from budget_reallocation group by 1,2')}; attend({(x['niveau'], x['etat']): (x['nombre'], x['montant']) for x in r['parNiveauEtEtat']}, b); attend((r['nombre'], r['montant']), (sum(x[0] for x in b.values()), sum(x[1] for x in b.values())))
    for f in ('XLSX', 'PDF'): reussi(c('DG').get(U + '/etat/export', annee=2027, format=f)); reussi(c('EVALUATION').get(U + '/export', format=f))


@cas('TST-BUD-308-02', 'Dossier complet : demande, note, avis, décision, résolution, mouvements, historique')
def _(): r = R(R5, 'DG'); vrai(r['note'] and r['decision'] and r['decision']['resolutionReference'] and r['execution'] and len(r['historique']) >= 5, str(r)[:300]); [reussi(c('DG').get(f"{U}/{R5}/pieces/{p['id']}")) for p in r['pieces']]


@cas('TST-BUD-308-03', 'Ligne modifiée plus de trois fois : signalée à la quatrième, pas à la troisième')
def _():
    k = ligne('D_FORMATION'); f = lambda: [x['nombre'] for x in c('DG').get(U + '/etat', annee=2027)['lignesModifiees'] if x['ligneId'] == k]
    for n in range(1, 5): i = demande('AGENT2', 'D_PAIE', 'D_FORMATION', 1000, urgence='SANITAIRE'); reussi(geste('DG', i, 'mesure_conservatoire', justification='x', regularisationCa=False)); attend(f(), [4] if n == 4 else [], f'après {n}')


if __name__ == '__main__': jouer('E', 'Réallocations')
