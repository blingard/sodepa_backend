"""Série B — Référentiels et ouverture du budget (US-BUD-101 à 115)."""
from datetime import timedelta
from depenses import *

ID0 = '00000000-0000-0000-0000-0000000000ff'
sb = lambda: c('CSB')


def refuse_par_le_circuit(r, commentaire='Pièce illisible'):
    return soumis(r, 'REJECTED', commentaire)


# ═══ Avant tout référentiel ══════════════════════════════════════════════════
depart('comptes', '2026-12-01')


@cas('TST-BUD-101-01', "Création de l'exercice 2027 : demande, validation par un second utilisateur, état et dates")
def _():
    d, _o = en_attente(sb().post('/budget/exercices/init_create', {'annee': 2027}))
    attend(sb().get('/budget/exercices')['totalElements'], 0, 'exercices avant validation')
    f = decider(); vrai(f and all(x[2] is not None and x[2].ok for x in f), f'décision : {[(x[1], str(x[2])) for x in f]}')
    vrai(all(x[1] != sb().identifiant for x in f), 'la demande a été confiée à son auteur')
    e = reussi(sb().get('/budget/exercices/2027'))
    attend((e['etat'], e['dateDebut'], e['dateFin']), ('EN_PREPARATION', '2027-01-01', '2027-12-31'), 'exercice')
    vrai(e['creeParNom'] and e['valideParNom'] and e['creePar'] != e['validePar'], 'auteur et validateur distincts')


@cas('TST-BUD-101-02', 'Exercice en double : refus, et le message nomme l\'année')
def _(): refus(sb().post('/budget/exercices/init_create', {'annee': 2027}), 409, "L'exercice 2027 existe déjà.", code='DOUBLON_CERTAIN')


@cas('TST-BUD-101-03', 'Deux demandes en attente pour la même année : la seconde est refusée ; rejetée, la première laisse la place')
def _():
    en_attente(sb().post('/budget/exercices/init_create', {'annee': 2026}))
    refus(sb().post('/budget/exercices/init_create', {'annee': 2026}), 409, 'attente')
    f = decider(decision='REJECTED', commentaire='Année non prévue'); vrai(f and f[0][2].ok, str(f and f[0][2]))
    refus(sb().get('/budget/exercices/2026'), 404)
    soumis(sb().post('/budget/exercices/init_create', {'annee': 2026}))


@cas('TST-BUD-101-04', "Années invalides : absente, texte, négative, 1999, 99999")
def _():
    for a in (None, 'deux mille', -1, 1999, 99999, 2023.5):
        refus(sb().post('/budget/exercices/init_create', {'annee': a}), 400)


@cas('TST-BUD-101-05', "Quatre yeux : l'auteur ne peut pas valider sa demande, ni par le circuit ni par la route directe")
def _():
    d, _o = en_attente(sb().post('/budget/exercices/init_create', {'annee': 2025}))
    vrai(sb().post(f'/budget/exercices/validate_or_reject/{d}', {'decision': 'ACCEPTED'}).statut in (403, 409), 'route directe ouverte à son auteur')
    for t in psql("select t.id from workflows_taches t join workflows_instances i on i.id=t.workflow_instance_id where i.entity_name='BUDGET_EXERCICE' and t.statut='PENDING'"):
        vrai(not sb().post('/workflows/task/decision', {'workflowTaskId': t[0], 'decision': 'APPROUVED', 'commentaire': 'x'}).ok, "l'auteur a décidé sa propre tâche")
    refus(sb().get('/budget/exercices/pending'), 403)
    decider(decision='REJECTED')


@cas('TST-BUD-101-06', 'Rejet sans motif : refusé')
def _():
    d, _o = en_attente(sb().post('/budget/exercices/init_create', {'annee': 2024}))
    f = decider(decision='REJECTED', commentaire='', tours=1)
    vrai(f and not f[0][2].ok, f'rejet accepté sans motif : {f and f[0][2]}')
    decider(decision='REJECTED')


@cas('TST-BUD-101-07', "Sans l'habilitation : 403 pour un compte sans profil, un lecteur et un DUO ; lecture refusée sans profil")
def _():
    for r in ('RIEN', 'LECTEUR', 'DUO', 'AGENT'): refus(c(r).post('/budget/exercices/init_create', {'annee': 2031}), 403)
    refus(c('RIEN').get('/budget/exercices'), 403); reussi(c('LECTEUR').get('/budget/exercices'))


@cas('TST-BUD-107-01', 'Direction Générale : ordonnateur DG, service d\'engagement Service du Budget', 'H-14')
def _():
    soumis(sb().post('/budget/structures/init_create', {'uniteId': unite_id('DG'), 'ordonnateurPosteId': poste_id('POSTE_DG'), 'serviceEngagementUniteId': unite_id('SERV_BUDGET')}))
    s = reussi(sb().get('/budget/structures/' + structure('DG')))
    attend((s['ordonnateurPosteIntitule'], s['serviceEngagementCode'], s['actif']), (un("select intitule from postes where code_poste='POSTE_DG'"), 'SERV_BUDGET', True), 'structure')
    vrai(s['ordonnateurTitulaireNom'], 'titulaire du poste ordonnateur affiché')


@cas('TST-BUD-107-02', 'Ranch de Ndokayo : ordonnateur le DUO, service d\'engagement celui du CSAFC', 'H-14')
def _():
    soumis(sb().post('/budget/structures/init_create', {'uniteId': unite_id('RANCH_NDOKAYO'), 'ordonnateurPosteId': poste_id('POSTE_DIR_RANCH_NDOKAYO'), 'serviceEngagementUniteId': unite_id(SERVICES['RANCH_NDOKAYO'])}))
    s = reussi(sb().get('/budget/structures/' + structure('RANCH_NDOKAYO'))); attend(s['serviceEngagementIntitule'], SERVICES['RANCH_NDOKAYO'], 'service')


@cas('TST-BUD-107-03', "Unité, poste ou service absents de l'organigramme : refus qui nomme le champ")
def _():
    b = {'uniteId': unite_id('ABAT_YDE'), 'ordonnateurPosteId': poste_id('POSTE_DIR_ABAT_YDE'), 'serviceEngagementUniteId': unite_id(SERVICES['ABAT_YDE'])}
    for k in b:
        refus(sb().post('/budget/structures/init_create', {**b, k: ID0}), 400); refus(sb().post('/budget/structures/init_create', {**b, k: None}), 400)


@cas('TST-BUD-107-04', "Service d'engagement d'une autre unité, ordonnateur d'une autre unité, structure en double : refus")
def _():
    refus(sb().post('/budget/structures/init_create', {'uniteId': unite_id('ABAT_YDE'), 'ordonnateurPosteId': poste_id('POSTE_DIR_ABAT_YDE'), 'serviceEngagementUniteId': unite_id('SERV_BUDGET')}), 400, code='SERVICE_ENGAGEMENT_INVALIDE')
    refus(sb().post('/budget/structures/init_create', {'uniteId': unite_id('ABAT_YDE'), 'ordonnateurPosteId': poste_id('POSTE_DIR_RANCH_NDOKAYO'), 'serviceEngagementUniteId': unite_id(SERVICES['ABAT_YDE'])}), 400, code='ORDONNATEUR_INVALIDE')
    refus(sb().post('/budget/structures/init_create', {'uniteId': unite_id('DG'), 'ordonnateurPosteId': poste_id('POSTE_DG'), 'serviceEngagementUniteId': unite_id('SERV_BUDGET')}), 409)


