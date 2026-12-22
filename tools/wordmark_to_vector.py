#!/usr/bin/env python3
"""
Converts the wordmark (assets/brand/cosmic-apex-wordmark.svg) into its Android VectorDrawable.

    python3 -I tools/wordmark_to_vector.py assets/brand/cosmic-apex-wordmark.svg app/src/main/res/drawable/wordmark.xml

tools/svg_to_vector.py has no gradients, and the wordmark's guide star is built from them: unit circles and half-ellipses filled with
radial gradients (userSpaceOnUse, centre 0 0, radius 1), stretched and turned by `scale` and `rotate`, with an `opacity` each. A vector
drawable applies a group's transform to the fill's gradient too, so each such shape becomes groups (one per transform, outermost first)
around the same unit shape with the gradient as an `aapt:attr` fill, and `opacity` becomes `fillAlpha`. Stop opacity goes into the
colour's alpha. The letters are plain paths and are copied unchanged. Anything else stops the conversion.
"""
import re
import sys
import xml.etree.ElementTree as ET

S = '{http://www.w3.org/2000/svg}'
src, out = sys.argv[1], sys.argv[2]
root = ET.parse(src).getroot()
W, H = float(root.get('width')), float(root.get('height'))

grads = {}
for g in root.iter(S + 'radialGradient'):
    stops = []
    for st in g.findall(S + 'stop'):
        a = round(float(st.get('stop-opacity', '1')) * 255)
        stops.append((float(st.get('offset', '0')), '#%02X%s' % (a, st.get('stop-color').lstrip('#').upper())))
    grads[g.get('id')] = stops

UNIT_CIRCLE = 'M-1,0A1,1 0,1 0,1 0A1,1 0,1 0,-1 0Z'
lines = []


def fmt(x):
    return ('%.4f' % x).rstrip('0').rstrip('.')


def transforms(t):
    """'translate(a b) rotate(c) scale(d e)' -> list of (op, args), outermost first."""
    return [(m[0], [float(v) for v in re.split(r'[ ,]+', m[1].strip())]) for m in re.findall(r'(\w+)\(([^)]*)\)', t or '')]


def open_groups(t, ind):
    n = 0
    for op, a in transforms(t):
        if op == 'translate':
            attrs = 'android:translateX="%s" android:translateY="%s"' % (fmt(a[0]), fmt(a[1] if len(a) > 1 else 0))
        elif op == 'rotate':
            attrs = 'android:rotation="%s"' % fmt(a[0])
        elif op == 'scale':
            attrs = 'android:scaleX="%s" android:scaleY="%s"' % (fmt(a[0]), fmt(a[1] if len(a) > 1 else a[0]))
        else:
            raise SystemExit('unsupported transform ' + op)
        lines.append(ind + '<group %s>' % attrs); ind += '    '; n += 1
    return ind, n


def close_groups(n, ind):
    for _ in range(n):
        ind = ind[:-4]; lines.append(ind + '</group>')


def path(d, fill, opacity, rule, ind):
    alpha = '' if opacity is None or float(opacity) == 1 else ' android:fillAlpha="%s"' % fmt(float(opacity))
    ft = ' android:fillType="evenOdd"' if rule == 'evenodd' else ''
    m = re.match(r'url\(#(.+)\)', fill)
    if not m:
        c = fill.lstrip('#').upper()
        lines.append(ind + '<path android:fillColor="#%s"%s%s android:pathData="%s" />' % (c, ft, alpha, d)); return
    lines.append(ind + '<path%s%s android:pathData="%s">' % (ft, alpha, d))
    lines.append(ind + '    <aapt:attr name="android:fillColor">')
    lines.append(ind + '        <gradient android:type="radial" android:centerX="0" android:centerY="0" android:gradientRadius="1">')
    for off, col in grads[m[1]]:
        lines.append(ind + '            <item android:offset="%s" android:color="%s" />' % (fmt(off), col))
    lines.append(ind + '        </gradient>')
    lines.append(ind + '    </aapt:attr>')
    lines.append(ind + '</path>')


def walk(el, ind):
    tag = el.tag.replace(S, '')
    if tag in ('title', 'defs', 'radialGradient', 'stop'):
        return
    if tag == 'svg':
        for c in el: walk(c, ind)
        return
    ind2, n = open_groups(el.get('transform'), ind)
    if tag == 'g':
        for c in el: walk(c, ind2)
    elif tag == 'path':
        path(re.sub(r'\s+', ' ', el.get('d')), el.get('fill'), el.get('opacity'), el.get('fill-rule'), ind2)
    elif tag == 'circle':
        cx, cy, r = float(el.get('cx', 0)), float(el.get('cy', 0)), float(el.get('r'))
        if el.get('fill', '').startswith('url('):
            assert (cx, cy, r) == (0, 0, 1), 'gradient circles must be unit circles'
            d = UNIT_CIRCLE
        else:
            d = 'M%s,%sA%s,%s 0,1 0,%s %sA%s,%s 0,1 0,%s %sZ' % (fmt(cx - r), fmt(cy), fmt(r), fmt(r), fmt(cx + r), fmt(cy), fmt(r), fmt(r), fmt(cx - r), fmt(cy))
        path(d, el.get('fill'), el.get('opacity'), None, ind2)
    else:
        raise SystemExit('unsupported element ' + tag)
    close_groups(n, ind2)


walk(root, '    ')
head = '''<?xml version="1.0" encoding="utf-8"?>
<!-- The wordmark, design 2B ("horizon"): the letters, with a white guide star in the A.
     Made from assets/brand/cosmic-apex-wordmark.svg by tools/wordmark_to_vector.py. The letters take y 18-118 of the 169 units;
     the space under them is for the star's light (see ui/menu/WordmarkView.kt). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="%sdp" android:height="%sdp"
    android:viewportWidth="%s" android:viewportHeight="%s">
''' % (fmt(W / 10), fmt(H / 10), fmt(W), fmt(H))
open(out, 'w', encoding='utf-8').write(head + '\n'.join(lines) + '\n</vector>\n')
print('paths', sum(1 for l in lines if '<path' in l))
