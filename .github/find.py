import re, sys, xml.etree.ElementTree as E
want = sys.argv[2]; first = want.startswith('^'); want = want.lstrip('^'); hit = []
for n in E.parse(sys.argv[1]).iter('node'):
    if want in (n.get('text') or '', n.get('content-desc') or ''):
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); hit.append(f"{(a[0]+a[2])//2} {(a[1]+a[3])//2}")
print((hit[0] if first else hit[-1]) if hit else '')