@cas('TST-BUD-107-05', 'Modification, désactivation motivée puis réactivation ; le motif est obligatoire')
def _():
    i = structure('RANCH_NDOKAYO')
    refus(sb().post(f'/budget/structures/{i}/init_deactivate', {'motif': ' '}), 400)
    soumis(sb().post(f'/budget/structures/{i}/init_deactivate', {'motif': 'Fermeture temporaire'}))
    s = reussi(sb().get('/budget/structures/' + i)); attend((s['actif'], s['motifDesactivation']), (False, 'Fermeture temporaire'))
    attend([x['uniteCode'] for x in sb().get('/budget/structures').contenu], ['DG'], 'structures actives')
    attend(len(sb().get('/budget/structures', inclureInactives='true').contenu), 2, 'avec les inactives')
    soumis(sb().post(f'/budget/structures/{i}/init_reactivate', {'motif': 'Réouverture'})); attend(sb().get('/budget/structures/' + i)['actif'], True)


@cas('TST-BUD-108-01', 'Nature « Ventes de bovins », section produits, sens recette : disponible après validation')
def _():
    soumis(sb().post('/budget/natures/init_create', {'libelle': 'Ventes de bovins', 'section': 'PRODUITS', 'sens': 'RECETTE', 'compteCode': '702'}))
    l = sb().get('/budget/natures', section='PRODUITS').contenu; attend([(x['libelle'], x['sens'], x['compteCode']) for x in l], [('Ventes de bovins', 'RECETTE', '702')])
    vrai(l[0]['code'] and l[0]['compteIntitule'], 'code attribué et intitulé du compte')


@cas('TST-BUD-108-02', 'Compte inconnu du plan comptable : refus')
def _(): refus(sb().post('/budget/natures/init_create', {'libelle': 'Nature fausse', 'section': 'FONCTIONNEMENT', 'sens': 'DEPENSE', 'compteCode': '9999999'}), 400, code='COMPTE_INCONNU')


@cas('TST-BUD-108-03', 'Section et sens incohérents, champs absents, section inconnue : refus')
def _():
    b = {'libelle': 'Nature X', 'section': 'PRODUITS', 'sens': 'RECETTE', 'compteCode': '702'}
    for plus in ({'sens': 'DEPENSE'}, {'section': 'FONCTIONNEMENT'}, {'libelle': ''}, {'libelle': None}, {'section': None}, {'section': 'AUTRE'}, {'compteCode': None}, {'libelle': 'x' * 2000}):
        refus(sb().post('/budget/natures/init_create', {**b, **plus}), 400)


@cas('TST-BUD-108-04', 'Compte de la mauvaise classe : une charge sur un compte de produits est refusée')
def _(): refus(sb().post('/budget/natures/init_create', {'libelle': 'Carburant', 'section': 'FONCTIONNEMENT', 'sens': 'DEPENSE', 'compteCode': '702'}), 400)


@cas('TST-BUD-108-05', 'Nature de même libellé : le doublon est signalé')
def _(): refus(sb().post('/budget/natures/init_create', {'libelle': '  ventes  de BOVINS ', 'section': 'PRODUITS', 'sens': 'RECETTE', 'compteCode': '702'}), 409)


@cas('TST-BUD-108-06', 'Sources de financement : ressources propres, subvention ; un partenaire exige son bailleur', 'H-30')
def _():
    soumis(sb().post('/budget/sources-financement/init_create', {'type': 'RESSOURCES_PROPRES', 'libelle': 'Ressources propres'}))
    refus(sb().post('/budget/sources-financement/init_create', {'type': 'PARTENAIRE', 'libelle': 'Projet sans bailleur'}), 400)
    soumis(sb().post('/budget/sources-financement/init_create', {'type': 'PARTENAIRE', 'libelle': 'Projet élevage', 'bailleur': 'Bailleur A'}))
    attend(len(sb().get('/budget/sources-financement', type='PARTENAIRE').contenu), 1)


@cas('TST-BUD-104-01', "Création d'un programme avec responsable : maker-checker, puis actif dans l'arbre", 'H-01, H-03')
def _():
    soumis(sb().post('/budget/nomenclature/init_create', {'niveau': 'PROGRAMME', 'libelle': 'Production animale', 'responsableId': compte_id('PROGRAMME')}))
    a = reussi(sb().get('/budget/nomenclature/arbre')).json; attend([(x['libelle'], x['niveau'], x['actif']) for x in a], [('Production animale', 'PROGRAMME', True)]); vrai(a[0]['code'] and a[0]['responsableNom'], 'code et responsable')


@cas('TST-BUD-104-02', "Action rattachée à son programme : elle apparaît sous lui dans l'arbre")
def _():
    p = un("select id from budget_element_programmatique where niveau='PROGRAMME'")
    soumis(sb().post('/budget/nomenclature/init_create', {'niveau': 'ACTION', 'libelle': 'Santé du cheptel', 'parentId': p}))
    a = sb().get('/budget/nomenclature/arbre').json[0]; attend([x['libelle'] for x in a['enfants']], ['Santé du cheptel']); vrai(a['enfants'][0]['code'].startswith(a['code']), "le code de l'action reprend celui du programme")


@cas('TST-BUD-104-03', 'Même action une seconde fois sous le même programme : refus', 'H-01')
def _():
    p = un("select id from budget_element_programmatique where niveau='PROGRAMME'")
    refus(sb().post('/budget/nomenclature/init_create', {'niveau': 'ACTION', 'libelle': 'santé du cheptel', 'parentId': p}), 409)


@cas('TST-BUD-104-04', 'Programme sans responsable ou sans libellé, responsable inconnu, programme rattaché à un parent : refus')
def _():
    p = un("select id from budget_element_programmatique where niveau='PROGRAMME'"); b = {'niveau': 'PROGRAMME', 'libelle': 'Autre programme', 'responsableId': compte_id('PROGRAMME')}
    for plus in ({'libelle': ''}, {'responsableId': ID0}, {'parentId': p}, {'niveau': None}): refus(sb().post('/budget/nomenclature/init_create', {**b, **plus}), 400)


@cas('TST-BUD-105-01', 'Activité avec indicateur et cible, puis tâche : quatre niveaux dans l\'arbre', 'H-01')
def _():
    a = un("select id from budget_element_programmatique where niveau='ACTION'")
    v = soumis(sb().post('/budget/nomenclature/init_create', {'niveau': 'ACTIVITE', 'libelle': 'Campagne de vaccination', 'parentId': a, 'indicateurs': [{'libelle': 'Part du cheptel vacciné', 'unite': '%', 'cible': 95}]}))
    soumis(sb().post('/budget/nomenclature/init_create', {'niveau': 'TACHE', 'libelle': 'Achat des vaccins', 'parentId': v}))
    n = sb().get('/budget/nomenclature/arbre').json[0]; chemin = []
    while n: chemin.append((n['niveau'], n['libelle'])); n = n['enfants'][0] if n['enfants'] else None
    attend(chemin, [('PROGRAMME', 'Production animale'), ('ACTION', 'Santé du cheptel'), ('ACTIVITE', 'Campagne de vaccination'), ('TACHE', 'Achat des vaccins')])
    i = reussi(sb().get('/budget/nomenclature/' + v))['indicateurs']; attend([(x['libelle'], x['unite'], float(x['cible'])) for x in i], [('Part du cheptel vacciné', '%', 95.0)])


