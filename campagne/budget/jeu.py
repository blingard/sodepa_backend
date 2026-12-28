"""Jeu de données de la campagne : référentiels, plan de codification, budgets 2026 et 2027.

Montants fictifs, sur le modèle du guide (ranch de Ndokayo, « achat des vaccins » de 10 000 000).
Deux photos en sortent : « referentiels » (exercices en préparation) et « executoire » (au 1er février 2027).
"""
import openpyxl
from comptes import *

T1, T2, AC, MG, RC, RP = 'P01.A01.01.T01', 'P01.A01.01.T02', 'P01.A02.01', 'P02.A01.01', 'P02.A01.02', 'P02.A01.03'
PLAN = [('PROGRAMME', 'P01', '', 'Développement de la production animale', 'Augmenter le cheptel et sa productivité', 'PROGRAMME'),
        ('ACTION', 'P01.A01', 'P01', 'Amélioration de la santé animale', '', ''), ('ACTIVITE', 'P01.A01.01', 'P01.A01', 'Prophylaxie du cheptel des ranchs', '', ''),
        ('TACHE', T1, 'P01.A01.01', 'Achat des vaccins', '', ''), ('TACHE', T2, 'P01.A01.01', 'Déparasiter les veaux', '', ''),
        ('ACTION', 'P01.A02', 'P01', 'Renouvellement du troupeau', '', ''), ('ACTIVITE', AC, 'P01.A02', 'Acquisition de géniteurs améliorés', '', ''),
        ('PROGRAMME', 'P02', '', 'Gouvernance et appui institutionnel', '', 'PROGRAMME2'), ('ACTION', 'P02.A01', 'P02', 'Fonctionnement des services', '', ''),
        ('ACTIVITE', MG, 'P02.A01', 'Moyens généraux', '', ''), ('ACTIVITE', RC, 'P02.A01', 'Renforcement des capacités', '', ''), ('ACTIVITE', RP, 'P02.A01', 'Rémunération du personnel', '', '')]
NATURES = {'VETO': ('Fournitures et produits vétérinaires', 'FONCTIONNEMENT', 'DEPENSE', '602'), 'MATERIEL': ('Petit matériel et outillage', 'FONCTIONNEMENT', 'DEPENSE', '605'),
           'MISSION': ('Missions et déplacements', 'FONCTIONNEMENT', 'DEPENSE', '613'), 'ENTRETIEN': ('Entretien et réparation des véhicules', 'FONCTIONNEMENT', 'DEPENSE', '623'),
           'ETUDES': ('Études et recherches', 'FONCTIONNEMENT', 'DEPENSE', '625'), 'FORMATION': ('Formation du personnel', 'FONCTIONNEMENT', 'DEPENSE', '633'),
           'PAIE': ('Rémunérations du personnel', 'FONCTIONNEMENT', 'DEPENSE', '631'), 'VEHICULE': ('Matériel de transport', 'INVESTISSEMENT', 'DEPENSE', '242'),
           'GENITEURS': ('Acquisition de reproducteurs', 'INVESTISSEMENT', 'DEPENSE', '246'), 'BOVINS': ('Ventes de bovins', 'PRODUITS', 'RECETTE', '702'),
           'ABATTAGE': ("Prestations d'abattage", 'PRODUITS', 'RECETTE', '706')}
