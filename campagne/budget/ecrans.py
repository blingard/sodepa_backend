"""Photo « ecrans » : un dossier dans chaque état, pour que les 32 écrans du budget aient de la matière (série K).

Au 2 août 2027 : exercice 2026 avec des restes à reporter, 2027 en exécution, campagne 2028 en arbitrage.
"""
import outil
from depenses import *
import serie_c2 as C, serie_e as E, serie_f as F, serie_g as G

ELABORATION = [x for x in outil._cas if x[0] and x[0].startswith('TST-BUD-5')]
DGC = ['SDFBM', 'DAF', 'DG']


def bon(role, cle, montant, ref, type_='CONTRAT'):
    """Un bon établi et complété, pas encore transmis."""
    e = reussi(engager(role, {'typeDepense': type_, 'referencePiece': ref, 'objet': f'Dépense {ref}', 'beneficiaire': 'Fournisseur de campagne', 'imputations': imput((cle, montant))})); i = e.get('id') or e['engagement']['id']
    completer(role, i); return i


def depenser():
    visa('AGENT', 'ACQUISITION', 'DA-VISER', imput(('D_MATERIEL', 500_000)), objet='Fournitures de bureau'); vise('AGENT', 'DA-VISE', imput(('VEAUX', 200_000)), objet='Antiparasitaires')
    v = vise('CSB', 'TDR-ETUDE', imput(('D_ETUDES', 8_000_000)), 'ETUDE', demandeur='AGENT', objet='Étude de marché'); r = reussi(visa('CSAFC', 'ACQUISITION', 'DA-REFUS', imput(('R_MATERIEL', 100_000)))); reussi(c('AGENT').post(f"/budget/visas/{r['id']}/refuser", {'motif': 'Pro forma absente'}))
    bon('CSAFC', 'R_MATERIEL', 300_000, 'CT-BROUILLON'); s = bon('CSAFC', 'R_MATERIEL', 900_000, 'CT-SIGNER'); reussi(c('CSAFC').post(f'/budget/engagements/{s}/transmettre'))
    d = bon('CSB', 'D_MATERIEL', 1_200_000, 'CT-CIRCUIT'); reussi(c('CSB').post(f'/budget/engagements/{d}/transmettre')); signer(d, ['SDFBM'])
    a = vise('AGENT', 'DA-COMMANDE', imput(('VEAUX', 1_800_000)), demandeur='CSAFC', objet='Vermifuges'); i = signe('CSAFC', {'visaId': a['id'], 'beneficiaire': 'Pharmacie vétérinaire', 'imputations': imput(('VEAUX', 1_800_000))}, ['DUO'])
    reussi(liquider('DUO', i, imput(('VEAUX', 700_000)), 'FA-1', fichiers=('facture', 'serviceFait', 'pvReception'), date='2027-07-20')); n = fiche('CSB', i)['engagement']['numero']; reussi(payer('TRESORERIE', n, 400_000, 'VIR-1', date='2027-07-20')); payer('TRESORERIE', n, 900_000, 'VIR-TROP', date='2027-07-20')
    m = vise('CSB', 'TDR-MISSION', imput(('D_MISSION', 1_200_000)), 'MISSION', demandeur='AGENT', objet='Mission de contrôle'); signe('CSB', {'visaId': m['id'], 'beneficiaire': 'Agent en mission', 'imputations': imput(('D_MISSION', 1_200_000))}, DGC)
    reussi(C.paie('CSB', 6, [('D_PAIE', 12_000_000), ('R_PAIE', 5_000_000)], 'ETATS-06')); reussi(c('DG').post('/budget/paie/2027/6/signer')); reussi(C.paie('CSB', 7, [('A_PAIE', 41_000_000)], 'ETATS-07'))
    k = reussi(C.caisse('CSAFC', 'RB-1', [('R_MISSION', 1_000_000)])); k = C.be(k); completer('CSAFC', k); reussi(c('CSAFC').post(f'/budget/engagements/{k}/transmettre')); signer(k, ['DUO']); reussi(C.justifier('CSAFC', k, 'J-1', [('R_ENTRETIEN', 250_000)]))
    F.encaisser('TRESORERIE', 4_500_000, date='2027-07-10'); F.encaisser('TRESORERIE', 800_000, nature_=None, libre='Vente de fumier', date='2027-07-12'); F.encaisser('TRESORERIE', 2_000_000, 'ABATTAGE', 'ABAT_YDE', date='2027-07-13')
    x = E.decidee('DUO', 'R_ENTRETIEN', 'VACCINS', 150_000); reussi(E.geste('CSB', x, 'executer')); E.demande('DUO', 'R_ENTRETIEN', 'VACCINS', 100_000); E.proposee('DUO2', 'A_MATERIEL', 'A_ENTRETIEN', 300_000); E.proposee('DUO2', 'A_ENTRETIEN', 'A_MATERIEL', 900_000)
    return i, x


def construire():
    horloge(); rendre('executoire'); ignorer_les_taches_en_cours(); horloge('2026-12-15'); F.restes_de_2026(); horloge('2027-07-05'); G.exercice_2028()
    for id_, titre, _h, f in ELABORATION:
        f()
        if id_ == 'TST-BUD-511-02': break
    print('campagne 2028 en arbitrage', flush=True); horloge('2027-07-20'); i, x = depenser(); print('dépenses posées', flush=True)
    horloge('2027-08-02T08:00:00'); tache('GenerationRapports.genererLaPeriodeEcoulee'); e = [y for y in F.ecarts('CSAFC', 7).json['ecarts']] if isinstance(F.ecarts('CSAFC', 7).json, dict) else F.ecarts('CSAFC', 7).json
    print(len(e), 'écarts en juillet'); r = F.expliquer('CSAFC', 7, 'R_MATERIEL'); print('écart expliqué :', r.statut)
    controler_les_montants(); print(json.dumps(objets(), ensure_ascii=False, indent=1))


def objets():
    """Adresses des cinq fiches, lues en base."""
    u = lambda q: un(q)
    return {'engagement': u("select id from budget_engagement where objet like '%Vermifuges%' or beneficiaire='Pharmacie vétérinaire' limit 1"), 'reallocation': u("select id from budget_reallocation where etat='EXECUTEE' limit 1"),
            'rapport': u(f"select id from budget_rapport where type='MENSUEL_UNITE' and periode=7 and structure_id='{structure('RANCH_NDOKAYO')}'"), 'programme': element('P01'), 'structure': structure('RANCH_NDOKAYO')}


if __name__ == '__main__': construire(); photo('ecrans')