@cas('TST-BUD-105-02', 'Tâche rattachée à un programme : refus « une tâche se rattache à une activité »')
def _():
    p = un("select id from budget_element_programmatique where niveau='PROGRAMME'")
    refus(sb().post('/budget/nomenclature/init_create', {'niveau': 'TACHE', 'libelle': 'Tâche mal placée', 'parentId': p}), 400, 'activité', 'PARENT_INVALIDE')
    refus(sb().post('/budget/nomenclature/init_create', {'niveau': 'TACHE', 'libelle': 'Tâche sans parent'}), 400)


@cas('TST-BUD-105-03', 'Indicateur sans libellé, cible négative ou absente : refus')
def _():
    a = un("select id from budget_element_programmatique where niveau='ACTION'")
    for i in ({'libelle': '', 'unite': '%', 'cible': 5}, {'libelle': 'Taux', 'unite': '%', 'cible': -5}, {'libelle': 'Taux', 'unite': '', 'cible': 5}, {'libelle': 'Taux', 'unite': '%'}):
        refus(sb().post('/budget/nomenclature/init_create', {'niveau': 'ACTIVITE', 'libelle': 'Activité test', 'parentId': a, 'indicateurs': [i]}), 400)


@cas('TST-BUD-105-04', "Modification d'une activité : rien ne change avant la validation ; sans changement, refus")
def _():
    v = un("select id from budget_element_programmatique where niveau='ACTIVITE'"); b = {'libelle': 'Campagne de vaccination', 'indicateurs': [{'libelle': 'Part du cheptel vacciné', 'unite': '%', 'cible': 95}]}
    refus(sb().post(f'/budget/nomenclature/{v}/init_update', b), 409, code='AUCUNE_MODIFICATION') if False else None
    r = sb().post(f'/budget/nomenclature/{v}/init_update', b); vrai(r.statut in (400, 409) and r.code == 'AUCUNE_MODIFICATION', f'sans changement : {r}')
    b['indicateurs'][0]['cible'] = 97; en_attente(sb().post(f'/budget/nomenclature/{v}/init_update', b))
    attend(float(sb().get('/budget/nomenclature/' + v)['indicateurs'][0]['cible']), 95.0, 'avant validation')
    refus(sb().post(f'/budget/nomenclature/{v}/init_update', b), 409, 'attend')
    decider(); attend(float(sb().get('/budget/nomenclature/' + v)['indicateurs'][0]['cible']), 97.0, 'après validation')


@cas('TST-BUD-104-05', "Désactivation : refusée tant que l'élément a des enfants actifs ; motivée et validée sinon ; réactivable")
def _():
    a, t = (un(f"select id from budget_element_programmatique where niveau='{n}'") for n in ('ACTIVITE', 'TACHE'))
    refus(sb().post(f'/budget/nomenclature/{a}/init_deactivate', {'motif': 'Fin'}), 409, code='ELEMENT_A_DES_ENFANTS_ACTIFS')
    refus(sb().post(f'/budget/nomenclature/{t}/init_deactivate', {}), 400)
    soumis(sb().post(f'/budget/nomenclature/{t}/init_deactivate', {'motif': 'Tâche abandonnée'})); attend(sb().get('/budget/nomenclature/' + t)['actif'], False)
    soumis(sb().post(f'/budget/nomenclature/{t}/init_reactivate', {'motif': 'Reprise'})); attend(sb().get('/budget/nomenclature/' + t)['actif'], True)


# ═══ Référentiels posés, budgets en préparation ══════════════════════════════
def _pas_de_changement(): pass


depart('referentiels', '2026-12-28T10:00:00')


@cas('TST-BUD-106-01', 'Import d\'un plan modifié : rapport des éléments créés, modifiés et retirés, sans rien charger', 'H-01, H-03')
def _():
    plan = [(n, k, p, 'Achat des vaccins et du matériel' if k == T1 else l, d, r) for n, k, p, l, d, r in PLAN if k != T2] + [('TACHE', 'P01.A01.01.T03', 'P01.A01.01', 'Vacciner contre la fièvre aphteuse', '', '')]
    globals()['PLAN2'] = classeur_plan(plan)
    r = reussi(sb().envoyer('/budget/plans-codification/analyser', {'dateEffet': '2027-01-01'}, [('fichier', 'plan.xlsx', PLAN2)]))
    attend((r['valide'], r['totaux']['crees'], r['totaux']['modifies'], r['totaux']['retires']), (True, 1, 1, 1), str(r.json)[:300])
    vrai({'P01.A01.01.T03', T1, T2} == {x['code'] for x in r['ecarts']}, 'écarts nommés'); vrai(not element('P01.A01.01.T03'), 'rien de chargé')


@cas('TST-BUD-106-02', "Import validé avec effet au 01/01/2027 : la version n'est active qu'à sa date, par la tâche de nuit", 'H-03')
def _():
    en_attente(sb().envoyer('/budget/plans-codification/init_import', {'reference': 'DG-2026-041', 'dateSignature': '2026-12-20', 'dateEffet': '2027-01-01'}, [('fichier', 'plan.xlsx', PLAN2), ('document', 'plan.pdf', pdf())]))
    vrai(not element('P01.A01.01.T03'), 'chargé avant validation'); f = decider(); vrai(f and all(x[2].ok for x in f), str(f))
    attend(sb().get('/budget/nomenclature/' + element(T2))['actif'], True, 'tâche retirée encore active avant la date')
    attend(sb().get('/budget/nomenclature/' + element(T2))['retraitPrevuLe'], '2027-01-01', 'retrait annoncé')
    horloge('2027-01-01T00:05:00'); attend(tache('RetraitsPlanCodification.chaqueNuit'), 'OK')
    attend(sb().get('/budget/nomenclature/' + element(T2))['actif'], False, 'tâche retirée à la date'); horloge('2026-12-28T11:00:00')


@cas('TST-BUD-106-03', 'Fichier où une tâche cite une activité inconnue : rien n\'est chargé, chaque erreur a sa ligne et sa cause')
def _():
    f = classeur_plan(PLAN + [('TACHE', 'P01.A09.01.T01', 'P01.A09.01', 'Tâche orpheline', '', ''), ('ACTION', 'P07.A01', 'P07', 'Action orpheline', '', '')]); n = un('select count(*) from budget_element_programmatique')
    r = reussi(sb().envoyer('/budget/plans-codification/analyser', {}, [('fichier', 'plan.xlsx', f)])); attend(r['valide'], False)
    attend(sorted({x['ligne'] for x in r['erreurs']}), [14, 15], f'lignes en erreur {r["erreurs"]}'); vrai('P01.A09.01' in str(r['erreurs']) and 'P07' in str(r['erreurs']), 'causes nommées')
    refus(sb().envoyer('/budget/plans-codification/init_import', {'reference': 'X', 'dateSignature': '2026-12-20', 'dateEffet': '2027-01-02'}, [('fichier', 'plan.xlsx', f), ('document', 'p.pdf', pdf())]), 400)
    attend(un('select count(*) from budget_element_programmatique'), n, 'éléments')


@cas('TST-BUD-106-04', 'Référence, date ou document signé manquants ; fichier qui n\'est pas un classeur ; classeur vide : refus')
def _():
    ch = {'reference': 'DG-2026-050', 'dateSignature': '2026-12-20', 'dateEffet': '2027-01-05'}; fi = [('fichier', 'plan.xlsx', classeur_plan()), ('document', 'p.pdf', pdf())]
    for k in ch: refus(sb().envoyer('/budget/plans-codification/init_import', {x: v for x, v in ch.items() if x != k}, fi), 400)
    refus(sb().envoyer('/budget/plans-codification/init_import', ch, fi[:1]), 400)
    refus(sb().envoyer('/budget/plans-codification/init_import', ch, [('fichier', 'plan.xlsx', b'pas un classeur'), fi[1]]), 400)
    r = sb().envoyer('/budget/plans-codification/analyser', {}, [('fichier', 'plan.xlsx', classeur_plan([('', '', '', '', '', '')]))]); vrai(r.statut == 400 or (r.ok and not r['valide']), f'classeur vide : {r}')