SOURCES = {'PROPRES': ('RESSOURCES_PROPRES', 'Ressources propres', None), 'BIP': ('SUBVENTION', "Subvention de l'État (BIP)", None), 'BAILLEUR': ('PARTENAIRE', 'Projet élevage', 'Bailleur de démonstration')}
STRUCTURES = {'DG': ('POSTE_DG', 'SERV_BUDGET'), 'RANCH_NDOKAYO': ('POSTE_DIR_RANCH_NDOKAYO', SERVICES['RANCH_NDOKAYO']), 'ABAT_YDE': ('POSTE_DIR_ABAT_YDE', SERVICES['ABAT_YDE'])}
# clé : (structure, élément, nature, source, crédit 2027, crédit 2026)
LIGNES = {
    'VACCINS': ('RANCH_NDOKAYO', T1, 'VETO', 'PROPRES', 10_000_000, 9_000_000), 'VEAUX': ('RANCH_NDOKAYO', T2, 'VETO', 'PROPRES', 6_500_000, 6_000_000),
    'R_MATERIEL': ('RANCH_NDOKAYO', MG, 'MATERIEL', 'PROPRES', 4_000_000, 4_000_000), 'R_MISSION': ('RANCH_NDOKAYO', MG, 'MISSION', 'PROPRES', 3_000_000, 2_500_000),
    'R_ENTRETIEN': ('RANCH_NDOKAYO', MG, 'ENTRETIEN', 'PROPRES', 3_500_000, 3_500_000), 'R_PAIE': ('RANCH_NDOKAYO', RP, 'PAIE', 'PROPRES', 60_000_000, 58_000_000),
    'R_GENITEURS': ('RANCH_NDOKAYO', AC, 'GENITEURS', 'BIP', 75_000_000, 70_000_000), 'R_BOVINS': ('RANCH_NDOKAYO', AC, 'BOVINS', None, 210_000_000, 200_000_000),
    'A_MATERIEL': ('ABAT_YDE', MG, 'MATERIEL', 'PROPRES', 9_000_000, 8_000_000), 'A_ENTRETIEN': ('ABAT_YDE', MG, 'ENTRETIEN', 'PROPRES', 5_000_000, 5_000_000),
    'A_PAIE': ('ABAT_YDE', RP, 'PAIE', 'PROPRES', 40_000_000, 39_000_000), 'A_ABATTAGE': ('ABAT_YDE', AC, 'ABATTAGE', None, 90_000_000, 85_000_000),
    'D_MATERIEL': ('DG', MG, 'MATERIEL', 'PROPRES', 200_000_000, 150_000_000), 'D_MISSION': ('DG', MG, 'MISSION', 'PROPRES', 18_000_000, 16_000_000),
    'D_ENTRETIEN': ('DG', MG, 'ENTRETIEN', 'PROPRES', 20_000_000, 20_000_000), 'D_ETUDES': ('DG', MG, 'ETUDES', 'PROPRES', 80_000_000, 60_000_000),
    'D_FORMATION': ('DG', RC, 'FORMATION', 'PROPRES', 12_000_000, 10_000_000), 'D_PAIE': ('DG', RP, 'PAIE', 'PROPRES', 144_000_000, 140_000_000),
    'D_VEHICULE': ('DG', MG, 'VEHICULE', 'BIP', 165_000_000, 100_000_000), 'D_FERIES': ('DG', RC, 'MATERIEL', 'BIP', 1_000_000, 1_000_000)}


# ─── Identifiants ────────────────────────────────────────────────────────────
def exercice(annee): return un(f'select id from budget_exercice where annee={annee}')
def structure(code): return un(f"select s.id from budget_structure s join unites_organisationnelles u on u.id=s.unite_id where u.code='{code}'")
def element(code): return un(f"select id from budget_element_programmatique where code='{code}'")
def nature(cle): return un("select id from budget_nature where libelle='%s'" % NATURES[cle][0].replace("'", "''"))
def code_nature(cle): return un("select code from budget_nature where libelle='%s'" % NATURES[cle][0].replace("'", "''"))
def source(cle): return un("select id from budget_source_financement where libelle='%s'" % SOURCES[cle][1].replace("'", "''"))
def code_source(cle): return un("select code from budget_source_financement where libelle='%s'" % SOURCES[cle][1].replace("'", "''"))


def ligne(cle, annee=2027):
    s, e, n = LIGNES[cle][:3]
    return un(f"select id from budget_ligne where exercice_id='{exercice(annee)}' and structure_id='{structure(s)}' and element_id='{element(e)}' and nature_id='{nature(n)}'")


def situation(cle_ou_id, annee=2027):
    """(ouvert, mis de côté, engagé, liquidé, payé, réalisé, disponible) lus en base."""
    i = ligne(cle_ou_id, annee) if cle_ou_id in LIGNES else cle_ou_id
    l = psql(f"select credit_ouvert,mis_de_cote,engage,liquide,paye,realise,credit_ouvert-mis_de_cote-engage from budget_ligne_situation where ligne_id='{i}'")
    return tuple(int(x) for x in l[0]) if l else (0,) * 7


