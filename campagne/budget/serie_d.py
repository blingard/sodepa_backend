"""Série D — Branchements : demande d'acquisition, attribution, réception, comptabilité (US-BUD-240 à 243).

US-BUD-240 (port interne, sans route) est couverte par ExecutionBudgetaireIntegrationTest ; ici, ses effets passent par les Achats.
"""
from depenses import *

RANCH = lambda: unite_id('RANCH_NDOKAYO')
_n = iter(range(1, 99))
def corps_besoin(ligne_id, montant, **plus): return {'uniteOrganisationnelleId': RANCH(), 'structureNom': 'Ranch', 'motif': 'Vaccins de la campagne', 'ligneBudgetaireId': ligne_id, 'lignes': [{'designation': f'Vaccin, lot {next(_n)}', 'quantite': 1, 'prixUnitaireEstime': montant}], **plus}
def circuit(decision='APPROUVED'):
    faits = decider('%', decision)
    vrai(faits, 'aucune tâche de validation')
    for e, qui, r in faits: vrai(r is not None and r.ok, f'{e} : décision refusée {r}')
def rejeter_au_circuit():
    """Rejette à la première étape dont le valideur en a le droit : une étape intermédiaire ne le peut pas toujours (moteur, hors budget)."""
    for _ in range(6):
        t = [x for x in decider('%', 'REJETE', 'Non prioritaire', tours=1) if x[2] is not None]
        if t and t[0][2].ok: return
        vrai(decider('%', tours=1), 'aucune tâche de validation')
    raise Ecart('personne n’a pu rejeter')
def besoin(cle, montant, valide=True):
    b = reussi(c('DUO').post('/achats/expressions-besoin', corps_besoin(ligne(cle) if cle else None, montant)))['id']
    if valide: circuit()
    return b
def lire(b): return reussi(c('DUO').get(f'/achats/expressions-besoin/{b}'))
def visa_de(b): return un(f"select id from budget_visa where reference_piece='{lire(b)['numero']}' order by demande_le desc limit 1")
def viser(b, role='CSAFC'): return c(role).post(f'/budget/visas/{visa_de(b)}/viser')
def fournisseur():
    q = "select id from achat_fournisseurs where raison_sociale='Fournisseur de campagne'"
    if not psql(q): reussi(c('MARCHES').post('/achats/fournisseurs', {'raisonSociale': 'Fournisseur de campagne', 'numeroContribuable': 'M012345678901A', 'regimeFiscal': 'REGIME_REEL'})); circuit()
    return un(q)
def dossier(b, montant, objet='Vaccins anti-aphteux'):
    d = reussi(c('MARCHES').post('/achats/dossiers', {'expressionBesoinId': b, 'fournisseurId': fournisseur(), 'objet': objet, 'delaiLivraisonJours': 30,
                                                     'lignes': [{'designation': 'Vaccin anti-aphteux', 'quantite': 1, 'uniteMesure': 'lot', 'prixUnitaireHt': montant, 'tauxTva': 0}]}))['id']
    circuit(); return d
def lire_dossier(d): return reussi(c('MARCHES').get(f'/achats/dossiers/{d}'))
def propositions(role='CSAFC'): return reussi(c(role).get('/budget/engagements/propositions')).json
def proposee(d): return next((p for p in propositions() if p['dossierId'] == d), None)
def S(cle='VACCINS'): return situation(cle)
def compteurs(cle='VACCINS'): return S(cle)[1:5]          # mis de côté, engagé, liquidé, payé


depart('executoire', '2027-02-01')


