import re, sys, xml.etree.ElementTree as E
want = sys.argv[2]; first = want.startswith('^'); want = want.lstrip('^'); hit = []
starts = want.startswith('@'); want = want.lstrip('@')
for n in E.parse(sys.argv[1]).iter('node'):
    x = (n.get('text') or '', n.get('content-desc') or '')
    if want in x or starts and any(want in q for q in x):
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); hit.append(f"{(a[0]+a[2])//2} {(a[1]+a[3])//2}")
print((hit[0] if first else hit[-1]) if hit else '')
