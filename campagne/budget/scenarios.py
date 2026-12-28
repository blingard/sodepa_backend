"""Lit les scénarios des stories et les cas joués, et les présente côte à côte (aide à la matrice de traçabilité)."""
import glob, json, os, re, sys
sys.stdout.reconfigure(encoding='utf-8')
R = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def scenarios():
    s, st = {}, None
    for f in sorted(glob.glob(R + '/docs/budget/user-stories/lot-B*.md')):
        for l in open(f, encoding='utf-8'):
            m = re.match(r'### (US-BUD-(\d+)) — (.*)', l)
            if m: st = m[2]; s[st] = (m[3].strip(), [])
            m = re.match(r'\s*(?:Scénario|Plan du scénario)\s*:\s*(.*)', l, re.I)
            if m: s[st][1].append(m[1].strip())
    return s


def cas():
    d = {}
    for f in sorted(glob.glob(R + '/target/campagne/resultats/serie_*.json')):
        j = json.load(open(f, encoding='utf-8'))
        for c in j['cas']: d[c['id'][8:]] = {**c, 'serie': j['serie']}
    return d


if __name__ == '__main__':
    c = cas()
    for st, (t, l) in scenarios().items():
        if sys.argv[1:] and not any(st.startswith(a) for a in sys.argv[1:]): continue
        print('##', st, t); [print('  ', i + 1, x) for i, x in enumerate(l)]; print('   →', ' | '.join(k[4:] + ' ' + x['titre'][:80] for k, x in c.items() if k.startswith(st + '-')))