# ─── US-BUD-241 — la demande d'acquisition ───────────────────────────────────
@cas('TST-BUD-241-01', "La liste des lignes s'ouvre à qui rédige une demande, limitée à sa structure et à l'exercice exécutoire", 'H-19')
def _():
    l = reussi(c('DUO').get('/budget/lignes/imputables')).json; vrai(l, 'liste vide')
    attend({str(x['exercice']) for x in l}, {x[0] for x in psql("select annee from budget_exercice where etat='EXECUTOIRE'")}, 'exercices'); autres = {x[0] for x in psql(f"select l.id from budget_ligne l join budget_structure s on s.id=l.structure_id where s.unite_id<>'{RANCH()}'")}
    vrai(not [x for x in l if x['id'] in autres], 'ligne d’une autre structure proposée'); vrai(ligne('VACCINS') in [x['id'] for x in l], 'ligne des vaccins absente')
    vrai(ligne('VACCINS') in [x['id'] for x in reussi(c('DUO').get('/budget/lignes/imputables', recherche='vaccins')).json], 'recherche par libellé')
    refus(c('LECTEUR').get('/budget/lignes/imputables'), 403)


@cas('TST-BUD-241-02', "Aucune imputation en texte libre : le texte envoyé est ignoré, une ligne inconnue ou d'un exercice fermé est refusée")
def _():
    r = reussi(c('DUO').post('/achats/expressions-besoin/verifier-creation', corps_besoin(None, 500_000, ligneBudgetaireImputation='P99 × 9999'))); vrai('P99' not in json.dumps(r.json), str(r))
    refuser = lambda l: vrai(400 <= c('DUO').post('/achats/expressions-besoin', corps_besoin(l, 500_000)).statut < 500, f'ligne {l} acceptée')
    refuser('00000000-0000-0000-0000-0000000000ff'); psql("update budget_exercice set etat='APPROUVE_CA' where annee=2026")
    try: refuser(ligne('VACCINS', 2026))
    finally: psql("update budget_exercice set etat='EXECUTOIRE' where annee=2026")


@cas('TST-BUD-241-03', "Approuvée, la demande est « à viser » : rien n'est mis de côté ; seul le visa la rend « visée »")
def _():
    globals()['B1'] = b = besoin('VACCINS', 2_400_000); d = lire(b); attend(d['visaBudgetaire'], 'A_VISER'); attend(compteurs(), (0, 0, 0, 0))
    for role in ('DUO', 'MARCHES'): refus(viser(b, role), 403)
    reussi(viser(b)); attend(lire(b)['visaBudgetaire'], 'VISE'); attend(compteurs(), (2_400_000, 0, 0, 0))


@cas('TST-BUD-241-04', "Demande non approuvée par son circuit : aucun visa n'est demandé")
def _():
    b = besoin('VACCINS', 300_000, valide=False); n = un("select count(*) from budget_visa"); rejeter_au_circuit(); attend(un("select count(*) from budget_visa"), n, 'visas'); attend(compteurs(), (2_400_000, 0, 0, 0))


@cas('TST-BUD-241-05', 'Visa refusé : le motif est lisible sur la demande, qui se représente sur une autre ligne')
def _():
    b = besoin('VACCINS', 400_000); reussi(c('CSAFC').post(f'/budget/visas/{visa_de(b)}/refuser', {'motif': 'Imputer sur le suivi sanitaire'})); d = lire(b); attend(d['visaBudgetaire'], 'REFUSE'); vrai('suivi sanitaire' in json.dumps(d.json, ensure_ascii=False), f'motif absent : {d}')
    refus(c('LECTEUR').post(f'/achats/expressions-besoin/{b}/demander-visa?ligneBudgetaireId={ligne("VEAUX")}'), 403); reussi(c('DUO').post(f'/achats/expressions-besoin/{b}/demander-visa?ligneBudgetaireId={ligne("VEAUX")}')); attend(lire(b)['visaBudgetaire'], 'A_VISER'); reussi(viser(b)); attend(compteurs('VEAUX'), (400_000, 0, 0, 0)); attend(compteurs(), (2_400_000, 0, 0, 0))


@cas('TST-BUD-241-06', 'Crédit insuffisant : le visa est refusé avec le disponible, la demande reste à viser')
def _():
    b = besoin('VEAUX', 900_000_000); r = viser(b); refus(r, 409); attend(lire(b)['visaBudgetaire'], 'A_VISER')


