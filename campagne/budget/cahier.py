"""Cahier de tests : tous les cas joués, série par série, avec leur dernier résultat.

    python cahier.py [resultats.json de Playwright]     écrit docs/budget/tests/cahier-de-tests.md
"""
import glob, json, os, re, sys
from scenarios import R

ORDRE = ['b', 'c', 'c2', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'j2', 'l']
NOMS = {'b': 'B', 'c': 'C', 'c2': 'C, suite', 'd': 'D', 'e': 'E', 'f': 'F', 'g': 'G', 'h': 'H', 'i': 'I', 'j': 'J', 'j2': 'J, suite', 'l': 'L'}
ETATS = {'REUSSI': 'Réussi', 'ECHEC': '**Échec**', 'ERREUR': '**Erreur**'}
E2E = os.path.join(R, 'docs', 'budget', 'tests', 'resultats-ecrans.json')


def ecrans(source):
    """Résume le rapport de Playwright : {série: [(cas, titre, état, durée)]}."""
    res = {}
    def voir(s, chemin):
        for x in s.get('specs', []):
            t = x['tests'][0]['results'][-1] if x['tests'][0]['results'] else {'status': 'skipped', 'duration': 0}
            m = re.search(r'TST-BUD-([KM])-(\d+)', ' '.join([*chemin, x['title']])); groupe = next((c for c in chemin if 'TST-BUD-' in c), x['title'])
            if m: res.setdefault(m[1], {}).setdefault(f'TST-BUD-{m[1]}-{m[2]}', {'titre': re.sub(r'^TST-BUD-\S+ — ', '', groupe), 'cas': []})['cas'].append([x['title'], 'REUSSI' if x['ok'] and t['status'] == 'passed' else 'ECHEC', round(t['duration'] / 1000, 1)])
        for y in s.get('suites', []): voir(y, chemin + [y['title']])
    with open(source, encoding='utf-8') as f:
        for s in json.load(f)['suites']: voir(s, [])
    return res


def main():
    if len(sys.argv) > 1:
        ancien = json.load(open(E2E, encoding='utf-8')) if os.path.exists(E2E) else {}
        for k, v in ecrans(sys.argv[1]).items(): ancien.setdefault(k, {}).update(v)
        json.dump(ancien, open(E2E, 'w', encoding='utf-8', newline='\n'), ensure_ascii=False, indent=1)
    l, bilan = [], []
    for s in ORDRE:
        p = os.path.join(R, 'target', 'campagne', 'resultats', f'serie_{s}.json')
        if not os.path.exists(p): continue
        d = json.load(open(p, encoding='utf-8')); n = sum(x['etat'] == 'REUSSI' for x in d['cas']); bilan.append((NOMS[s], d['titre'], len(d['cas']), n, d['joueLe'].replace('T', ' ')))
        l.append(f"\n## Série {NOMS[s]} — {d['titre']}\n\n| Cas | Ce qui est vérifié | Hypothèse | Résultat |\n|---|---|---|---|")
        for x in d['cas']: l.append(f"| {x['id']} | {x['titre'].replace('|', '/')} | {x['hypotheses']} | {ETATS[x['etat']]} |")
    if os.path.exists(E2E):
        for k, groupes in sorted(json.load(open(E2E, encoding='utf-8')).items()):
            cas = [c for g in groupes.values() for c in g['cas']]; nom = {'K': 'Écrans', 'M': "Parcours d'écran complets"}[k]
            bilan.append((k, nom, len(cas), sum(c[1] == 'REUSSI' for c in cas), '')); l.append(f'\n## Série {k} — {nom}\n\n| Cas | Ce qui est vérifié | Joués | Réussis |\n|---|---|---|---|')
            for i, g in sorted(groupes.items()): l.append(f"| {i} | {g['titre']} | {len(g['cas'])} | {sum(c[1] == 'REUSSI' for c in g['cas'])} |")
    t = "# Cahier de tests — module Gestion budgétaire\n\nÉcrit par `campagne/budget/cahier.py` d'après les derniers résultats. Ne pas le modifier à la main.\nLes hypothèses H-nn sont celles du plan de campagne : règles retenues faute de réponse de la SODEPA.\n\n| Série | Objet | Cas | Réussis | Dernier passage |\n|---|---|---|---|---|\n"
    t += '\n'.join(f'| {a} | {b} | {n} | {r} | {q} |' for a, b, n, r, q in bilan) + f"\n| **Total** | | **{sum(x[2] for x in bilan)}** | **{sum(x[3] for x in bilan)}** | |\n" + '\n'.join(l) + '\n'
    d = os.path.join(R, 'docs', 'budget', 'tests'); os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, 'cahier-de-tests.md'), 'w', encoding='utf-8', newline='\n') as f: f.write(t)
    print(sum(x[2] for x in bilan), 'cas,', sum(x[3] for x in bilan), 'réussis')


if __name__ == '__main__': main()