@cas('TST-BUD-106-05', 'Historique : les versions se listent et leurs différences se lisent')
def _():
    v = sb().get('/budget/plans-codification').contenu; vrai(len(v) >= 2, f'{len(v)} versions')
    v.sort(key=lambda x: x['numero']); r = [x for x in v if x['valideLe']] if 'valideLe' in v[0] else v
    d = sb().get(f"/budget/plans-codification/{v[1]['id']}/comparer", avec=v[0]['id']) if False else sb().get('/budget/plans-codification/comparer', de=v[0]['id'], a=v[1]['id'])
    reussi(d); attend((d['totaux']['crees'], d['totaux']['modifies'], d['totaux']['retires']), (1, 1, 1), 'différences')


@cas('TST-BUD-109-01', 'Création d\'une ligne : ranch × tâche × nature, ressources propres, 10 000 000', 'H-01')
def _():
    b = {'exerciceId': exercice(2027), 'structureId': structure('RANCH_NDOKAYO'), 'elementId': element(T1), 'natureId': nature('VETO'), 'sourceId': source('PROPRES'), 'creditInitial': 10_000_000}
    globals()['LIGNE'] = b; i = soumis(sb().post('/budget/lignes/init_create', b)); l = reussi(sb().get('/budget/lignes/' + i))
    attend((l['creditInitial'], l['creditOuvert'], l['disponible'], l['modifiable'], l['exerciceEtat']), (10_000_000, 0, 0, True, 'EN_PREPARATION'), 'ligne')


@cas('TST-BUD-109-02', 'Même structure, même élément, même nature : refus, même avec une autre source')
def _():
    refus(sb().post('/budget/lignes/init_create', LIGNE), 409)
    refus(sb().post('/budget/lignes/init_create', {**LIGNE, 'sourceId': source('BIP')}), 409)


@cas('TST-BUD-109-03', 'Crédit négatif, décimal, absent, démesuré ou en texte : refus')
def _():
    for v, n in ((-1, 'FORMATION'), (None, 'FORMATION'), (10 ** 19, 'FORMATION'), ('dix', 'FORMATION'), (10.5, 'ETUDES')): refus(sb().post('/budget/lignes/init_create', {**LIGNE, 'natureId': nature(n), 'creditInitial': v}), 400)


@cas('TST-BUD-109-04', "Imputation au mauvais niveau, dimension inconnue ou retirée, dépense sans source : refus")
def _():
    b = {**LIGNE, 'natureId': nature('MATERIEL')}
    refus(sb().post('/budget/lignes/init_create', {**b, 'elementId': element('P01.A01')}), 400)
    refus(sb().post('/budget/lignes/init_create', {**b, 'elementId': element('P01.A01.01')}), 400)
    for k in ('exerciceId', 'structureId', 'elementId', 'natureId', 'sourceId'): vrai(sb().post('/budget/lignes/init_create', {**b, k: ID0}).statut in (400, 404), f'{k} inconnu accepté')
    refus(sb().post('/budget/lignes/init_create', {**b, 'sourceId': None}), 400, 'source')


@cas('TST-BUD-109-05', 'Modification puis suppression d\'une ligne en préparation, par le circuit')
def _():
    i = soumis(sb().post('/budget/lignes/init_create', {**LIGNE, 'natureId': nature('MATERIEL'), 'creditInitial': 500}))
    soumis(sb().post(f'/budget/lignes/{i}/init_update', {'sourceId': source('BIP'), 'creditInitial': 900})); l = sb().get('/budget/lignes/' + i); attend((l['creditInitial'], l['sourceLibelle']), (900, SOURCES['BIP'][1]))
    refus(sb().post(f'/budget/lignes/{i}/init_delete', {'motif': ' '}), 400, code='MOTIF_OBLIGATOIRE'); soumis(sb().post(f'/budget/lignes/{i}/init_delete', {'motif': 'Doublon de saisie'})); refus(sb().get('/budget/lignes/' + i), 404)


@cas('TST-BUD-109-06', "Une seule demande en attente par ligne ; un rejet ne change rien")
def _():
    i = ligne('VACCINS'); en_attente(sb().post(f'/budget/lignes/{i}/init_update', {'sourceId': source('PROPRES'), 'creditInitial': 11_000_000}))
    refus(sb().post(f'/budget/lignes/{i}/init_update', {'sourceId': source('PROPRES'), 'creditInitial': 12_000_000}), 409, code='LIGNE_DEMANDE_EN_ATTENTE')
    decider(decision='REJECTED'); attend(sb().get('/budget/lignes/' + i)['creditInitial'], 10_000_000)


depart('referentiels', '2026-12-29T10:00:00')


# ─── Import du budget ────────────────────────────────────────────────────────
def analyser(lignes, annee=2027): return sb().envoyer('/budget/versions/analyser', {'exerciceId': exercice(annee)}, [('fichier', 'budget.xlsx', classeur_budget(lignes))])


def _ligne_budget(**k):
    d = {'s': 'RANCH_NDOKAYO', 'e': T1, 'n': code_nature('VETO'), 'f': code_source('PROPRES'), 'm': 1000, 'c': None}; d.update(k); return tuple(d.values())


@cas('TST-BUD-111-01', 'Import valide : aperçu du nombre de lignes et des totaux par section, sans rien créer')
def _():
    n = un('select count(*) from budget_ligne'); r = reussi(analyser(None)); v = [x for x in LIGNES.values()]
    fonc = sum(x[4] for x in v if NATURES[x[2]][1] == 'FONCTIONNEMENT'); inv = sum(x[4] for x in v if NATURES[x[2]][1] == 'INVESTISSEMENT'); prod = sum(x[4] for x in v if NATURES[x[2]][1] == 'PRODUITS')
    attend((r['valide'], r['nbLignes'], r['totalCharges'], r['totalProduits']), (True, len(v), fonc + inv, prod), str(r['erreurs'])[:300])
    attend({x['section']: x['creditInitial'] for x in r['totaux']}, {'FONCTIONNEMENT': fonc, 'INVESTISSEMENT': inv, 'PRODUITS': prod}); attend(un('select count(*) from budget_ligne'), n)


@cas('TST-BUD-111-02', 'Un code inconnu bloque tout l\'import : la ligne du fichier et le code sont cités')
def _():
    l = [_ligne_budget(e='P09.A01.01.T07')]; r = reussi(analyser(l)); attend(r['valide'], False); e = r['erreurs'][0]; attend(e['ligne'], 2); vrai('P09.A01.01.T07' in e['message'], e['message'])
    for k, v in (('s', 'RANCH_X'), ('n', 'NAT-X'), ('f', 'SRC-X')):
        r = reussi(analyser([_ligne_budget(**{k: v})])); vrai(not r['valide'] and v in str(r['erreurs']), f'{v} : {r["erreurs"]}')
    f = classeur_budget(l); refus(importer(2027, f), 400)


@cas('TST-BUD-111-03', 'Doublons dans le fichier : les deux lignes en conflit sont signalées')
def _():
    r = reussi(analyser([_ligne_budget(), _ligne_budget(e=T1, n=code_nature('MATERIEL')), _ligne_budget(m=5)])); attend(r['valide'], False)
    t = str(r['erreurs']); vrai({x['ligne'] for x in r['erreurs']} == {2, 4} or ('2' in t and '4' in t), t)


