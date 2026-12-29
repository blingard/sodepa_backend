"""Gestes de la dépense : visa, engagement, pièces, signatures, liquidation, paiement."""
from jeu import *

TITULAIRE_ETAPE = {'SDFBM': 'SDFBM', 'DAF': 'DAF', 'DG': 'DG', 'ORDONNATEUR': 'DUO'}


def imput(*lignes, annee=2027):
    """imput(('VACCINS', 2_400_000), …) : imputations sur les lignes du jeu."""
    return [{'ligneId': ligne(l, annee) if l in LIGNES else l, 'montant': m} for l, m in lignes]


def visa(role, type_, ref, imputations, objet='Dépense de campagne', usage=None, piece=True, **plus):
    return c(role).envoyer('/budget/visas', {'demande': {'typeDepense': type_, 'referencePiece': ref, 'objet': objet, 'usageVehicule': usage, 'imputations': imputations, **plus}},
                           [('document', 'demande.pdf', pdf())] if piece else None)


def vise(par, ref, imputations, type_='ACQUISITION', demandeur='CSAFC', autorise=False, **k):
    """Un visa accordé ; rend la fiche. `par` vise, `demandeur` demande ; autorise : passe par l'autorisation du DG."""
    v = reussi(visa(demandeur, type_, ref, imputations, **k))
    if autorise: reussi(c('DG').post(f"/budget/visas/{v['id']}/autoriser"))
    if v['etat'] == 'A_VISER': return reussi(c(par).post(f"/budget/visas/{v['id']}/viser"))
    return v


def engager(role, corps, piece=True):
    return c(role).envoyer('/budget/engagements', {'engagement': corps}, [('document', 'be.pdf', pdf())] if piece else None)


def fiche(role, e): return reussi(c(role).get(f'/budget/engagements/{e}'))


def completer(role, e, controles=True):
    """Joint chaque pièce exigée et coche les points de contrôle."""
    d = fiche(role, e)
    for p in d['piecesExigees']:
        for i in range(p['nombre'] - p['jointes']):
            reussi(c(role).envoyer(f"/budget/engagements/{e}/pieces?type={p['type']}", {}, [('document', f"{p['type'].lower()}-{i + 1}.pdf", pdf())]))
    if controles: reussi(c(role).put(f'/budget/engagements/{e}/controles', {'pointsVerifies': [x['id'] for x in d['controles']]}))


def signer(e, roles):
    for r in roles: x = reussi(c(r).post(f'/budget/engagements/{e}/signer'))
    return x


def signe(role, corps, roles, document=True):
    """Un engagement établi, complété, transmis et signé par ces rôles, dans l'ordre."""
    e = reussi(engager(role, corps))
    i = e.get('id') or e['engagement']['id']
    completer(role, i); reussi(c(role).post(f'/budget/engagements/{i}/transmettre')); signer(i, roles)
    return i


def liquider(role, e, imputations, facture, definitive=False, fichiers=('facture', 'serviceFait'), montant=None, date=None):
    m = montant or sum(x['montant'] for x in imputations)
    return c(role).envoyer(f'/budget/engagements/{e}/liquidations', {'liquidation': {'referenceFacture': facture, 'dateFacture': date or '2027-02-01', 'montantFacture': m, 'definitive': definitive, 'imputations': imputations}},
                           [(k, k + '.pdf', pdf()) for k in fichiers])


def payer(role, numero, montant, cle, mode='VIREMENT', date='2027-02-01', reference=None):
    return c(role).post('/budget/paiements', {'cle': cle, 'engagement': numero, 'montant': montant, 'datePaiement': date, 'mode': mode, 'reference': reference or cle})


# ─── Contrôle indépendant des montants ───────────────────────────────────────
COMPTEURS = {'credit_ouvert': ('OUVERTURE', 'REALLOCATION'), 'mis_de_cote': ('MISE_DE_COTE', 'LIBERATION'), 'engage': ('ENGAGEMENT', 'DESENGAGEMENT'),
             'liquide': ('LIQUIDATION',), 'paye': ('PAIEMENT',), 'realise': ('RECETTE',)}


def controler_les_montants():
    """Recalcule chaque compteur depuis le journal et le compare à la situation : un franc d'écart est une anomalie bloquante."""
    sommes = ', '.join(f"coalesce(sum(m.montant) filter (where m.type in ({','.join(repr(t) for t in ts)})),0)" for ts in COMPTEURS.values())
    journal = {l[0]: [int(x) for x in l[1:]] for l in psql(f'select l.id, {sommes} from budget_ligne l left join budget_mouvement m on m.ligne_id=l.id group by 1')}
    tenue = {l[0]: [int(x) for x in l[1:]] for l in psql(f"select l.id, {', '.join(f'coalesce(s.{k},0)' for k in COMPTEURS)} from budget_ligne l left join budget_ligne_situation s on s.ligne_id=l.id")}
    ecarts = {k: (v, tenue[k]) for k, v in journal.items() if v != tenue[k]}
    vrai(not ecarts, f'écart entre le journal et la situation : {ecarts}')
    negatifs = [k for k, (o, m, e, l, p, r) in tenue.items() if min(o, m, e, l, p) < 0 or l > e or p > l]
    vrai(not negatifs, f'compteurs incohérents : {[(k, tenue[k]) for k in negatifs]}')
    return tenue
