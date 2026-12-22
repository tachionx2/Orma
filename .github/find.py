import re, sys, xml.etree.ElementTree as E
want = sys.argv[2]; best = None
for n in E.parse(sys.argv[1]).iter('node'):
    t = n.get('text') or ''; d = n.get('content-desc') or ''
    if want in (t, d):
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); best = f"{(a[0]+a[2])//2} {(a[1]+a[3])//2}"
print(best or '')
