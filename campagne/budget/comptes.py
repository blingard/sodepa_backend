"""Comptes de la campagne : un titulaire par profil budgétaire, rattachés par les vrais circuits.

Les rôles désignent des postes, jamais des personnes : l'identifiant du titulaire est lu en base.
"""
from outil import *

# rôle : (code du poste, profil à rattacher ou None s'il l'est d'office)
ROLES = {
    'DG': ('POSTE_DG', None), 'DAF': ('POSTE_DIRECTEUR_DAF', None), 'SDFBM': ('POSTE_SD_FBM', None), 'CSB': ('POSTE_CHEF_BUDGET', None),
    'DUO': ('POSTE_DIR_RANCH_NDOKAYO', 'PROFIL_DUO'), 'DUO2': ('POSTE_DIR_ABAT_YDE', 'PROFIL_DUO'),
    'MARCHES': ('POSTE_CHEF_MARCHES', 'PROFIL_CHEF_MARCHES_BUDGET'), 'TRESORERIE': ('POSTE_CHEF_FIN', 'PROFIL_TRESORERIE_BUDGET'),
    'COMITE': ('POSTE_CHEF_CPE', 'PROFIL_COMITE_REALLOCATION'), 'SECRETARIAT': ('POSTE_ATTACHE_DIR', 'PROFIL_SECRETARIAT_DG_BUDGET'),
    'PROGRAMME': ('POSTE_CHEF_RANCHS', 'PROFIL_CHEF_PROGRAMME'), 'PROGRAMME2': ('POSTE_SD_COMM', 'PROFIL_CHEF_PROGRAMME'),
    'DPD': ('POSTE_CHEF_DPD', 'PROFIL_DPD_BUDGET'), 'CSPP': ('POSTE_DPD_CSPP_1', 'PROFIL_DPD_BUDGET'),
    'EVALUATION': ('POSTE_CHEF_DCAI', 'PROFIL_EVALUATION_BUDGET'), 'LECTEUR': ('POSTE_CHEF_COMPTA', 'PROFIL_LECTEUR_BUDGET'),
    'RIEN': ('POSTE_CHEF_COURRIER', None),
}
# service administratif et financier à créer sous une unité opérationnelle : le CSAFC y travaille
SERVICES = {'RANCH_NDOKAYO': 'Service administratif et financier du ranch de Ndokayo', 'ABAT_YDE': "Service administratif et financier de l'abattoir de Yaoundé"}
# rôle : (intitulé du poste à créer, unité, profil, poste actuel de l'employé qui l'occupera par intérim)
NOUVEAUX = {
    'AGENT': ('Agent du Service du Budget 1', 'SERV_BUDGET', 'PROFIL_AGENT_BUDGET', 'POSTE_CI_1'),
    'AGENT2': ('Agent du Service du Budget 2', 'SERV_BUDGET', 'PROFIL_AGENT_BUDGET', 'POSTE_CI_2'),
    'CSAFC': ('Chef du Service administratif, financier et comptable du ranch de Ndokayo', SERVICES['RANCH_NDOKAYO'], 'PROFIL_CSAFC', 'POSTE_AUDITEUR_1'),
    'CSAFC2': ("Chef du Service administratif, financier et comptable de l'abattoir de Yaoundé", SERVICES['ABAT_YDE'], 'PROFIL_CSAFC', 'POSTE_AUDITEUR_2'),
}
MAKER, CHECKER = Compte('admin_maker', 'racine initiatrice'), Compte('admin_checker', 'racine validatrice')
_cache = {}


def titulaire(code_poste):
    l = psql(f"select u.username from affectations_postes a join postes p on p.id=a.poste_id join rh_employes e on e.id=a.employe_id join utilisateurs u on u.id=e.utilisateur_id "
             f"where p.code_poste='{code_poste}' and a.statut='ACTIF' order by a.type_affectation desc limit 1")
    return l[0][0] if l else None