# ─── US-BUD-242 — l'attribution et la réception ──────────────────────────────
@cas('TST-BUD-242-01', "Trois factures proforma : jointes au dossier et archivées dans la GED")
def _():
    globals()['D1'] = d = dossier(B1, 2_300_000); reussi(c('MARCHES').envoyer(f'/achats/dossiers/{d}/proformas?count=3', {}, [('file', 'proformas.pdf', pdf())])); circuit(); attend(un(f"select count(*) from ged_documents where entite_id='{d}'"), '1', 'document archivé')


@cas('TST-BUD-242-02', 'Visée 2 400 000, attribuée 2 300 000 : un BE de 2 300 000 est proposé au CSAFC, lié au dossier')
def _():
    attend(proposee(D1), None, 'proposition avant attribution'); reussi(c('DUO').post(f'/achats/dossiers/{D1}/engager-budget')); circuit()
    p = proposee(D1); vrai(p, 'aucune proposition'); attend((p['imputation']['montant'], p['imputation']['ligneId'], p['reference'], p['beneficiaire']), (2_300_000, ligne('VACCINS'), lire_dossier(D1)['numeroDossier'], 'Fournisseur de campagne')); globals()['P1'] = p['id']
    vrai([m for m in messages('CSAFC') if 'ngagement à établir' in m], 'CSAFC non prévenu'); attend(compteurs(), (2_400_000, 0, 0, 0))


@cas('TST-BUD-242-03', 'Montant ou ligne différents du dossier, commande notifiée avant la signature : refus')
def _():
    refus(engager('CSAFC', {'propositionId': P1, 'imputations': imput(('VACCINS', 2_000_000))}), 400, code='MONTANT_ATTRIBUE'); refus(engager('CSAFC', {'propositionId': P1, 'imputations': imput(('VEAUX', 2_300_000))}), 409, code='LIGNE_HORS_VISA')
    refus(engager('CSAFC', {'visaId': visa_de(B1), 'beneficiaire': 'Autre', 'imputations': imput(('VACCINS', 2_300_000))}), 409, code='COMMANDE_A_ATTRIBUER'); refus(c('MARCHES').post(f'/achats/dossiers/{D1}/notifier'), 409)


@cas('TST-BUD-242-04', "BE établi : 2 300 000 engagés, l'écart de 100 000 revient au disponible ; la proposition ne sert qu'une fois")
def _():
    avant = S()[-1]; e = reussi(engager('CSAFC', {'propositionId': P1})); i = globals()['E1'] = e.get('id') or e['engagement']['id']; attend(compteurs(), (0, 2_300_000, 0, 0)); attend(S()[-1], avant + 100_000, 'disponible')
    attend(proposee(D1), None, 'proposition restante'); vrai(400 <= engager('CSAFC', {'propositionId': P1}).statut < 500, 'second BE accepté'); attend(compteurs(), (0, 2_300_000, 0, 0))


@cas('TST-BUD-242-05', 'BE signé : le dossier passe « engagé », porte le numéro du BE et se notifie')
def _():
    completer('CSAFC', E1); reussi(c('CSAFC').post(f'/budget/engagements/{E1}/transmettre')); signer(E1, ['DUO']); d = lire_dossier(D1); attend((d['statut'], d['engagementId']), ('ENGAGE_BUDGET', E1)); vrai(d['engagementNumero'].startswith('BE-2027'), str(d))
    reussi(c('MARCHES').post(f'/achats/dossiers/{D1}/notifier?dateNotification=2027-02-02&delaiJours=30')); circuit(); attend(lire_dossier(D1)['statut'], 'NOTIFIE')


@cas('TST-BUD-242-06', 'PV signé et facture enregistrée : la liquidation est proposée au DUO, rien ne se liquide seul')
def _():
    horloge('2027-02-20'); q = 'dossierId=%s&dateReception=2026-12-20&lieuReception=Ranch&resultatConformite=CONFORME_SANS_RESERVE&numeroFactureDefinitive=F-2027-88&montantFactureLiquide=2300000' % D1
    r = c('MARCHES').envoyer('/achats/receptions?' + q, {}, [('fichierPv', 'pv.pdf', pdf())]); reussi(r); circuit()
    time.sleep(0.5)
    l = [x for x in reussi(c('DUO').get('/budget/liquidations', size=50)).contenu if x['engagementId'] == E1]; attend([(x['etat'], x['montantFacture']) for x in l], [('PROPOSEE', 2_300_000)]); globals()['L1'] = l[0]['id']; attend(compteurs(), (0, 2_300_000, 0, 0)); vrai([m for m in messages('DUO') if 'acture à liquider' in m], 'DUO non prévenu')