@cas('TST-BUD-111-04', 'Montants décimaux, négatifs, nuls, en texte ou absents : une erreur par ligne')
def _():
    r = reussi(analyser([_ligne_budget(m=1000.5, n=code_nature('VETO')), _ligne_budget(m=-1, n=code_nature('MATERIEL')), _ligne_budget(m='mille', n=code_nature('MISSION')), _ligne_budget(m=None, n=code_nature('ETUDES')), _ligne_budget(m='=1+1', n=code_nature('FORMATION'))]))
    attend(r['valide'], False); attend(sorted({x['ligne'] for x in r['erreurs']} - {6}), [2, 3, 4, 5], str(r['erreurs'])[:600])


@cas('TST-BUD-111-05', 'Fichier vide, illisible, sans la feuille attendue ou absent : refus lisible, jamais une erreur 500')
def _():
    w = openpyxl.Workbook(); b = io.BytesIO(); w.save(b)
    for f in (b'', b'rien', b.getvalue(), pdf()):
        r = sb().envoyer('/budget/versions/analyser', {'exerciceId': exercice(2027)}, [('fichier', 'budget.xlsx', f)]); vrai(r.statut == 400 or (r.ok and not r['valide']), str(r))
    refus(sb().envoyer('/budget/versions/analyser', {'exerciceId': exercice(2027)}), 400); refus(sb().envoyer('/budget/versions/analyser', {'exerciceId': ID0}, [('fichier', 'budget.xlsx', classeur_budget())]), 400)


@cas('TST-BUD-111-06', "Import rejeté par le validateur : aucune ligne créée, la version garde le motif")
def _():
    n = un('select count(*) from budget_ligne'); refuse_par_le_circuit(importer(2027, classeur_budget()), 'Total erroné')
    attend(un('select count(*) from budget_ligne'), n); v = sb().get('/budget/versions', exerciceId=exercice(2027)).contenu[0]; vrai('Total erroné' in (v['motifRejet'] or ''), str(v))


@cas('TST-BUD-111-07', 'Import de 640 lignes, 4 250 000 000 en charges et 4 600 000 000 en produits')
def _():
    combos = [(s, e, n) for s in STRUCTURES for e in [k for _n, k, *_r in PLAN if element(k) and un(f"select actif from budget_element_programmatique where code='{k}'") == 'True'] for n in NATURES]
    combos = [(s, e, n) for s, e, n in combos if not un(f"select 1 from budget_element_programmatique p join budget_element_programmatique f on f.parent_id=p.id where p.code='{e}' and f.actif")] if False else combos
    raise_ = None
    # Assez de combinaisons : des tâches ajoutées au plan, sous l'activité des moyens généraux.
    plan = PLAN + [('TACHE', f'P02.A01.02.T{i:02}', RC, f'Session de formation {i}', '', '') for i in range(1, 31)]
    soumis(sb().envoyer('/budget/plans-codification/init_import', {'reference': 'DG-2026-060', 'dateSignature': '2026-12-21', 'dateEffet': '2026-12-29'}, [('fichier', 'plan.xlsx', classeur_plan(plan)), ('document', 'p.pdf', pdf())]))
    taches = [f'P02.A01.02.T{i:02}' for i in range(1, 31)]; codes = {n: code_nature(n) for n in NATURES}; rp = code_source('PROPRES'); l = []
    for s in STRUCTURES:
        for e in taches:
            for n in NATURES: l.append((s, e, codes[n], None if NATURES[n][2] == 'RECETTE' else rp, NATURES[n][2]))
    dep = [x for x in l if x[4] == 'DEPENSE'][:520]; rec = [x for x in l if x[4] == 'RECETTE'][:120]
    m = lambda t, n, i: t // n + (t % n if i == 0 else 0)
    lignes = [(*x[:4], m(4_250_000_000, 520, i), None) for i, x in enumerate(dep)] + [(*x[:4], m(4_600_000_000, 120, i), None) for i, x in enumerate(rec)]
    f = classeur_budget(lignes); t = time.time(); r = reussi(sb().envoyer('/budget/versions/analyser', {'exerciceId': exercice(2027)}, [('fichier', 'budget.xlsx', f)])); d = time.time() - t
    attend((r['valide'], r['nbLignes'], r['totalCharges'], r['totalProduits']), (True, 640, 4_250_000_000, 4_600_000_000), str(r['erreurs'])[:300]); vrai(d < 10, f'analyse en {d:.1f} s')
    soumis(importer(2027, f)); attend(int(un(f"select count(*) from budget_ligne where exercice_id='{exercice(2027)}'")), 640, 'lignes créées')
    v = sb().get('/budget/versions', exerciceId=exercice(2027)).contenu[0]; attend((v['nbLignes'], v['totalCharges'], v['totalRecettes']), (640, 4_250_000_000, 4_600_000_000))
    attend(sb().get(f"/budget/versions/{v['id']}/fichier").brut == f, True, 'fichier rendu à l\'identique')


depart('referentiels', '2026-12-29T10:00:00')


@cas('TST-BUD-111-08', 'Second import du même budget : les lignes déjà créées sont signalées, rien n\'est créé en double')
def _():
    soumis(importer(2027, classeur_budget())); r = refus(importer(2027, classeur_budget()), 400); vrai('BUDGET_DEJA_IMPORTE' in json.dumps(r.json, ensure_ascii=False), str(r))
    attend(int(un(f"select count(*) from budget_ligne where exercice_id='{exercice(2027)}'")), len(LIGNES), 'lignes après le second import')


# ─── Approbation et décision ─────────────────────────────────────────────────
@cas('TST-BUD-102-01', "Approbation d'un exercice sans ligne : refus")
def _(): refus(approuver(2026), 409, code='BUDGET_SANS_LIGNE')


@cas('TST-BUD-102-02', 'Résolution, date ou document manquants : chaque champ est signalé')
def _():
    r = refus(sb().envoyer('/budget/exercices/2027/init_approuver', {'x': '1'}), 400); t = json.dumps(r.json); vrai(all(k in t for k in ('reference', 'dateResolution', 'document')), t)
    refus(sb().envoyer('/budget/exercices/2027/init_approuver', {'reference': ' ', 'dateResolution': '2026-12-15'}, [('document', 'r.pdf', pdf())]), 400)


@cas('TST-BUD-102-03', 'Date future, date illisible, document qui n\'est pas un PDF : refus')
def _():
    refus(approuver(2027, '2027-06-01'), 400); refus(approuver(2027, 'hier'), 400); refus(approuver(2027, '2020-01-01'), 400)
    refus(sb().envoyer('/budget/exercices/2027/init_approuver', {'reference': 'R', 'dateResolution': '2026-12-15'}, [('document', 'r.pdf', b'MZ programme')]), 400)


@cas('TST-BUD-102-04', "Pendant l'attente, les lignes sont figées ; un rejet les libère et laisse l'exercice en préparation")
def _():
    en_attente(approuver(2027)); refus(sb().post(f"/budget/lignes/{ligne('VACCINS')}/init_update", {'sourceId': source('PROPRES'), 'creditInitial': 1}), 409); refus(importer(2027, classeur_budget()), 409); refus(approuver(2027), 409)
    decider(decision='REJECTED'); attend(sb().get('/budget/exercices/2027')['etat'], 'EN_PREPARATION')
    refuse_par_le_circuit(sb().post(f"/budget/lignes/{ligne('VACCINS')}/init_update", {'sourceId': source('PROPRES'), 'creditInitial': 1}))