def poste_de(role):
    if role in ROLES: return ROLES[role][0]
    return un("select code_poste from postes where intitule='%s'" % NOUVEAUX[role][0].replace("'", "''"))


def c(role):
    """Le compte du titulaire d'un rôle."""
    if role not in _cache: _cache[role] = Compte(titulaire(poste_de(role)), role)
    return _cache[role]


def poste_id(code): return un(f"select id from postes where code_poste='{code}'")
def unite_id(code):
    q = code.replace("'", "''")
    return un(f"select id from unites_organisationnelles where code='{q}' or intitule='{q}'")
def compte_id(role): return un(f"select id from utilisateurs where username='{c(role).identifiant}'")


def messages(role, contient=''):
    """Messages reçus dans l'application par ce titulaire, du plus ancien au plus récent."""
    return [x[0].replace('\u202f', ' ').replace('\xa0', ' ') for x in psql(f"select coalesce(sujet,'')||' : '||coalesce(message_corps,'') from sys_notifications where destinataire_utilisateur_id='{compte_id(role)}' order by date_envoi")
            if contient.lower() in x[0].replace('\u202f', ' ').replace('\xa0', ' ').lower()]


def _circuit(r, quoi):
    reussi(r)
    for e, qui, x in decider('%', tours=6):
        if x is None or not x.ok: print('   ', quoi, e, 'sans destinataire' if x is None else x)


def preparer():
    ignorer_les_taches_en_cours()
    for parent, intitule in SERVICES.items():
        if not unite_id(intitule):
            _circuit(MAKER.post('/organigramme/unites', {'intitule': intitule, 'typeUnite': 'SERVICE', 'parentId': unite_id(parent), 'localisation': un(f"select coalesce(localisation,'Yaoundé') from unites_organisationnelles where code='{parent}'")}), 'service de ' + parent)
        print(intitule, psql("select code,statut from unites_organisationnelles where intitule='%s'" % intitule.replace("'", "''")))
    for role, (intitule, unite, profil, origine) in NOUVEAUX.items():
        if not poste_de(role):
            _circuit(MAKER.post('/organigramme/postes', {'intitule': intitule, 'uniteOrganisationnelleId': unite_id(unite), 'effectifAutorise': 1, 'categorieConvention': 'AGENT_DE_MAITRISE', 'descriptionMission': 'Poste créé pour la campagne de tests', 'permissions': []}), 'poste ' + role)
        code = poste_de(role)
        if not code: print('poste non créé :', role); continue
        if not titulaire(code):
            emp = un(f"select a.employe_id from affectations_postes a join postes p on p.id=a.poste_id where p.code_poste='{origine}' and a.statut='ACTIF' limit 1")
            _circuit(MAKER.post('/organigramme/affectations', {'employeId': emp, 'posteId': poste_id(code), 'typeAffectation': 'INTERIMAIRE', 'dateDebut': '2025-01-01', 'dateFin': '2029-12-31', 'referenceDecision': 'CAMPAGNE-TESTS'}), 'affectation ' + role)
    for role, (poste, profil) in {**ROLES, **{r: (poste_de(r), n[2]) for r, n in NOUVEAUX.items()}}.items():
        if profil and poste and not psql(f"select 1 from iam_profils_postes pp join postes p on p.id=pp.poste_id join iam_profils_fonctionnels f on f.id=pp.profil_id where p.code_poste='{poste}' and f.code='{profil}'"):
            _circuit(MAKER.post(f'/iam/postes/{poste_id(poste)}/profils', {'codeProfil': profil}), 'profil ' + role)


def etat():
    for role in [*ROLES, *NOUVEAUX]:
        p = poste_de(role); t = p and titulaire(p)
        prof = [x[0] for x in psql(f"select f.code from iam_profils_postes pp join postes p on p.id=pp.poste_id join iam_profils_fonctionnels f on f.id=pp.profil_id where p.code_poste='{p}'")]
        print(f'{role:11} {p or "-":28} {"titulaire" if t else "VACANT":10} {",".join(prof)}')


if __name__ == '__main__':
    preparer(); etat()