@cas('TST-BUD-242-07', "Le DUO liquide la proposition, une seule fois ; le CSAFC ne le peut pas")
def _():
    f = lambda role: c(role).envoyer(f'/budget/engagements/{E1}/liquidations', {'liquidation': {'propositionId': L1, 'definitive': False}}, [('facture', 'f.pdf', pdf()), ('serviceFait', 's.pdf', pdf()), ('pvReception', 'pv.pdf', pdf())])
    refus(f('CSAFC'), 403); r = reussi(f('DUO')); globals()['N1'] = r.get('numero'); attend(compteurs(), (0, 2_300_000, 2_300_000, 0)); vrai(400 <= f('DUO').statut < 500, 'double liquidation'); attend(compteurs(), (0, 2_300_000, 2_300_000, 0))


@cas('TST-BUD-242-08', "Payée par la trésorerie : le dossier d'achat est soldé")
def _(): reussi(payer('TRESORERIE', fiche('CSB', E1)['engagement']['numero'], 2_300_000, 'VIR-D-1', date='2027-02-20')); attend(compteurs(), (0, 2_300_000, 2_300_000, 2_300_000)); attend(lire_dossier(D1)['statut'], 'SOLDE')


@cas('TST-BUD-242-09', 'BE annulé avant livraison : le dossier redevient « attribué » et la dépense est de nouveau à engager')
def _():
    b = besoin('VEAUX', 1_000_000); reussi(viser(b)); avant = compteurs('VEAUX'); d = dossier(b, 900_000, 'Suivi sanitaire'); reussi(c('DUO').post(f'/achats/dossiers/{d}/engager-budget')); circuit(); e = reussi(engager('CSAFC', {'propositionId': proposee(d)['id']})); i = e.get('id') or e['engagement']['id']
    completer('CSAFC', i); reussi(c('CSAFC').post(f'/budget/engagements/{i}/transmettre')); signer(i, ['DUO']); reussi(c('CSB').post(f'/budget/engagements/{i}/annuler', {'motif': 'Fournisseur défaillant'})); attend(lire_dossier(d)['statut'], 'ATTRIBUE'); vrai(proposee(d), 'plus rien à engager'); attend(compteurs('VEAUX')[1], avant[1], 'engagé')
    e = reussi(engager('CSAFC', {'propositionId': proposee(d)['id']})); globals()['E3'] = i = e.get('id') or e['engagement']['id']; completer('CSAFC', i); reussi(c('CSAFC').post(f'/budget/engagements/{i}/transmettre')); signer(i, ['DUO'])


# ─── US-BUD-243 — la comptabilité ────────────────────────────────────────────
def ecriture(libelle, montant=2_300_000, debit='604'):
    """Saisie et soumise par le chef du service comptable, validée par le circuit."""
    r = reussi(c('LECTEUR').post('/comptabilite/ecritures', {'journalId': un("select id from journaux where code='HA'"), 'libelle': libelle, 'dateComptable': '2026-12-20', 'lignes': [
        {'compteCode': debit, 'debit': montant, 'credit': 0, 'libelleLigne': libelle}, {'compteCode': '401', 'debit': 0, 'credit': montant, 'libelleLigne': libelle}]}))
    reussi(c('LECTEUR').post(f"/comptabilite/ecritures/{r['id']}/soumettre"))
    if not decider('%'): reussi(c('SDFBM').post(f"/comptabilite/ecritures/{r['id']}/valider"))
    time.sleep(1); attend(un(f"select statut from ecritures where id='{r['id']}'"), 'VALIDE', 'écriture'); return r['id']