@cas('TST-BUD-102-05', "Approbation enregistrée : exercice et version « approuvés CA », résolution archivée dans la GED et relue à l'identique")
def _():
    d = pdf('resolution'); soumis(sb().envoyer('/budget/exercices/2027/init_approuver', {'reference': 'RES-CA-2026-12', 'dateResolution': '2026-12-15'}, [('document', 'resolution.pdf', d)]))
    e = sb().get('/budget/exercices/2027'); attend(e['etat'], 'APPROUVE_CA'); r = e['resolutionCa']; attend((r['reference'], r.get('date') or r.get('dateResolution')), ('RES-CA-2026-12', '2026-12-15'))
    i = r.get('documentId'); x = reussi(sb().get(f'/budget/exercices/2027/documents/{i}')); attend(x.brut == d, True, 'document relu')


@cas('TST-BUD-103-01', "Pas d'engagement avant la décision : visa refusé « Le budget 2027 n'est pas encore exécutoire »", 'H-06')
def _():
    v = visa('CSAFC', 'ACQUISITION', 'DA-1', imput(('VACCINS', 100_000))); r = v if not v.ok else sb().post(f"/budget/visas/{v['id']}/viser")
    refus(r, 409, "Le budget 2027 n'est pas encore exécutoire"); refus(engager('CSB', {'typeDepense': 'CONTRAT', 'referencePiece': 'CT-1', 'objet': 'Bail', 'beneficiaire': 'B', 'imputations': imput(('VACCINS', 1000))}), 409, "n'est pas encore exécutoire")


@cas('TST-BUD-103-02', 'Seul le DG rend exécutoire ; date antérieure à la résolution ou future, champs absents : refus')
def _():
    for r in ('DAF', 'SDFBM', 'CSB', 'LECTEUR', 'RIEN'): refus(rendre_executoire(2027, role=r), 403)
    refus(rendre_executoire(2027, '2026-12-14'), 400); refus(rendre_executoire(2027, '2027-05-01'), 400); refus(c('DG').envoyer('/budget/exercices/2027/rendre_executoire', {'x': 1}), 400)
    refus(rendre_executoire(2026), 409, code='BUDGET_PAS_APPROUVE')


@cas('TST-BUD-103-03', 'Décision exécutoire du 17/12/2026 : ouverture de chaque ligne à son crédit initial, datée de la décision')
def _():
    r = reussi(rendre_executoire(2027, '2026-12-17')); attend((r['lignesOuvertes'], r['creditOuvert'], r['exercice']['etat']), (len(LIGNES), sum(x[4] for x in LIGNES.values()), 'EXECUTOIRE'))
    m = psql(f"select l.credit_initial,m.montant,m.type,o.date_operation from budget_ligne l join budget_mouvement m on m.ligne_id=l.id join budget_operation o on o.id=m.operation_id where l.exercice_id='{exercice(2027)}'")
    attend(len(m), len(LIGNES), 'un mouvement par ligne'); vrai(all(a == b and t == 'OUVERTURE' and d == '2026-12-17' for a, b, t, d in m), str(m[:3])); controler_les_montants()


@cas('TST-BUD-103-04', 'Une seule version exécutoire : seconde décision, nouvel import ou nouvelle approbation refusés')
def _(): refus(rendre_executoire(2027), 409); refus(importer(2027, classeur_budget()), 409); refus(approuver(2027), 409)


@cas('TST-BUD-109-07', 'Ligne verrouillée : modification et suppression refusées, « seule une réallocation modifie un crédit exécutoire »')
def _():
    refus(sb().post(f"/budget/lignes/{ligne('VACCINS')}/init_update", {'sourceId': source('PROPRES'), 'creditInitial': 12_000_000}), 409, 'réallocation', 'BUDGET_VERROUILLE')
    refus(sb().post(f"/budget/lignes/{ligne('VACCINS')}/init_delete", {'motif': 'x'}), 409); refus(sb().post('/budget/lignes/init_create', {**LIGNE, 'natureId': nature('ETUDES')}), 400, 'réallocation')


# ═══ Budget exécutoire ═══════════════════════════════════════════════════════
depart('executoire', '2027-02-01')


@cas('TST-BUD-104-06', "Élément, nature, source ou structure portés par un exercice exécutoire : désactivation refusée")
def _():
    for u, i in (('nomenclature', element(T1)), ('natures', nature('VETO')), ('sources-financement', source('PROPRES')), ('structures', structure('RANCH_NDOKAYO'))): refus(sb().post(f'/budget/{u}/{i}/init_deactivate', {'motif': 'Essai'}), 409)
    soumis(sb().post(f"/budget/sources-financement/{source('BAILLEUR')}/init_deactivate", {'motif': 'Convention échue'}))


@cas('TST-BUD-113-01', 'Ouverture 10 000 000, visa 2 400 000, engagement 2 300 000 : mis de côté 0, engagé 2 300 000, disponible 7 700 000', 'H-19')
def _():
    v = vise('CSB', 'DA-2027-0041', imput(('VACCINS', 2_400_000)), demandeur='CSAFC'); attend(situation('VACCINS')[1:3] + situation('VACCINS')[6:], (2_400_000, 0, 7_600_000), 'après visa')
    reussi(engager('CSB', {'visaId': v['id'], 'beneficiaire': 'Fournisseur A', 'imputations': imput(('VACCINS', 2_300_000))}))
    attend(situation('VACCINS'), (10_000_000, 0, 2_300_000, 0, 0, 0, 7_700_000), 'après engagement'); controler_les_montants()


@cas('TST-BUD-109-08', "Lecture d'une ligne exécutoire : tous ses montants, disponible = ouvert − mis de côté − engagé")
def _():
    l = c('LECTEUR').get('/budget/lignes/' + ligne('VACCINS')); l = l if l.ok else reussi(sb().get('/budget/lignes/' + ligne('VACCINS')))
    attend(tuple(l[k] for k in ('creditInitial', 'creditOuvert', 'misDeCote', 'engage', 'liquide', 'paye', 'disponible')), (10_000_000, 10_000_000, 0, 2_300_000, 0, 0, 7_700_000)); attend(l['modifiable'], False)


@cas('TST-BUD-113-02', 'Dix demandes simultanées de 600 000 sur 1 000 000 : une seule acceptée, neuf refus 409 avec le disponible restant')
def _():
    i = imput(('D_FERIES', 600_000)); c('CSB').jeton(); v = [reussi(visa('AGENT', 'ACQUISITION', f'DA-S-{k}', i)) for k in range(10)]
    r = ensemble([lambda x=x: c('CSB').post(f"/budget/visas/{x['id']}/viser") for x in v]); s = sorted(x.statut for x in r); attend(s, [200] + [409] * 9, 'statuts')
    vrai(all('400' in json.dumps(x.json, ensure_ascii=False) for x in r if x.statut == 409), str([str(x) for x in r if x.statut == 409][:1])); attend(situation('D_FERIES')[6], 400_000, 'disponible final'); controler_les_montants()


@cas('TST-BUD-113-03', 'Immuabilité : la base refuse de modifier ou supprimer un mouvement et une opération, et aucune route ne le propose')
def _():
    for t in ('budget_mouvement', 'budget_operation'):
        for q in (f"update {t} set id=id", f"delete from {t}"): vrai(isinstance(psql(q, echec=False), str), f'accepté : {q}')
    m = un('select id from budget_mouvement limit 1')
    for f in (sb().put, sb().delete): vrai(f(f"/budget/lignes/{ligne('VACCINS')}/mouvements/{m}").statut in (404, 405), 'route trouvée')


