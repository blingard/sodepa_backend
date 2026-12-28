"""Matrice de traçabilité : chaque scénario des stories US-BUD, le ou les cas qui le prouvent, et leur dernier résultat.

    python traceabilite.py        écrit docs/budget/tests/matrice-tracabilite.md et échoue si un scénario n'est prouvé par aucun cas réussi
"""
import os, re, sys
from scenarios import R, cas, scenarios

J = 'ExecutionBudgetaireIntegrationTest'
# story : pour chaque scénario, dans l'ordre, les cas (rang dans la story, ou identifiant complet)
LIENS = {
    '101': ['01', '02'], '102': ['05', '02'], '103': ['03', '04', '01'], '104': ['01', '02', '03', '05 06'], '105': ['01', '02'], '106': ['01 02', '03', '05'], '107': ['01', '02', '03'], '108': ['01', '02'],
    '109': ['01', '02', '08', '07'], '110': ['01', '02'], '111': ['01 07', '02', '03', '04'], '112': ['01', '03', '07'], '113': ['01', '02 J-01', '240-01 J-09', '03'], '114': ['01'], '115': ['01', '02', '03', '04'],
    '201': ['01', '02', '04', '05'], '202': ['01 02', '03'], '203': ['01', '02', '03', '04 J-06'], '204': ['01', '03'], '205': ['01', '03 04', '05'], '206': ['01', '02'], '207': ['02', '01', '04', '02 03'], '208': ['01', '02'],
    '209': ['01', '01'], '210': ['01', '02'], '211': ['01', '02'], '212': ['01'], '213': ['01', '04', '02'], '214': ['01', '02', '03', '04'], '215': ['01', '02'], '216': ['01', '02 J-09', '03'], '217': ['01 02', '03'], '218': ['01', '02'],
    '219': ['01'], '220': ['01', '02'], '221': ['01', '03', '02'], '222': ['01', '02 J-12', '03 04'], '223': ['02', '03', '05'], '224': ['01', '02', '02', '03'], '225': ['01'], '240': ['01', '242-03 201-02', '241-06 243-04'],
    '241': ['01', '02'], '242': ['02 04', '06 07'], '243': ['01', '04'],
    '301': ['01', '02', '03'], '302': ['01', '02', '03'], '303': ['01', '03', '04'], '304': ['01', '02', '03', '04', '05'], '305': ['01', '02'], '306': ['01', '01', '01', '01'], '307': ['01', '02', '03'], '308': ['01', '03'], '309': ['01'],
    '401': ['01', '03', '04'], '402': ['01', '02'], '403': ['01', '404-03'], '404': ['01', '04', '02 03'], '405': ['01', '01'], '406': ['02', '01'], '407': ['01', '03 04 J-17', '02'], '408': ['01 02', '03', '05'],
    '501': ['01 03', '04'], '502': ['01', '02'], '503': ['02', '03'], '504': ['01'], '505': ['01', '02'], '506': ['01'], '507': ['02', '03'], '508': ['01', '02'], '509': ['01'], '510': ['01', '01 02'], '511': ['01', '02'], '512': ['02 03', '01'],
    '513': ['01'], '514': ['02'],
}
JUNIT = {('113', 1): J, ('113', 2): J, ('113', 3): J, ('240', 0): J, ('240', 1): J}


def main():
    joues, l, manques, total, hyp = cas(), [], [], 0, {}
    for st, (titre, sc) in scenarios().items():
        liens = LIENS.get(st, []); l.append(f'\n### US-BUD-{st} — {titre}\n\n| Scénario | Cas | Résultat |\n|---|---|---|')
        for i, s in enumerate(sc):
            total += 1; ids = [x if '-' in x else f'{st}-{x}' for x in (liens[i].split() if i < len(liens) else [])]; r = [joues.get(x, {}).get('etat', 'NON JOUÉ') for x in ids]; bon = bool(ids) and all(x == 'REUSSI' for x in r)
            if not bon: manques.append(f'US-BUD-{st} « {s} » : {dict(zip(ids, r))}')
            l.append(f"| {s} | {', '.join('TST-BUD-' + x for x in ids)}{' ; ' + JUNIT[(st, i)] if (st, i) in JUNIT else ''} | {'Réussi' if bon else '**À revoir**'} |")
            for x in ids:
                for h in re.findall(r'H-\d+', joues.get(x, {}).get('hypotheses', '')): hyp.setdefault(h, set()).add('TST-BUD-' + x)
        autres = sorted(k for k in joues if k.startswith(st + '-') and k not in ' '.join(x if '-' in x else f'{st}-{x}' for y in liens for x in y.split()))
        if autres: l.append(f"\nCas supplémentaires : {', '.join('TST-BUD-' + x for x in autres)}.")
    for k, x in joues.items():
        for h in re.findall(r'H-\d+', x['hypotheses']): hyp.setdefault(h, set()).add('TST-BUD-' + k)
    d = os.path.join(R, 'docs', 'budget', 'tests'); os.makedirs(d, exist_ok=True)
    with open(os.path.join(d, 'matrice-tracabilite.md'), 'w', encoding='utf-8', newline='\n') as f:
        f.write(f"# Matrice de traçabilité — module Gestion budgétaire\n\nÉcrite par `campagne/budget/traceabilite.py` d'après les scénarios des stories et les derniers résultats. Ne pas la modifier à la main.\n\n- Scénarios : **{total}**, dont **{total - len(manques)}** prouvés par au moins un cas réussi.\n- Cas joués : **{len(joues)}**, dont {sum(x['etat'] == 'REUSSI' for x in joues.values())} réussis.\n\n## Scénarios\n" + '\n'.join(l)
                + "\n\n## Hypothèses\n\nSi la SODEPA change une de ces règles, seuls les cas cités sont à revoir.\n\n| Hypothèse | Cas |\n|---|---|\n" + '\n'.join(f"| {h} | {', '.join(sorted(v))} |" for h, v in sorted(hyp.items())) + '\n')
    print(f'{total} scénarios, {total - len(manques)} prouvés ; {len(joues)} cas'); [print('  ', m) for m in manques]; return bool(manques)


if __name__ == '__main__': sys.exit(main())