def anomalies(contient): return [a for a in reussi(c('CSB').get('/budget/anomalies', size=100)).contenu if contient in json.dumps(a, ensure_ascii=False)]


@cas('TST-BUD-243-01', "Écriture de charge validée : les montants du budget ne changent pas, la liquidation citée est rapprochée")
def _():
    avant = [S(k) for k in ('VACCINS', 'VEAUX')]; e = ecriture(f'Achat de vaccins {N1}'); attend([S(k) for k in ('VACCINS', 'VEAUX')], avant, 'montants du budget'); attend(un(f"select ecriture_id from budget_liquidation where id='{L1}'"), e, 'écriture rapprochée'); attend(anomalies(N1), [], 'anomalies')


@cas('TST-BUD-243-02', "Une seconde écriture sur la même liquidation ne remplace pas la première ; une écriture sans charge est ignorée")
def _():
    premiere = un(f"select ecriture_id from budget_liquidation where id='{L1}'"); ecriture(f'Régularisation {N1}'); attend(un(f"select ecriture_id from budget_liquidation where id='{L1}'"), premiere); ecriture('Virement LIQ-2027-DAF-0998', debit='401'); attend(anomalies('0998'), [], 'anomalie')


@cas('TST-BUD-243-03', "Liquidation citée inexistante : l'écriture est validée et l'anomalie est signalée au chef du budget")
def _(): ecriture('Achat LIQ-2027-DAF-0999'); vrai(anomalies('LIQ-2027-DAF-0999'), 'anomalie non signalée')


@cas('TST-BUD-243-04', "Le budget est en panne : l'écriture est validée quand même et l'anomalie est signalée")
def _():
    reussi(c('DUO').envoyer(f'/budget/engagements/{globals()["E3"]}/liquidations', {'liquidation': {'referenceFacture': 'F-PANNE', 'dateFacture': '2027-02-10', 'montantFacture': 500_000, 'definitive': False, 'imputations': imput(('VEAUX', 500_000))}}, [('facture', 'f.pdf', pdf()), ('serviceFait', 's.pdf', pdf()), ('pvReception', 'pv.pdf', pdf())]))
    n = un("select numero from budget_liquidation where reference_facture='F-PANNE'")
    psql("create function panne() returns trigger language plpgsql as $$ begin raise exception 'panne simulée'; end $$"); psql('create trigger panne before update on budget_liquidation for each row execute function panne()')
    try: ecriture(f'Suivi sanitaire {n}', 500_000)
    finally: psql('drop trigger panne on budget_liquidation'); psql('drop function panne()')
    vrai(anomalies("n'a pas pu être rapprochée"), 'anomalie non signalée')


@cas('TST-BUD-240-01', "Une même opération rejouée par un module ne compte qu'une fois, et le journal justifie chaque compteur")
def _(): controler_les_montants(); attend(un('select count(*) from (select cle_idempotence from budget_operation group by 1 having count(*)>1) x'), '0', 'opérations en double')


# ─── US-BUD-112 — la table des seuils, lue par le module Achats ───────────────
depart('executoire', '2027-02-26')


@cas('TST-BUD-112-07', "Table partagée : le module Achats choisit sa procédure avec les seuils du budget, à la date du dossier")
def _():
    def procedure():
        b = besoin('VACCINS', 600_000); reussi(viser(b)); return lire_dossier(dossier(b, 600_000))['typeProcedure']
    attend(procedure(), 'BON_COMMANDE', 'avant le changement'); soumis(c('CSB').post('/budget/parametres/ACHAT_BON_COMMANDE/init_programmer', {'valeur': 750_000, 'dateEffet': '2027-03-01', 'acteReference': 'NS-DG-2027-004'}))
    attend(procedure(), 'BON_COMMANDE', "avant la date d'effet"); horloge('2027-03-01'); attend(procedure(), 'DEMANDE_COTATION', "à la date d'effet")


if __name__ == '__main__': jouer('D', 'Branchements avec les Achats et la Comptabilité')