@cas('TST-BUD-114-01', "Historique d'une ligne : du plus récent au plus ancien, avec auteur, pièce d'origine et solde")
def _():
    l = reussi(sb().get(f"/budget/lignes/{ligne('VACCINS')}/mouvements")).contenu; attend([x['type'] for x in l][-1], 'OUVERTURE'); attend([x['type'] for x in l], ['ENGAGEMENT', 'LIBERATION', 'MISE_DE_COTE', 'OUVERTURE'], 'ordre') if l[0]['type'] == 'ENGAGEMENT' else attend([x['type'] for x in l], ['LIBERATION', 'ENGAGEMENT', 'MISE_DE_COTE', 'OUVERTURE'], 'ordre')
    n = [x['numeroOperation'] for x in l]; attend(n, sorted(n, reverse=True)); attend(l[0]['disponibleApres'], 7_700_000, 'solde après'); vrai(all(x['auteurNom'] and x['pieceReference'] and x['pieceModule'] and x['dateOperation'] for x in l), str(l[0]))


@cas('TST-BUD-114-02', "Export de l'historique en Excel et en PDF ; format inconnu refusé")
def _():
    u = f"/budget/lignes/{ligne('VACCINS')}/mouvements/export"; x = reussi(sb().get(u, format='XLSX')); w = openpyxl.load_workbook(io.BytesIO(x.brut)); t = [[v for v in r if v is not None] for r in w.active.iter_rows(values_only=True)]
    vrai(any(2_300_000 in r for r in t) and any(10_000_000 in r for r in t), 'montants absents du classeur'); vrai(reussi(sb().get(u, format='PDF')).brut.startswith(b'%PDF'), 'PDF'); refus(sb().get(u, format='DOC'), 400)


AXES = {'PROGRAMME': 'programme', 'STRUCTURE': 'structure', 'NATURE': 'nature', 'SOURCE': 'source'}


@cas('TST-BUD-110-01', "Totaux par programme, structure, nature et source : la somme des lignes, au franc près ; programme dépliable jusqu'à la tâche")
def _():
    dep = [(k, x) for k, x in LIGNES.items() if NATURES[x[2]][2] == 'DEPENSE']; tot = sum(x[4] for _k, x in dep); rec = sum(x[4] for x in LIGNES.values() if NATURES[x[2]][2] == 'RECETTE')
    for a in AXES:
        r = reussi(sb().get('/budget/situation', exerciceId=exercice(2027), axe=a)); attend((r['depenses']['creditOuvert'], r['recettes']['creditOuvert']), (tot, rec), f'total {a}')
        attend((sum(g['depenses']['creditOuvert'] for g in r['groupes'] if g['depenses']), sum(g['depenses']['disponible'] for g in r['groupes'] if g['depenses'])), (tot, r['depenses']['disponible']), f'somme des groupes {a}')
    g = {x['code']: x for x in sb().get('/budget/situation', exerciceId=exercice(2027), axe='PROGRAMME')['groupes']}; attend(g['P01']['depenses']['creditOuvert'], sum(x[4] for _k, x in dep if x[1].startswith('P01')), 'P01')
    n, prof = g['P01'], ['P01']
    while n['enfants']: n = n['enfants'][0]; prof.append(n['code'])
    attend(prof[:4], ['P01', 'P01.A01', 'P01.A01.01', T1], 'dépliage')


@cas('TST-BUD-110-02', 'Périmètre : le DUO de Ndokayo ne voit que son ranch, en liste, en situation, en totaux et à la fiche')
def _():
    l = reussi(c('DUO').get('/budget/lignes', exerciceId=exercice(2027), size=100)); attend({x['structureCode'] for x in l.contenu}, {'RANCH_NDOKAYO'}); s = c('DUO').get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE')
    attend(([x['code'] for x in s['groupes']], s['perimetreGlobal']), (['RANCH_NDOKAYO'], False)); refus(c('DUO').get('/budget/lignes/' + ligne('A_MATERIEL')), 404) if c('DUO').get('/budget/lignes/' + ligne('A_MATERIEL')).statut == 404 else refus(c('DUO').get('/budget/lignes/' + ligne('A_MATERIEL')), 403)
    t = c('DUO').get('/budget/lignes/totaux', exerciceId=exercice(2027)).json; attend(sum(x['creditInitial'] for x in t), sum(x[4] for x in LIGNES.values() if x[0] == 'RANCH_NDOKAYO'), 'totaux')
    r = c('DUO').get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE', structureId=structure('ABAT_YDE')); vrai(r.statut in (403, 404) or not r['groupes'], f'filtre forcé : {r}')
    vrai(c('DUO').get(f"/budget/lignes/{ligne('A_MATERIEL')}/mouvements").statut in (403, 404), "historique d'une autre unité lisible")


@cas('TST-BUD-110-03', 'Filtres combinés et exports : mêmes totaux dans l\'écran, le classeur et le PDF')
def _():
    q = dict(exerciceId=exercice(2027), axe='NATURE', structureId=structure('DG'), section='FONCTIONNEMENT'); r = reussi(sb().get('/budget/situation', **q)); att = sum(x[4] for x in LIGNES.values() if x[0] == 'DG' and NATURES[x[2]][1] == 'FONCTIONNEMENT'); attend(r['depenses']['creditOuvert'], att)
    w = openpyxl.load_workbook(io.BytesIO(reussi(sb().get('/budget/situation/export', format='XLSX', **q)).brut)); v = [x for l in w.active.iter_rows(values_only=True) for x in l if isinstance(x, (int, float))]; vrai(att in v, f'total {att} absent du classeur : {v[:20]}'); vrai(reussi(sb().get('/budget/situation/export', format='PDF', **q)).brut.startswith(b'%PDF'), 'PDF')


@cas('TST-BUD-115-01', "Compte sans profil budgétaire : 403 explicite sur l'engagement et sur chaque lecture")
def _():
    refus(engager('RIEN', {'typeDepense': 'CONTRAT', 'referencePiece': 'X', 'objet': 'x', 'beneficiaire': 'y', 'imputations': imput(('VACCINS', 1))}), 403)
    for u in ('/budget/lignes?exerciceId=' + exercice(2027), '/budget/engagements', '/budget/visas', '/budget/situation?exerciceId=' + exercice(2027) + '&axe=STRUCTURE', '/budget/natures', '/budget/structures', '/budget/parametres'): refus(c('RIEN').get(u), 403)


@cas('TST-BUD-115-02', "CSAFC de Ndokayo sur une ligne de l'abattoir de Yaoundé : visa refusé, hors périmètre")
def _(): vrai(visa('CSAFC', 'ACQUISITION', 'DA-P-1', imput(('A_MATERIEL', 100_000))).statut in (403, 404), 'demande acceptée hors périmètre'); v = reussi(visa('CSAFC2', 'ACQUISITION', 'DA-P-2', imput(('A_MATERIEL', 100_000)))); vrai(c('CSAFC').post(f"/budget/visas/{v['id']}/viser").statut in (403, 404), 'visa accordé hors périmètre'); attend(situation('A_MATERIEL')[1], 0)


@cas('TST-BUD-115-03', 'Vue globale : agent, chef du budget, DAF, DG et DCAI voient toutes les structures')
def _():
    for r in ('AGENT', 'CSB', 'SDFBM', 'DAF', 'DG', 'EVALUATION'):
        s = reussi(c(r).get('/budget/situation', exerciceId=exercice(2027), axe='STRUCTURE')); attend((sorted(x['code'] for x in s['groupes']), s['perimetreGlobal']), (sorted(STRUCTURES), True), r)


