"""Série C — Dépenses (US-BUD-201 à 225)."""
from depenses import *

A = 'ACQUISITION'
DGC = ['SDFBM', 'DAF', 'DG']  # circuit de la Direction Générale, après l'établissement par le SB
sb, duo, csafc = lambda: c('CSB'), lambda: c('DUO'), lambda: c('CSAFC')
E = lambda i, role='CSB': fiche(role, i)
E1 = lambda i, role='CSB': fiche(role, i)['engagement']
be = lambda r: r['engagement']['id']


def annuler(role, i, motif='Dépense abandonnée'): return c(role).post(f'/budget/engagements/{i}/annuler', {'motif': motif})


def direct(role, ref, montants, type_='CONTRAT', benef='Prestataire A', piece=True, **k):
    return engager(role, {'typeDepense': type_, 'referencePiece': ref, 'objet': 'Engagement direct', 'beneficiaire': benef, 'imputations': imput(*montants), **k}, piece)


def achat_ranch(ref, montant, estime=None, l='VACCINS'):
    """Achat complet au ranch, jusqu'au bon signé par le DUO."""
    v = vise('CSAFC', ref, imput((l, estime or montant)), demandeur='AGENT')
    return signe('CSAFC', {'visaId': v['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput((l, montant))}, ['DUO'])


def disponible(l): return situation(l)[6]


# ═══ Visas ═══════════════════════════════════════════════════════════════════
depart('executoire', '2027-02-01')


@cas('TST-BUD-201-01', 'Visa accordé : 2 400 000 mis de côté, disponible 7 600 000 ; le visa porte auteur, date et montant', 'H-19')
def _():
    v = vise('CSAFC', 'DA-2027-0001', imput(('VACCINS', 2_400_000)), demandeur='AGENT', objet='Vaccins')
    attend((v['etat'], v['montant']), ('VISE', 2_400_000)); vrai(v['viseParNom'] and v['viseLe'] and v['demandeurNom'] and v['numero'], str(v))
    attend(situation('VACCINS'), (10_000_000, 2_400_000, 0, 0, 0, 0, 7_600_000)); globals()['V1'] = v


@cas('TST-BUD-201-02', 'Crédit insuffisant : 409 « Crédit insuffisant : disponible …, demandé … », rien n\'est mis de côté')
def _():
    v = reussi(visa('AGENT', A, 'DA-2027-0002', imput(('D_FERIES', 2_400_000)))); r = refus(sb().post(f"/budget/visas/{v['id']}/viser"), 409)
    t = r.message.replace('\u202f', ' ').replace('\xa0', ' '); vrai('Crédit insuffisant' in t and 'disponible 1 000 000' in t and 'demandé 2 400 000' in t, t); attend(situation('D_FERIES')[1], 0); attend(reussi(sb().get('/budget/visas/' + v['id']))['etat'], 'A_VISER')


@cas('TST-BUD-201-03', 'Le disponible exact passe, un franc de plus ne passe pas')
def _():
    v = reussi(visa('AGENT', A, 'DA-2027-0003', imput(('D_FERIES', 1_000_001)))); refus(sb().post(f"/budget/visas/{v['id']}/viser"), 409)
    v = vise('CSB', 'DA-2027-0004', imput(('D_FERIES', 1_000_000)), demandeur='AGENT'); attend(disponible('D_FERIES'), 0); reussi(sb().post(f"/budget/visas/{v['id']}/liberer", {'motif': 'Essai'})); attend(disponible('D_FERIES'), 1_000_000)


@cas('TST-BUD-201-04', 'Dépense imputée sur une ligne de recette : refus')
def _():
    r = visa('AGENT', A, 'DA-2027-0005', imput(('R_BOVINS', 100_000))); r = r if not r.ok else sb().post(f"/budget/visas/{r['id']}/viser"); vrai(r.statut in (400, 409) and 'recette' in r.message.lower(), str(r))


@cas('TST-BUD-201-05', "Règle des quatre yeux : l'auteur de la demande ne la vise pas")
def _():
    v = reussi(visa('AGENT', A, 'DA-2027-0006', imput(('D_MATERIEL', 100_000)))); r = c('AGENT').post(f"/budget/visas/{v['id']}/viser"); vrai(r.statut in (403, 409) and r.message, str(r)); attend(situation('D_MATERIEL')[1], 0)


@cas('TST-BUD-201-06', 'Montant nul, négatif, décimal ou absent, ligne inconnue, objet ou référence vides, pièce manquante : refus')
def _():
    for m in (0, -5, 10.5, None): refus(visa('AGENT', A, 'DA-X', [{'ligneId': ligne('D_MATERIEL'), 'montant': m}]), 400)
    vrai(visa('AGENT', A, 'DA-X', [{'ligneId': '00000000-0000-0000-0000-0000000000ff', 'montant': 5}]).statut in (400, 404), 'ligne inconnue'); refus(visa('AGENT', A, 'DA-X', []), 400)
    refus(visa('AGENT', A, ' ', imput(('D_MATERIEL', 5))), 400); refus(visa('AGENT', A, 'DA-X', imput(('D_MATERIEL', 5)), objet=''), 400); refus(visa('AGENT', A, 'DA-X', imput(('D_MATERIEL', 5)), piece=False), 400); refus(visa('AGENT', 'AUTRE', 'DA-X', imput(('D_MATERIEL', 5))), 400)


@cas('TST-BUD-201-07', 'La même demande présentée deux fois ne met pas le crédit de côté deux fois')
def _():
    refus(visa('AGENT', A, 'DA-2027-0001', imput(('VACCINS', 2_400_000)), objet='Vaccins'), 409, V1['numero'], 'PIECE_DEJA_PRESENTEE'); attend(situation('VACCINS')[1], 2_400_000)


@cas('TST-BUD-201-08', 'Même ligne citée deux fois : le contrôle porte sur la somme')
def _():
    r = visa('AGENT', A, 'DA-2027-0008', imput(('D_FERIES', 600_000), ('D_FERIES', 600_000)))
    if r.ok: r = sb().post(f"/budget/visas/{r['id']}/viser")
    vrai(r.statut in (400, 409), str(r)); attend(situation('D_FERIES')[1], 0)


@cas('TST-BUD-201-09', 'Refus motivé du visa : le motif est obligatoire, le crédit ne bouge pas')
def _():
    v = reussi(visa('AGENT', A, 'DA-2027-0009', imput(('D_MATERIEL', 100_000)))); refus(sb().post(f"/budget/visas/{v['id']}/refuser", {'motif': ''}), 400); r = reussi(sb().post(f"/budget/visas/{v['id']}/refuser", {'motif': 'Besoin non justifié'})); attend((r['etat'], r['motif']), ('REFUSE', 'Besoin non justifié')); refus(sb().post(f"/budget/visas/{v['id']}/viser"), 409)


@cas('TST-BUD-202-01', 'Demande abandonnée par son auteur : libération enregistrée, le disponible remonte', 'H-19')
def _():
    refus(c('AGENT').post(f"/budget/visas/{V1['id']}/abandonner", {'motif': ' '}), 400); attend(reussi(c('AGENT').post(f"/budget/visas/{V1['id']}/abandonner", {'motif': 'Besoin couvert'}))['etat'], 'LIBERE')
    attend((situation('VACCINS')[1], disponible('VACCINS')), (0, 10_000_000)); m = reussi(sb().get(f"/budget/lignes/{ligne('VACCINS')}/mouvements")).contenu; attend((m[0]['type'], abs(m[0]['montant'])), ('LIBERATION', 2_400_000))
    vrai(not c('AGENT').post(f"/budget/visas/{V1['id']}/abandonner", {'motif': 'x'}).ok, 'seconde libération'); attend(disponible('VACCINS'), 10_000_000)


@cas('TST-BUD-202-02', "Rejet par l'ordonnateur de l'unité : le DUO peut libérer une demande visée de son ranch")
def _():
    v = vise('CSAFC', 'DA-2027-0010', imput(('VACCINS', 500_000)), demandeur='AGENT'); r = duo().post(f"/budget/visas/{v['id']}/liberer", {'motif': 'Rejetée'}); etat = r.statut
    if not r.ok: reussi(sb().post(f"/budget/visas/{v['id']}/liberer", {'motif': 'Rejetée'}))
    attend(disponible('VACCINS'), 10_000_000); attend(etat, 200, 'libération par le DUO')


@cas('TST-BUD-202-03', 'Mises de côté de plus de 60 jours : la liste donne les demandes concernées et leur demandeur')
def _():
    v = vise('CSAFC', 'DA-2027-0011', imput(('VACCINS', 300_000)), demandeur='AGENT'); q = dict(etat='VISE', plusDeJours=60)
    horloge('2027-04-02'); avant = [x['referencePiece'] for x in reussi(sb().get('/budget/visas', **q)).contenu]; horloge('2027-04-04'); apres = reussi(sb().get('/budget/visas', **q)).contenu; horloge('2027-02-01')
    attend(avant, [], 'au 60e jour'); attend([(x['referencePiece'], bool(x['demandeurNom'])) for x in apres], [('DA-2027-0011', True)], 'au 62e jour'); reussi(sb().post(f"/budget/visas/{v['id']}/liberer", {'motif': 'Ancienne'}))


# ═══ Bons d'engagement ═══════════════════════════════════════════════════════
@cas('TST-BUD-203-01', 'Offre inférieure : la mise de côté est consommée, 100 000 redeviennent disponibles, numéro BE-2027-…', 'H-08')
def _():
    v = vise('CSAFC', 'DA-2027-0020', imput(('VACCINS', 2_400_000)), demandeur='AGENT'); r = reussi(engager('CSAFC', {'visaId': v['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput(('VACCINS', 2_300_000))}))
    attend(situation('VACCINS'), (10_000_000, 0, 2_300_000, 0, 0, 0, 7_700_000)); globals()['BE1'] = be(r); globals()['VX'] = v; n = r['engagement']['numero']; vrai(n.startswith('BE-2027-') and 'NDOKAYO' in n and n.endswith('0001'), n); attend(sb().get('/budget/visas/' + v['id'])['etat'], 'CONSOMME')


@cas('TST-BUD-203-02', 'Offre supérieure, crédit suffisant : engagé 2 600 000 et le disponible suit')
def _():
    d = disponible('VACCINS'); v = vise('CSAFC', 'DA-2027-0021', imput(('VACCINS', 2_400_000)), demandeur='AGENT'); r = reussi(engager('CSAFC', {'visaId': v['id'], 'beneficiaire': 'B', 'imputations': imput(('VACCINS', 2_600_000))})); attend(disponible('VACCINS'), d - 2_600_000)
    vrai(r['engagement']['numero'].endswith('0002'), r['engagement']['numero']); reussi(annuler('DUO', be(r)))


@cas('TST-BUD-203-03', 'Offre supérieure, crédit insuffisant : 409 « il manque 300 000 », la mise de côté reste')
def _():
    d = disponible('VACCINS'); p = vise('CSAFC', 'DA-2027-0022', imput(('VACCINS', d - 2_700_000)), demandeur='AGENT'); v = vise('CSAFC', 'DA-2027-0023', imput(('VACCINS', 2_400_000)), demandeur='AGENT'); attend(disponible('VACCINS'), 300_000)
    r = refus(engager('CSAFC', {'visaId': v['id'], 'beneficiaire': 'B', 'imputations': imput(('VACCINS', 3_000_000))}), 409); vrai('300 000' in r.message.replace('\u202f', ' ').replace('\xa0', ' '), r.message); attend(situation('VACCINS')[1], d - 300_000, 'mis de côté'); [reussi(sb().post(f"/budget/visas/{x['id']}/liberer", {'motif': 'x'})) for x in (p, v)]


@cas('TST-BUD-203-04', "Un visa ne sert qu'une fois ; un visa refusé ou libéré ne s'engage pas ; le numéro envoyé est ignoré")
def _():
    refus(engager('CSAFC', {'visaId': VX['id'], 'beneficiaire': 'B', 'imputations': imput(('VACCINS', 1000))}), 409); refus(engager('CSAFC', {'visaId': V1['id'], 'beneficiaire': 'B', 'imputations': imput(('VACCINS', 1000))}), 409)
    v = vise('CSAFC', 'DA-2027-0024', imput(('VACCINS', 100_000)), demandeur='AGENT'); r = reussi(engager('CSAFC', {'visaId': v['id'], 'beneficiaire': 'B', 'numero': 'BE-FAUX', 'imputations': imput(('VACCINS', 100_000))})); vrai(r['engagement']['numero'].endswith('0003'), 'numéro : ' + r['engagement']['numero']); reussi(annuler('DUO', be(r)))


@cas('TST-BUD-203-05', "L'engagement reste sur les lignes visées : une autre ligne ou une autre structure est refusée")
def _():
    v = vise('CSAFC', 'DA-2027-0025', imput(('VACCINS', 100_000)), demandeur='AGENT'); d = disponible('R_MATERIEL')
    for l in ('A_MATERIEL', 'D_MATERIEL'):
        r = engager('CSB', {'visaId': v['id'], 'beneficiaire': 'B', 'imputations': imput((l, 100_000))}); vrai(not r.ok, f'engagé sur {l} : {r}')
    reussi(sb().post(f"/budget/visas/{v['id']}/liberer", {'motif': 'x'})); controler_les_montants()


@cas('TST-BUD-204-01', 'Bail de 6 000 000 sur deux lignes : une seule opération, chaque ligne contrôlée', 'H-09')
def _():
    r = reussi(direct('CSB', 'BAIL-2027-01', [('D_ENTRETIEN', 4_000_000), ('D_MISSION', 2_000_000)])); globals()['BAIL'] = be(r); attend((situation('D_ENTRETIEN')[2], situation('D_MISSION')[2]), (4_000_000, 2_000_000))
    attend(un(f"select count(distinct operation_id) from budget_mouvement m join budget_operation o on o.id=m.operation_id where m.ligne_id in ('{ligne('D_ENTRETIEN')}','{ligne('D_MISSION')}') and m.type='ENGAGEMENT'"), '1', 'opérations')


@cas('TST-BUD-204-02', "Une des deux lignes n'a pas le crédit : aucune n'est engagée")
def _():
    a, b = situation('D_ENTRETIEN'), situation('D_FERIES'); r = refus(direct('CSB', 'BAIL-2027-02', [('D_ENTRETIEN', 1_000_000), ('D_FERIES', 1_000_001)]), 409); attend((situation('D_ENTRETIEN'), situation('D_FERIES')), (a, b)); vrai('details' in r.json, 'détails du refus absents')


@cas('TST-BUD-204-03', "Pièce d'origine obligatoire ; bénéficiaire, objet et référence aussi")
def _():
    refus(direct('CSB', 'BAIL-2027-03', [('D_MISSION', 1000)], piece=False), 400); refus(direct('CSB', '', [('D_MISSION', 1000)]), 400); refus(direct('CSB', 'BAIL-2027-03', [('D_MISSION', 1000)], benef=''), 400); refus(direct('CSB', 'BAIL-2027-03', [('D_MISSION', 1000)], objet=''), 400); refus(direct('CSB', 'BAIL-2027-03', []), 400)


@cas('TST-BUD-204-04', "Une acquisition ne s'engage pas sans visa : seuls contrats, baux, conventions et décisions s'engagent directement")
def _():
    for t in (A, 'MISSION', 'REPARATION_VEHICULE', 'ETUDE'): r = direct('CSB', f'DIR-{t}', [('D_MATERIEL', 600_000)], t); vrai(r.statut in (400, 409), f'{t} engagé sans visa : {r}')


@cas('TST-BUD-204-05', 'La même pièce engagée deux fois est refusée')
def _(): refus(direct('CSB', 'BAIL-2027-01', [('D_ENTRETIEN', 4_000_000), ('D_MISSION', 2_000_000)]), 409, code='PIECE_DEJA_ENGAGEE'); attend(situation('D_ENTRETIEN')[2], 4_000_000)


# ─── Tranches, pièces, contrôles ─────────────────────────────────────────────
@cas('TST-BUD-205-01', 'Support selon le montant : 60 000, 300 000, 2 300 000, 20 000 000, 80 000 000 et toutes les limites')
def _():
    s = structure('DG')
    for m, t, sup in ((300_000, 'TROIS_PRO_FORMA', 'BON_ENGAGEMENT'), (100_000, 'TROIS_PRO_FORMA', 'BON_ENGAGEMENT'), (499_999, 'TROIS_PRO_FORMA', 'BON_ENGAGEMENT'), (500_000, 'BON_COMMANDE', 'BON_COMMANDE'), (2_300_000, 'BON_COMMANDE', 'BON_COMMANDE'), (14_999_999, 'BON_COMMANDE', 'BON_COMMANDE'), (15_000_000, 'LETTRE_COMMANDE', 'LETTRE_COMMANDE'), (49_999_999, 'LETTRE_COMMANDE', 'LETTRE_COMMANDE'), (50_000_000, 'MARCHE', 'MARCHE'), (80_000_000, 'MARCHE', 'MARCHE')):
        r = reussi(sb().get('/budget/engagements/regles', typeDepense=A, structureId=s, montant=m)); attend((r['tranche'], r['support']), (t, sup), str(m))


@cas('TST-BUD-205-02', "Acquisition de moins de 100 000 : pas de bon d'engagement, règlement par la caisse B", 'H-16')
def _():
    refus(visa('AGENT', A, 'DA-2027-0030', imput(('D_MATERIEL', 99_999))), 400, 'caisse B'); r = reussi(visa('AGENT', A, 'DA-2027-0030', imput(('D_MATERIEL', 100_000)))); reussi(c('AGENT').post(f"/budget/visas/{r['id']}/abandonner", {'motif': 'x'}))


@cas('TST-BUD-205-03', 'Pièces exigées pour 2 300 000 à la Direction Générale : les six de la procédure, dont trois pro forma')
def _():
    r = reussi(sb().get('/budget/engagements/regles', typeDepense=A, structureId=structure('DG'), montant=2_300_000)); p = {x['type']: x['nombre'] for x in r.get('pieces') or r.get('piecesExigees')}
    attend({k: p.get(k) for k in ('EXPRESSION_BESOIN', 'ATTESTATION_CARENCE', 'DEMANDE_ACQUISITION', 'PRO_FORMA', 'RAPPORT_COMITE_SELECTION', 'DOSSIER_FISCAL')}, dict(EXPRESSION_BESOIN=1, ATTESTATION_CARENCE=1, DEMANDE_ACQUISITION=1, PRO_FORMA=3, RAPPORT_COMITE_SELECTION=1, DOSSIER_FISCAL=1))


@cas('TST-BUD-205-04', "Le BE ne part pas à la signature tant qu'une pièce manque : la pièce est nommée ; transmission retirée si une pièce est retirée")
def _():
    r = refus(csafc().post(f'/budget/engagements/{BE1}/transmettre'), 409); vrai('pro forma' in json.dumps(r.json, ensure_ascii=False).lower(), str(r)); completer('CSAFC', BE1); d = E(BE1, 'CSAFC'); attend(d['obstacles'], []); p = [x for x in d['pieces'] if x['type'] == 'PRO_FORMA'][0]
    reussi(csafc().delete(f"/budget/engagements/{BE1}/pieces/{p['id']}")); vrai(E(BE1, 'CSAFC')['obstacles'], 'pièce retirée sans obstacle'); refus(csafc().post(f'/budget/engagements/{BE1}/transmettre'), 409); completer('CSAFC', BE1)


@cas('TST-BUD-205-05', 'Lettre commande demandée par le ranch : circuit de la Direction Générale ; 14 999 999 reste au DUO', 'H-14')
def _():
    f = lambda m: reussi(sb().get('/budget/engagements/regles', typeDepense=A, structureId=structure('RANCH_NDOKAYO'), montant=m)); a, b = f(14_999_999), f(20_000_000); attend(b['circuit'], f(15_000_000)['circuit']); vrai(a['circuit'] != b['circuit'] and 'DIRECTION' in b['circuit'], f"{a['circuit']} / {b['circuit']}")


@cas('TST-BUD-206-01', "Contrôle a priori : la transmission exige chaque point coché ; le contrôle est tracé")
def _():
    v = vise('CSB', 'DA-2027-0031', imput(('D_MATERIEL', 2_300_000)), demandeur='AGENT'); i = be(reussi(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'B', 'imputations': imput(('D_MATERIEL', 2_300_000))}))); globals()['BE2'] = i; completer('CSB', i, controles=False); d = E(i); attend(len(d['controles']), 6, 'points de contrôle')
    refus(sb().post(f'/budget/engagements/{i}/transmettre'), 409); reussi(sb().put(f'/budget/engagements/{i}/controles', {'pointsVerifies': [x['id'] for x in d['controles'][:-1]]})); refus(sb().post(f'/budget/engagements/{i}/transmettre'), 409)
    reussi(sb().put(f'/budget/engagements/{i}/controles', {'pointsVerifies': [x['id'] for x in d['controles']]})); vrai(all(x.get('controleParNom') or x.get('controlePar') for x in E(i)['controles']), str(E(i)['controles'][0])); r = reussi(sb().post(f'/budget/engagements/{i}/transmettre')); attend(r['engagement']['etat'], 'EN_SIGNATURE')


@cas('TST-BUD-206-02', 'Point ajouté à la liste des missions : les missions suivantes l\'affichent, pas les bons déjà établis')
def _():
    v = vise('CSB', 'OM-2027-01', imput(('D_MISSION', 200_000)), 'MISSION', demandeur='AGENT'); a = be(reussi(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'Agent en mission', 'imputations': imput(('D_MISSION', 200_000))})))
    r = sb().post('/budget/points-controle/init_create', {'typeDepense': 'MISSION', 'libelle': 'Visa du chef de service'}); soumis(r)
    v = vise('CSB', 'OM-2027-02', imput(('D_MISSION', 200_000)), 'MISSION', demandeur='AGENT'); b = be(reussi(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'Agent en mission', 'imputations': imput(('D_MISSION', 200_000))})))
    vrai('Visa du chef de service' in [x['libelle'] for x in E(b)['controles']], 'nouveau point absent'); vrai('Visa du chef de service' not in [x['libelle'] for x in E(a)['controles']], 'point ajouté à un bon déjà établi'); [reussi(annuler('CSB', x)) for x in (a, b)]


# ─── Signatures ──────────────────────────────────────────────────────────────
@cas('TST-BUD-207-01', "Ordre imposé : le BE n'est que chez la SDFBM ; DAF et DG ne peuvent ni le voir en attente ni le signer", 'H-12')
def _():
    dans = lambda r: BE2 in [x['id'] for x in reussi(c(r).get('/budget/engagements/a_signer')).json]; attend((dans('SDFBM'), dans('DAF'), dans('DG')), (True, False, False))
    for r in ('DAF', 'DG', 'CSB', 'DUO'): x = c(r).post(f'/budget/engagements/{BE2}/signer'); vrai(x.statut in (403, 404, 409), f'{r} : {x}')


@cas('TST-BUD-207-02', 'Circuit complet SDFBM, DAF, DG : signé, chaque visa tracé (auteur, date et heure)', 'H-12, H-13')
def _():
    signer(BE2, DGC); d = E(BE2); attend(d['engagement']['etat'], 'SIGNE'); s = d['signatures']; attend([x['etape'] for x in s], ['SERVICE', *DGC], 'étapes'); vrai(all(x.get('acteurNom') and x.get('le') for x in s), str(s[0])); vrai(d['engagement']['signeLe'], 'date de signature')


@cas('TST-BUD-207-03', 'BE signé : ni correction, ni retrait de pièce, ni contrôle, ni nouvelle signature ; le document signé peut être joint', 'H-13')
def _():
    p = E(BE2)['pieces'][0]['id']; refus(sb().put(f'/budget/engagements/{BE2}', {'objet': 'Autre', 'beneficiaire': 'Autre'}), 409); refus(sb().delete(f'/budget/engagements/{BE2}/pieces/{p}'), 409); refus(sb().put(f'/budget/engagements/{BE2}/controles', {'pointsVerifies': []}), 409); vrai(not c('DG').post(f'/budget/engagements/{BE2}/signer').ok, 'seconde signature')
    reussi(sb().envoyer(f'/budget/engagements/{BE2}/pieces?type=BON_SIGNE', {}, [('document', 'signe.pdf', pdf())]))


@cas('TST-BUD-207-04', "Une personne, une étape : l'intérimaire de la SDFBM qui occupe aussi le poste de DAF ne vise pas les deux")
def _():
    i = be(reussi(direct('AGENT', 'CONV-2027-01', [('D_MATERIEL', 700_000)]))); completer('AGENT', i); reussi(c('AGENT').post(f'/budget/engagements/{i}/transmettre')); globals()['BE3'] = i
    e = un(f"select e.id from rh_employes e join utilisateurs u on u.id=e.utilisateur_id where u.username='{c('SDFBM').identifiant}'"); p = poste_id('POSTE_DIRECTEUR_DAF'); reussi(c('SDFBM').post(f'/budget/engagements/{i}/signer'))
    cols = "id,employe_id,poste_id,type_affectation,statut,date_debut,date_fin"; psql(f"insert into affectations_postes ({cols}) values (gen_random_uuid(),'{e}','{p}','INTERIMAIRE','ACTIF','2026-01-01','2028-12-31')")
    subprocess.run(['docker', 'exec', 'campagne-redis', 'redis-cli', '-a', env('REDIS_PASSWORD'), 'flushall'], capture_output=True); r = c('SDFBM').post(f'/budget/engagements/{i}/signer'); psql(f"delete from affectations_postes where employe_id='{e}' and poste_id='{p}'")
    subprocess.run(['docker', 'exec', 'campagne-redis', 'redis-cli', '-a', env('REDIS_PASSWORD'), 'flushall'], capture_output=True); vrai(r.statut in (403, 409), f'deux étapes par la même personne : {r}'); attend(E(i)['engagement']['etape'], 'DAF')


@cas('TST-BUD-209-01', 'Refus motivé de la DAF : retour au SB à l\'état « établi » avec le motif, le crédit reste engagé', 'H-12')
def _():
    d = disponible('D_MATERIEL'); refus(c('DAF').post(f'/budget/engagements/{BE3}/refuser', {'motif': ''}), 400); attend(E(BE3)['engagement']['etat'], 'EN_SIGNATURE'); reussi(c('DAF').post(f'/budget/engagements/{BE3}/refuser', {'motif': 'Pro forma périmée'}))
    x = E(BE3); attend((x['engagement']['etat'], x['motifRefus']), ('ETABLI', 'Pro forma périmée')); attend(disponible('D_MATERIEL'), d)


@cas('TST-BUD-209-02', 'BE corrigé puis transmis de nouveau : le circuit repart de la SDFBM')
def _():
    reussi(c('AGENT').put(f'/budget/engagements/{BE3}', {'objet': 'Convention corrigée', 'beneficiaire': 'Prestataire B'})); completer('AGENT', BE3); r = reussi(c('AGENT').post(f'/budget/engagements/{BE3}/transmettre')); attend(r['engagement']['etape'], 'SDFBM'); signer(BE3, DGC); attend(E1(BE3)['etat'], 'SIGNE')


@cas('TST-BUD-208-01', 'Unité : le DUO signe le BE établi par le CSAFC ; BE et bon de commande signés', 'H-14')
def _():
    r = reussi(csafc().post(f'/budget/engagements/{BE1}/transmettre')); vrai(BE1 in [x['id'] for x in duo().get('/budget/engagements/a_signer').json], 'absent de la boîte du DUO'); signer(BE1, ['DUO']); d = E(BE1, 'DUO'); attend(d['engagement']['etat'], 'SIGNE'); vrai(d['bonCommande'] and d['bonCommande']['signeLe'], f"bon de commande : {d['bonCommande']}")


@cas('TST-BUD-208-02', "DUO d'une autre unité : le BE est invisible et non signable")
def _():
    vrai(BE1 not in [x['id'] for x in reussi(c('DUO2').get('/budget/engagements', size=100)).contenu], 'visible dans la liste')
    for m, u, b in (('GET', '', None), ('POST', '/signer', None), ('POST', '/annuler', {'motif': 'x'}), ('GET', '/document', None)): vrai(c('DUO2').appeler(m, f'/budget/engagements/{BE1}{u}', b).statut in (403, 404), f'{m} {u} accessible')


@cas('TST-BUD-208-03', "Le CSAFC qui a établi le BE ne peut pas le signer ; le SB établit pour la DG, il ne signe pas")
def _(): r = csafc().post(f'/budget/engagements/{BE1}/signer'); vrai(r.statut in (403, 409), str(r)); refus(sb().post(f'/budget/engagements/{BAIL}/signer'), 403)


def texte_pdf(b):
    import pypdf; return ' '.join(p.extract_text() for p in pypdf.PdfReader(io.BytesIO(b)).pages).replace('\u202f', ' ').replace('\xa0', ' ')


@cas('TST-BUD-210-01', 'BE signé édité : numéro, exercice, structure, lignes, montant, bénéficiaire, objet, visas et signature ; archivé dans la GED', 'H-02, H-08')
def _():
    d = E(BE2); t = texte_pdf(reussi(sb().get(f'/budget/engagements/{BE2}/document')).brut); e = d['engagement']; vrai(all(x in t for x in (e['numero'], '2027', '2 300 000', e['beneficiaire'], e['objet'])), t[:600]); vrai('PROJET' not in t.upper().replace('PROJET ÉLEVAGE', ''), 'marqué projet')
    n = un(f"select document_id from budget_engagement where id='{BE2}'"); vrai(n and n != 'None', 'non archivé dans la GED')


@cas('TST-BUD-210-02', 'BE non signé : seul un aperçu marqué « projet » est produit')
def _(): t = texte_pdf(reussi(sb().get(f'/budget/engagements/{BAIL}/document')).brut); vrai('PROJET' in t.upper(), t[:300])


@cas('TST-BUD-211-01', 'Bon de commande généré à la signature d\'un BE de 2 300 000 et visible au Service des Marchés ; éditable')
def _():
    b = E(BE2)['bonCommande']; vrai(b and b['signeLe'] and b['echeance'], str(b)); vrai(BE2 in [x['engagementId'] for x in reussi(c('MARCHES').get('/budget/bons-commande', size=100)).contenu], 'absent du module Marchés'); vrai(b['numero'] in texte_pdf(reussi(sb().get(f'/budget/engagements/{BE2}/bon_commande/document')).brut), 'numéro absent du PDF')


@cas('TST-BUD-211-02', 'Limites du bon de commande : aucun à 499 999, un à 500 000')
def _():
    for m, att in ((499_999, False), (500_000, True)): v = vise('CSB', f'DA-BC-{m}', imput(('D_MATERIEL', m)), demandeur='AGENT'); i = signe('CSB', {'visaId': v['id'], 'beneficiaire': 'B', 'imputations': imput(('D_MATERIEL', m))}, DGC); attend(bool(E(i)['bonCommande']), att, str(m))


# ─── Annulation, liquidation, paiement ───────────────────────────────────────
@cas('TST-BUD-214-01', 'Liquidation totale : liquidé 2 300 000, disponible inchangé, transmise à la Comptabilité et à la Trésorerie', 'H-10')
def _():
    d = disponible('VACCINS'); r = reussi(liquider('DUO', BE1, imput(('VACCINS', 2_300_000)), 'F-001', True, ('facture', 'serviceFait', 'pvReception'))); globals()['LQ1'] = r['id']; attend((situation('VACCINS')[3], disponible('VACCINS'), E1(BE1, 'DUO')['etat']), (2_300_000, d, 'LIQUIDE'))
    vrai(r['id'] in [x['id'] for x in reussi(c('TRESORERIE').get('/budget/liquidations', aPayer='true', size=100)).contenu], 'absente de la liste à payer')


@cas('TST-BUD-214-02', 'Liquidation partielle 1 500 000 puis définitive 700 000 : liquidé 2 200 000, reliquat 100 000 désengagé', 'H-10')
def _():
    d = disponible('D_MATERIEL'); p = ('facture', 'serviceFait', 'pvReception'); reussi(liquider('DG', BE2, imput(('D_MATERIEL', 1_500_000)), 'F-010', False, p)); attend(E1(BE2)['etat'], 'LIQUIDE_PARTIELLEMENT'); reussi(liquider('DG', BE2, imput(('D_MATERIEL', 700_000)), 'F-011', True, p))
    e = E1(BE2); attend((e['montantLiquide'], e['montantNet'], e['etat']), (2_200_000, 2_200_000, 'LIQUIDE')); attend(disponible('D_MATERIEL'), d + 100_000); controler_les_montants(); refus(liquider('DG', BE2, imput(('D_MATERIEL', 1)), 'F-012', False, p), 409)


@cas('TST-BUD-214-03', 'BE non signé : liquidation refusée')
def _(): refus(liquider('DG', BAIL, imput(('D_ENTRETIEN', 1000)), 'F-020', False, ('facture', 'serviceFait', 'pvReception')), 409)


@cas('TST-BUD-214-04', 'Sans procès-verbal, sans facture ou sans service fait : refus, la pièce manquante est nommée')
def _():
    i = achat_ranch('DA-2027-0040', 600_000); globals()['BE4'] = i; toutes = {'facture': 'facture', 'serviceFait': 'service', 'pvReception': 'réception'}
    for k, mot in toutes.items(): r = liquider('DUO', i, imput(('VACCINS', 600_000)), 'F-021', True, [x for x in toutes if x != k]); vrai(r.statut in (400, 409) and mot in json.dumps(r.json, ensure_ascii=False).lower(), f'sans {k} : {r}')
    attend(situation('VACCINS')[3], 2_300_000, 'liquidé')


@cas('TST-BUD-214-05', 'Facture déjà liquidée, facture future, montant nul ou décimal, liquidation par le CSAFC : refus')
def _():
    p = ('facture', 'serviceFait', 'pvReception'); im = imput(('VACCINS', 100_000)); refus(liquider('CSAFC', BE4, im, 'F-022', False, p), 403); refus(liquider('DUO', BE4, im, 'F-022', False, p, date='2027-06-01'), 400)
    for m in (0, 10.5, -1): refus(liquider('DUO', BE4, [{'ligneId': ligne('VACCINS'), 'montant': m}], 'F-022', False, p, montant=100), 400)
    reussi(liquider('DUO', BE4, im, 'F-022', False, p)); r = liquider('DUO', BE4, im, 'F-022', False, p); vrai(not r.ok, f'même facture liquidée deux fois : {r}'); attend(situation('VACCINS')[3], 2_400_000)


@cas('TST-BUD-215-01', 'Facture de 2 450 000 sur un BE de 2 300 000 : liquidé 2 300 000, complément de 150 000 par le même circuit, puis solde liquidé', 'H-18')
def _():
    i = achat_ranch('DA-2027-0041', 2_300_000); l0 = situation('VACCINS')[3]; r = reussi(liquider('DUO', i, imput(('VACCINS', 2_300_000)), 'F-030', True, ('facture', 'serviceFait', 'pvReception'), montant=2_450_000)); attend((r['montant'], r['montantEnAttente'], r['complementAEtablir']), (2_300_000, 150_000, True)); attend(situation('VACCINS')[3], l0 + 2_300_000)
    k = reussi(csafc().post(f"/budget/liquidations/{r['id']}/complement", {'imputations': imput(('VACCINS', 150_000))})); j = be(k); attend((k['engagement']['montant'], k['engagement']['engagementInitialId'], k['circuit']), (150_000, i, E(i, 'DUO')['circuit'])); completer('CSAFC', j); reussi(csafc().post(f'/budget/engagements/{j}/transmettre')); signer(j, ['DUO'])
    attend(situation('VACCINS')[3], l0 + 2_450_000, 'solde liquidé une fois le complément signé'); controler_les_montants()


@cas('TST-BUD-215-02', "Écart non couvert : complément refusé (409), la facture reste en attente avec son motif", 'H-18')
def _():
    i = achat_ranch('DA-2027-0042', 1_000_000, l='R_MATERIEL'); b = vise('CSAFC', 'DA-2027-0043', imput(('R_MATERIEL', 2_950_000)), demandeur='AGENT'); attend(disponible('R_MATERIEL'), 50_000)
    r = reussi(liquider('DUO', i, imput(('R_MATERIEL', 1_000_000)), 'F-031', True, ('facture', 'serviceFait', 'pvReception'), montant=1_150_000)); refus(csafc().post(f"/budget/liquidations/{r['id']}/complement", {'imputations': imput(('R_MATERIEL', 150_000))}), 409)
    x = [y for y in reussi(sb().get('/budget/liquidations', engagementId=i)).contenu if y['id'] == r['id']][0]; vrai('insuffisant' in (x['motifAttente'] or '').lower(), str(x)); attend(x['montantEnAttente'], 150_000)


@cas('TST-BUD-216-01', 'Paiement de 2 300 000 : ligne « payé », reste à payer 0, BE payé')
def _():
    n = E1(BE1, 'DUO')['numero']; reussi(payer('TRESORERIE', n, 2_300_000, 'VIR-001')); attend(situation('VACCINS')[4], 2_300_000); e = E1(BE1, 'DUO'); attend((e['resteAPayer'], e['etat']), (0, 'PAYE'))


@cas('TST-BUD-216-02', 'Même paiement renvoyé : pris en compte une fois ; même clé et autre montant : refus')
def _(): n = E1(BE1, 'DUO')['numero']; reussi(payer('TRESORERIE', n, 2_300_000, 'VIR-001')); attend(situation('VACCINS')[4], 2_300_000); vrai(not payer('TRESORERIE', n, 5, 'VIR-001').ok, 'clé réutilisée pour un autre montant')


@cas('TST-BUD-216-03', 'Paiement supérieur au liquidé : refusé et signalé au chef du budget')
def _():
    n = E1(BE2)['numero']; refus(payer('TRESORERIE', n, 2_200_001, 'VIR-002'), 409); a = reussi(sb().get('/budget/anomalies')).contenu; vrai(any(n in json.dumps(x, ensure_ascii=False) for x in a), f'non signalé : {a[:1]}'); reussi(payer('TRESORERIE', n, 1_000_000, 'VIR-003')); refus(payer('TRESORERIE', n, 1_200_001, 'VIR-004'), 409); attend(E1(BE2)['resteAPayer'], 1_200_000)


@cas('TST-BUD-216-04', 'BE inconnu, montant décimal, mode inconnu, paiement par un autre rôle : refus')
def _():
    n = E1(BE2)['numero']; refus(payer('TRESORERIE', 'BE-2027-X-1', 5, 'VIR-X'), 404); refus(payer('TRESORERIE', n, 10.5, 'VIR-X'), 400); refus(payer('TRESORERIE', n, 5, 'VIR-X', mode='TROC'), 400)
    for r in ('CSB', 'DG', 'DUO', 'CSAFC', 'LECTEUR'): refus(payer(r, n, 5, 'VIR-X'), 403)


@cas('TST-BUD-213-01', "Annulation d'un BE signé non liquidé : désengagement, état « annulé », BE consultable", 'H-10')
def _():
    d = disponible('VEAUX'); i = achat_ranch('DA-2027-0050', 700_000, l='VEAUX'); refus(annuler('DUO', i, ' '), 400); reussi(annuler('DUO', i, 'Fournisseur défaillant')); x = E(i, 'DUO'); attend((x['engagement']['etat'], x['motifAnnulation'], disponible('VEAUX')), ('ANNULE', 'Fournisseur défaillant', d)); vrai(not annuler('DUO', i).ok, 'double annulation'); attend(disponible('VEAUX'), d); controler_les_montants()


@cas('TST-BUD-213-02', 'BE entièrement liquidé ou payé : annulation refusée')
def _(): refus(annuler('DG', BE2), 409); refus(annuler('DUO', BE1), 409)


@cas('TST-BUD-213-03', 'Réduction : le crédit rendu redevient disponible ; jamais sous le liquidé', 'H-10')
def _():
    i = achat_ranch('DA-2027-0051', 1_000_000, l='VEAUX'); d = disponible('VEAUX'); u = f'/budget/engagements/{i}/reduire'; reussi(sb().post(u, {'imputations': imput(('VEAUX', 300_000)), 'motif': 'Quantité revue'})); attend((disponible('VEAUX'), E1(i)['montantNet']), (d + 300_000, 700_000))
    reussi(liquider('DUO', i, imput(('VEAUX', 500_000)), 'F-051', False, ('facture', 'serviceFait', 'pvReception'))); refus(sb().post(u, {'imputations': imput(('VEAUX', 200_001)), 'motif': 'Trop'}), 409); refus(sb().post(u, {'imputations': imput(('VEAUX', 1)), 'motif': ''}), 400); reussi(sb().post(u, {'imputations': imput(('VEAUX', 200_000)), 'motif': 'Solde'})); controler_les_montants()


@cas('TST-BUD-213-04', 'Bon de commande expiré : mise en demeure possible après trois mois, annulation après quinze jours, BE désengagé', 'H-10')
def _():
    i = achat_ranch('DA-2027-0052', 800_000, l='VEAUX'); b = E(i, 'DUO')['bonCommande']; d = disponible('VEAUX'); m = c('MARCHES'); u = f"/budget/bons-commande/{b['id']}"; attend(b['echeance'][:10], '2027-05-01', 'échéance'); refus(m.post(u + '/mettre_en_demeure'), 409); horloge('2027-05-02'); reussi(m.post(u + '/mettre_en_demeure'))
    refus(m.post(u + '/annuler', {'motif': 'Non livré'}), 409); horloge('2027-05-16'); r1 = m.post(u + '/annuler', {'motif': 'Non livré'}).statut; horloge('2027-05-18'); r = m.post(u + '/annuler', {'motif': 'Non livré'}) if r1 != 200 else None; horloge('2027-02-01'); vrai(r1 == 409 and r.ok, f'annulation le 14e jour : {r1}, après le 15e : {r}'); attend((disponible('VEAUX'), E1(i, 'DUO')['etat']), (d + 800_000, 'ANNULE'))


if __name__ == '__main__': jouer('C', 'Dépenses')