# ─── Classeurs ───────────────────────────────────────────────────────────────
def classeur_plan(plan=None, indicateurs=(('P01.A01.01', 'Part du cheptel vacciné', '%', 95),)):
    w = openpyxl.load_workbook(io.BytesIO(reussi(c('CSB').get('/budget/plans-codification/modele')).brut))
    for f in ('Plan', 'Indicateurs'):  # le modèle arrive rempli du plan en vigueur
        if w[f].max_row > 1: w[f].delete_rows(2, w[f].max_row)
    for i, x in enumerate(plan or PLAN, 2):
        for k, v in enumerate(x, 1): w['Plan'].cell(i, k, c(v).identifiant if k == 6 and v in ROLES else (v or None))
    for i, x in enumerate(indicateurs, 2):
        for k, v in enumerate(x, 1): w['Indicateurs'].cell(i, k, v)
    b = io.BytesIO(); w.save(b); return b.getvalue()


def classeur_budget(lignes=None, annee=2027):
    """lignes : [(structure, élément, code nature, code source, montant, commentaire)] ; par défaut le budget du jeu."""
    w = openpyxl.load_workbook(io.BytesIO(reussi(c('CSB').get('/budget/versions/modele')).brut))
    if lignes is None:
        lignes = [(s, e, code_nature(n), code_source(f) if f else None, m27 if annee == 2027 else m26, None) for s, e, n, f, m27, m26 in LIGNES.values()]
    for i, x in enumerate(lignes, 2):
        for k, v in enumerate(x, 1): w['Budget'].cell(i, k, v)
    b = io.BytesIO(); w.save(b); return b.getvalue()


def importer(annee, contenu, commentaire='Budget voté'):
    return c('CSB').envoyer('/budget/versions/init_import', {'exerciceId': exercice(annee), 'commentaire': commentaire}, [('fichier', f'budget-{annee}.xlsx', contenu)])


def approuver(annee, le=None):
    return c('CSB').envoyer(f'/budget/exercices/{annee}/init_approuver', {'reference': f'RES-CA-{annee - 1}-12', 'dateResolution': le or f'{annee - 1}-12-15'}, [('document', 'resolution.pdf', pdf())])


def rendre_executoire(annee, le=None, role='DG'):
    return c(role).envoyer(f'/budget/exercices/{annee}/rendre_executoire', {'reference': f'DG-{annee - 1}-087', 'dateDecision': le or f'{annee - 1}-12-20'}, [('document', 'decision.pdf', pdf())])


# ─── Étapes ──────────────────────────────────────────────────────────────────
def referentiels():
    sb = c('CSB')
    for a in (2026, 2027): soumis(sb.post('/budget/exercices/init_create', {'annee': a}))
    for t, l, b in SOURCES.values(): soumis(sb.post('/budget/sources-financement/init_create', {'type': t, 'libelle': l, 'bailleur': b}))
    for code, (poste, service) in STRUCTURES.items():
        soumis(sb.post('/budget/structures/init_create', {'uniteId': unite_id(code), 'ordonnateurPosteId': poste_id(poste), 'serviceEngagementUniteId': unite_id(service)}))
    for l, s, sens, cpt in NATURES.values(): soumis(sb.post('/budget/natures/init_create', {'libelle': l, 'section': s, 'sens': sens, 'compteCode': cpt}))
    soumis(sb.envoyer('/budget/plans-codification/init_import', {'reference': 'DG-2025-041', 'dateSignature': '2025-12-01', 'dateEffet': un('select current_date::text')},
                      [('fichier', 'plan.xlsx', classeur_plan()), ('document', 'plan-signe.pdf', pdf())]))


def budgets(annees=(2026, 2027)):
    for a in annees:
        soumis(importer(a, classeur_budget(annee=a)))
        soumis(approuver(a))
        r = reussi(rendre_executoire(a)); attend(r['lignesOuvertes'], len(LIGNES), 'lignes ouvertes')


if __name__ == '__main__':
    horloge(); rendre('comptes'); ignorer_les_taches_en_cours(); horloge('2026-12-28T09:00:00')
    referentiels(); photo('referentiels'); print('référentiels posés')
    budgets(); horloge('2027-02-01'); photo('executoire'); print('budgets exécutoires')
    for k in LIGNES: print(k, situation(k))