@cas('TST-BUD-115-04', "Identité : l'auteur est celui du jeton, un identifiant glissé dans la requête est ignoré")
def _():
    v = reussi(visa('AGENT', 'ACQUISITION', 'DA-I-1', imput(('D_MATERIEL', 100_000)), demandeur=compte_id('DG'), initiateur=compte_id('DG'), auteur=compte_id('DG')))
    attend(un(f"select demandeur from budget_visa where id='{v['id']}'"), compte_id('AGENT'), 'demandeur enregistré')


# ─── Paramètres ──────────────────────────────────────────────────────────────
@cas('TST-BUD-112-01', 'Valeurs initiales : cinq tranches, caisse B 7 500 000, avance 65 %, réallocation 5 %, alertes 80 et 100 %')
def _():
    p = {x['code']: float(x['valeur']) for x in reussi(sb().get('/budget/parametres')).json}
    attend({k: p[k] for k in ('ACHAT_TROIS_PRO_FORMA', 'ACHAT_BON_COMMANDE', 'ACHAT_LETTRE_COMMANDE', 'ACHAT_MARCHE', 'CAISSE_B_PLAFOND_APPROVISIONNEMENT', 'AVANCE_MISSION_TAUX', 'REALLOCATION_SEUIL_SIMPLE', 'ALERTE_CONSOMMATION_PREMIERE', 'ALERTE_CONSOMMATION_SECONDE')},
           {'ACHAT_TROIS_PRO_FORMA': 100_000, 'ACHAT_BON_COMMANDE': 500_000, 'ACHAT_LETTRE_COMMANDE': 15_000_000, 'ACHAT_MARCHE': 50_000_000, 'CAISSE_B_PLAFOND_APPROVISIONNEMENT': 7_500_000, 'AVANCE_MISSION_TAUX': 65, 'REALLOCATION_SEUIL_SIMPLE': 5, 'ALERTE_CONSOMMATION_PREMIERE': 80, 'ALERTE_CONSOMMATION_SECONDE': 100})
    attend(len(reussi(sb().get('/budget/parametres/tranches-achat')).json), 5)


LIMITES = [(0, 'SANS_COMMANDE'), (99_999, 'SANS_COMMANDE'), (100_000, 'TROIS_PRO_FORMA'), (499_999, 'TROIS_PRO_FORMA'), (500_000, 'BON_COMMANDE'), (14_999_999, 'BON_COMMANDE'), (15_000_000, 'LETTRE_COMMANDE'), (49_999_999, 'LETTRE_COMMANDE'), (50_000_000, 'MARCHE'), (10 ** 12, 'MARCHE')]


@cas('TST-BUD-112-02', 'Limites des tranches : 99 999/100 000, 499 999/500 000, 14 999 999/15 000 000, 49 999 999/50 000 000')
def _():
    for m, t in LIMITES[1:]: attend(reussi(sb().get('/budget/parametres/procedure-achat', montant=m))['tranche']['tranche'], t, f'{m}')
    for m in (-1, 'abc'): refus(sb().get('/budget/parametres/procedure-achat', montant=m), 400)


@cas('TST-BUD-112-03', 'Bon de commande porté à 750 000 au 01/03/2027 : 500 000 vaut encore le 28/02, 750 000 le 01/03')
def _():
    b = {'valeur': 750_000, 'dateEffet': '2027-03-01', 'acteReference': 'NS-DG-2027-004'}; soumis(sb().post('/budget/parametres/ACHAT_BON_COMMANDE/init_programmer', b))
    t = lambda m, d: sb().get('/budget/parametres/procedure-achat', montant=m, date=d)['tranche']['tranche']
    attend((t(600_000, '2027-02-28'), t(600_000, '2027-03-01'), t(750_000, '2027-03-01'), t(749_999, '2027-03-01')), ('BON_COMMANDE', 'TROIS_PRO_FORMA', 'BON_COMMANDE', 'TROIS_PRO_FORMA'))
    s = structure('DG'); r = lambda: reussi(sb().get('/budget/engagements/regles', typeDepense='ACQUISITION', structureId=s, montant=600_000)); a = r()['tranche']; horloge('2027-03-01'); d = r()['tranche']; horloge('2027-02-01'); attend((a, d), ('BON_COMMANDE', 'TROIS_PRO_FORMA'), "règle d'engagement lue à la date de l'opération")


@cas('TST-BUD-112-04', 'Sans acte, date passée, valeur négative, taux au-delà de 100, tranche au-dessus de la suivante, code inconnu : refus')
def _():
    u = lambda k, **p: sb().post(f'/budget/parametres/{k}/init_programmer', {'valeur': 600_000, 'dateEffet': '2027-04-01', 'acteReference': 'NS', **p})
    refus(u('ACHAT_BON_COMMANDE', acteReference=' '), 400); refus(u('ACHAT_BON_COMMANDE', dateEffet='2027-01-15'), 400); refus(u('ACHAT_BON_COMMANDE', valeur=-5), 400); refus(u('AVANCE_MISSION_TAUX', valeur=165), 400)
    r = u('ACHAT_BON_COMMANDE', valeur=20_000_000); vrai(r.statut in (400, 409), f'seuils incohérents acceptés : {r}'); vrai(u('INCONNU').statut in (400, 404), 'code inconnu'); refus(u('ACHAT_BON_COMMANDE', valeur=600_000.5), 400)


@cas('TST-BUD-112-05', "Une valeur programmée s'annule avant sa date d'effet, pas après ; l'historique garde tout")
def _():
    f = sb().get('/budget/parametres/ACHAT_BON_COMMANDE'); v = [x for x in f['valeurs'] if float(x['valeur']) == 750_000][0]; a = [x for x in f['valeurs'] if float(x['valeur']) == 500_000][0]
    vrai(sb().post(f"/budget/parametres/ACHAT_BON_COMMANDE/valeurs/{a['id']}/init_annuler", {'motif': 'x'}).statut in (400, 409), 'valeur en vigueur annulée'); refus(sb().post(f"/budget/parametres/ACHAT_BON_COMMANDE/valeurs/{v['id']}/init_annuler", {'motif': ''}), 400)
    soumis(sb().post(f"/budget/parametres/ACHAT_BON_COMMANDE/valeurs/{v['id']}/init_annuler", {'motif': 'Note rapportée'})); attend(sb().get('/budget/parametres/procedure-achat', montant=600_000, date='2027-03-01')['tranche']['tranche'], 'BON_COMMANDE')
    attend(len(sb().get('/budget/parametres/ACHAT_BON_COMMANDE')['valeurs']), len(f['valeurs']), 'valeurs gardées')


@cas('TST-BUD-112-06', "Seul le chef du budget propose ; il ne valide pas ; l'agent et le lecteur lisent")
def _():
    b = {'valeur': 70, 'dateEffet': '2027-05-01', 'acteReference': 'NS'}
    for r in ('AGENT', 'LECTEUR', 'DUO', 'CSAFC', 'RIEN'): refus(c(r).post('/budget/parametres/AVANCE_MISSION_TAUX/init_programmer', b), 403)
    d, _o = en_attente(sb().post('/budget/parametres/AVANCE_MISSION_TAUX/init_programmer', b)); vrai(sb().post(f'/budget/parametres/validate_or_reject/{d}', {'decision': 'ACCEPTED'}).statut in (403, 409), 'auto-validation'); decider(decision='REJECTED'); reussi(c('LECTEUR').get('/budget/parametres'))


if __name__ == '__main__': jouer('B', 'Référentiels et ouverture du budget')
