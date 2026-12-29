#!/usr/bin/env python3
"""
Converts a flat SVG icon into an Android VectorDrawable, and checks the result against the SVG.

    python3 -I tools/svg_to_vector.py --verify assets/brand/icons/zoom/earth.svg app/src/main/res/drawable/ic_zoom_earth.xml

The converter is strict: it knows only what the project's icons use, and stops at anything else instead of guessing.

Supported
  elements    svg, title, g, path, circle, ellipse
  attributes  fill, stroke, stroke-width, stroke-linecap, stroke-linejoin, fill-opacity, stroke-opacity (inherited down the groups, as
              in SVG, and written on every path, because a VectorDrawable group has no paint of its own), transform (translate, rotate,
              scale), d, cx, cy, r, rx, ry
  path data   absolute M L H V C S Q A Z (relative commands are refused)

How it maps
  * A transform list `A B C` becomes nested groups, one operation each (outermost first), so the order cannot be misread:
    translate -> translateX/Y, rotate(a [cx cy]) -> rotation with the pivot, scale(sx [sy]) -> scaleX/Y about the origin.
  * circle and ellipse have no counterpart in the vector format: they become two arcs. Neighbouring circles with the same paint are
    joined into one path, up to 700 characters of path data (every arc runs the same way, so they never cancel each other).
  * `fill="none"` is the absence of a fillColor, and the default cap and join (butt, miter) are the same in both formats.
  * fill-opacity and stroke-opacity (0 to 1) become fillAlpha and strokeAlpha; an opacity of 1 is the default and is not written.

--verify draws the SVG and the XML with the same simple rasteriser (Pillow) and prints how many pixels differ. The two sides are read
independently: the SVG's transforms as matrices by the SVG rules, the XML's groups by the Android rules (scale, then rotate about the
pivot, then translate). A wrong pivot or a lost style shows up as a difference. The rasteriser sees only where there is paint, not its
colour, so --verify also compares the paints (colours, opacities, widths, caps) shape by shape in drawing order, which needs no Pillow
([paints_differ]). The pixel part needs Pillow (PIL).
"""
import math
import re
import sys
import xml.etree.ElementTree as ET

SVG = '{http://www.w3.org/2000/svg}'
ANDROID = '{http://schemas.android.com/apk/res/android}'
PAINT = ('fill', 'stroke', 'stroke-width', 'stroke-linecap', 'stroke-linejoin', 'fill-opacity', 'stroke-opacity')
NUM = re.compile(r'[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?')


class Unsupported(Exception):
    pass


def fmt(x):
    """A number as the shortest text that reads back as the same value."""
    s = repr(round(float(x), 6))
    if s.endswith('.0'):
        s = s[:-2]
    return '0' if s in ('-0', '') else s


def norm_number(tok):
    """'.5' -> '0.5', '-.5' -> '-0.5': leading-dot numbers are read differently by some parsers."""
    t = tok
    if t.startswith('.'):
        t = '0' + t
    elif t.startswith('-.') or t.startswith('+.'):
        t = t[0] + '0' + t[1:]
    return t


def tokens(d):
    """Path data as a list of command letters and numbers."""
    out = []
    pos = 0
    while pos < len(d):
        c = d[pos]
        if c in ' ,\t\r\n':
            pos += 1
        elif c.isalpha():
            if c not in 'MLHVCSQAZ':
                raise Unsupported(f"path command '{c}' (only absolute M L H V C S Q A Z are supported)")
            out.append(c)
            pos += 1
        else:
            m = NUM.match(d, pos)
            if not m or m.end() == pos:
                raise Unsupported(f'cannot read path data at: {d[pos:pos + 20]!r}')
            out.append(norm_number(m.group()))
            pos = m.end()
    return out


def path_text(toks):
    s = ''
    for i, t in enumerate(toks):
        if t.isalpha():
            s += t
        else:
            s += (' ' if i and not toks[i - 1].isalpha() else '') + t
    return s


def circle_path(cx, cy, rx, ry):
    """An ellipse as two half arcs (the same direction for every shape, so overlapping ones add up)."""
    a, b = fmt(cx - rx), fmt(cx + rx)
    return f'M{a} {fmt(cy)}A{fmt(rx)} {fmt(ry)} 0 1 0 {b} {fmt(cy)}A{fmt(rx)} {fmt(ry)} 0 1 0 {a} {fmt(cy)}Z'


def parse_color(c):
    c = c.strip()
    if not re.fullmatch(r'#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})', c):
        raise Unsupported(f'colour {c!r} (only #RGB and #RRGGBB are supported)')
    c = c[1:]
    if len(c) == 3:
        c = ''.join(ch * 2 for ch in c)
    return '#FF' + c.upper()


def parse_opacity(v):
    """An opacity as a number from 0 to 1; anything else (a percentage, a word, a value out of range) is refused."""
    if v is None:
        return 1.0
    if not re.fullmatch(r'(?:\d*\.\d+|\d+\.?)', v.strip()):
        raise Unsupported(f'opacity {v!r} (only a number from 0 to 1 is supported)')
    x = float(v)
    if x > 1:
        raise Unsupported(f'opacity {v!r} (only a number from 0 to 1 is supported)')
    return x


def parse_transform(t):
    """[('translate', x, y) | ('rotate', a, cx, cy) | ('scale', sx, sy)] in the order written."""
    ops = []
    for name, args in re.findall(r'(\w+)\s*\(([^)]*)\)', t):
        v = [float(x) for x in NUM.findall(args)]
        if name == 'translate' and len(v) in (1, 2):
            ops.append(('translate', v[0], v[1] if len(v) == 2 else 0.0))
        elif name == 'rotate' and len(v) in (1, 3):
            ops.append(('rotate', v[0], v[1] if len(v) == 3 else 0.0, v[2] if len(v) == 3 else 0.0))
        elif name == 'scale' and len(v) in (1, 2):
            ops.append(('scale', v[0], v[1] if len(v) == 2 else v[0]))
        else:
            raise Unsupported(f'transform {name}({args})')
    if not ops and t.strip():
        raise Unsupported(f'transform {t!r}')
    return ops


def style_of(el, inherited):
    style = dict(inherited)
    for k in PAINT:
        if el.get(k) is not None:
            style[k] = el.get(k)
    return style


# Android Lint warns about a path longer than 800 characters ("VectorPath"). The paths of the artwork are left as drawn; the circles this tool
# joins are kept in pieces below that limit.
MAX_JOINED = 700

KNOWN = {'svg': {'width', 'height', 'viewBox', 'xmlns', *PAINT}, 'title': set(), 'g': {'transform', *PAINT},
         'path': {'d', 'transform', *PAINT}, 'circle': {'cx', 'cy', 'r', 'transform', *PAINT},
         'ellipse': {'cx', 'cy', 'rx', 'ry', 'transform', *PAINT}}


def build(el, style):
    """The nodes of an element: ('group', op, [nodes]) or ('path', data, style)."""
    tag = el.tag.replace(SVG, '')
    if tag not in KNOWN:
        raise Unsupported(f'element <{tag}>')
    extra = set(el.attrib) - KNOWN[tag]
    if extra:
        raise Unsupported(f'attributes {sorted(extra)} on <{tag}>')
    style = style_of(el, style)
    if tag == 'title':
        return []
    if tag in ('svg', 'g'):
        kids = []
        for ch in el:
            kids += build(ch, style)
        # circles that follow each other with the same paint become one path
        merged = []
        for n in kids:
            if merged and n[0] == 'path' and merged[-1][0] == 'path' and n[3] == 'shape' and merged[-1][3] == 'shape' and n[2] == merged[-1][2] and len(merged[-1][1]) + len(n[1]) <= MAX_JOINED:
                merged[-1] = ('path', merged[-1][1] + n[1], n[2], 'shape')
            else:
                merged.append(n)
        nodes = merged
        if tag == 'g' and el.get('transform'):
            for op in reversed(parse_transform(el.get('transform'))):
                nodes = [('group', op, nodes)]
        return nodes
    if tag == 'path':
        node = ('path', path_text(tokens(el.get('d'))), style, 'path')
    elif tag == 'circle':
        r = float(el.get('r'))
        node = ('path', circle_path(float(el.get('cx', 0)), float(el.get('cy', 0)), r, r), style, 'shape')
    else:
        node = ('path', circle_path(float(el.get('cx', 0)), float(el.get('cy', 0)), float(el.get('rx')), float(el.get('ry'))), style, 'shape')
    nodes = [node]
    if el.get('transform'):
        for op in reversed(parse_transform(el.get('transform'))):
            nodes = [('group', op, nodes)]
    return nodes


def path_xml(data, style, indent):
    fill = style.get('fill')
    stroke = style.get('stroke')
    a = []
    if fill not in (None, 'none'):
        a.append(f'android:fillColor="{parse_color(fill)}"')
        fa = parse_opacity(style.get('fill-opacity'))
        if fa != 1:
            a.append(f'android:fillAlpha="{fmt(fa)}"')
    a.append(f'android:pathData="{data}"')
    if stroke not in (None, 'none'):
        a.append(f'android:strokeColor="{parse_color(stroke)}"')
        sa = parse_opacity(style.get('stroke-opacity'))
        if sa != 1:
            a.append(f'android:strokeAlpha="{fmt(sa)}"')
        if style.get('stroke-linecap') not in (None, 'butt'):
            a.append(f'android:strokeLineCap="{style["stroke-linecap"]}"')
        if style.get('stroke-linejoin') not in (None, 'miter'):
            a.append(f'android:strokeLineJoin="{style["stroke-linejoin"]}"')
        a.append(f'android:strokeWidth="{fmt(float(style.get("stroke-width", 1)))}"')
    pad = ' ' * (indent + 4)
    a.sort(key=lambda s: s.split('=')[0])
    return ' ' * indent + '<path\n' + '\n'.join(pad + x for x in a) + ' />'


def group_xml(op, kids, indent):
    if op[0] == 'translate':
        attrs = [f'android:translateX="{fmt(op[1])}"', f'android:translateY="{fmt(op[2])}"']
    elif op[0] == 'rotate':
        attrs = [f'android:pivotX="{fmt(op[2])}"', f'android:pivotY="{fmt(op[3])}"', f'android:rotation="{fmt(op[1])}"']
    else:
        attrs = [f'android:scaleX="{fmt(op[1])}"', f'android:scaleY="{fmt(op[2])}"']
    pad = ' ' * (indent + 4)
    return ' ' * indent + '<group\n' + '\n'.join(pad + x for x in attrs) + '>\n' + nodes_xml(kids, indent + 4) + '\n' + ' ' * indent + '</group>'


def nodes_xml(nodes, indent):
    return '\n'.join(path_xml(n[1], n[2], indent) if n[0] == 'path' else group_xml(n[1], n[2], indent) for n in nodes)


def convert(svg_path, comment=None):
    root = ET.parse(svg_path).getroot()
    if root.tag != SVG + 'svg':
        raise Unsupported('the root is not <svg>')
    vb = [float(x) for x in NUM.findall(root.get('viewBox', ''))]
    if len(vb) != 4 or vb[0] != 0 or vb[1] != 0:
        raise Unsupported('a viewBox that does not start at 0 0')
    w = fmt(float(NUM.match(root.get('width', str(vb[2]))).group()))
    h = fmt(float(NUM.match(root.get('height', str(vb[3]))).group()))
    nodes = build(root, {})
    head = ['<?xml version="1.0" encoding="utf-8"?>']
    if comment:
        head.append(f'<!-- {comment} -->')
    head += ['<vector xmlns:android="http://schemas.android.com/apk/res/android"', f'    android:width="{w}dp"', f'    android:height="{h}dp"',
             f'    android:viewportWidth="{fmt(vb[2])}"', f'    android:viewportHeight="{fmt(vb[3])}">']
    return '\n'.join(head) + '\n' + nodes_xml(nodes, 4) + '\n</vector>\n'


# ------------------------------------------------------------------------------------------------------------------ verification
def flatten(toks, steps=24):
    """Path data -> list of polylines (list of (x, y)), one per subpath."""
    subs, cur, i, cmd = [], None, 0, None
    pos = (0.0, 0.0)
    last_c = None  # last cubic control point, for S

    def f():
        nonlocal i
        v = float(toks[i])
        i += 1
        return v
    while i < len(toks):
        if toks[i].isalpha():
            cmd = toks[i]
            i += 1
            if cmd == 'Z':
                if cur:
                    cur.append(cur[0])
                    subs.append(cur)
                cur = None
                continue
        if cmd == 'M':
            if cur:
                subs.append(cur)
            pos = (f(), f())
            cur = [pos]
            cmd = 'L'
            last_c = None
        elif cmd == 'L':
            pos = (f(), f()); cur.append(pos); last_c = None
        elif cmd == 'H':
            pos = (f(), pos[1]); cur.append(pos); last_c = None
        elif cmd == 'V':
            pos = (pos[0], f()); cur.append(pos); last_c = None
        elif cmd in ('C', 'S'):
            if cmd == 'C':
                c1 = (f(), f())
            else:
                c1 = (2 * pos[0] - last_c[0], 2 * pos[1] - last_c[1]) if last_c else pos
            c2 = (f(), f()); e = (f(), f())
            for k in range(1, steps + 1):
                t = k / steps; u = 1 - t
                cur.append((u**3 * pos[0] + 3 * u * u * t * c1[0] + 3 * u * t * t * c2[0] + t**3 * e[0],
                            u**3 * pos[1] + 3 * u * u * t * c1[1] + 3 * u * t * t * c2[1] + t**3 * e[1]))
            pos, last_c = e, c2
        elif cmd == 'Q':
            c1 = (f(), f()); e = (f(), f())
            for k in range(1, steps + 1):
                t = k / steps; u = 1 - t
                cur.append((u * u * pos[0] + 2 * u * t * c1[0] + t * t * e[0], u * u * pos[1] + 2 * u * t * c1[1] + t * t * e[1]))
            pos, last_c = e, None
        elif cmd == 'A':
            rx, ry, _rot, fa, fs = f(), f(), f(), int(f()), int(f())
            e = (f(), f())
            cur.extend(arc(pos, rx, ry, fa, fs, e, steps * 4)[1:])
            pos, last_c = e, None
        else:
            raise Unsupported(f'flatten: {cmd}')
    if cur:
        subs.append(cur)
    return subs


def arc(p1, rx, ry, fa, fs, p2, n):
    """SVG arc (endpoint form, no axis rotation) as points (SVG implementation notes F.6.5)."""
    (x1, y1), (x2, y2) = p1, p2
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    lam = (dx / rx) ** 2 + (dy / ry) ** 2
    if lam > 1:
        rx *= math.sqrt(lam); ry *= math.sqrt(lam)
    num = (rx * ry) ** 2 - (rx * dy) ** 2 - (ry * dx) ** 2
    den = (rx * dy) ** 2 + (ry * dx) ** 2
    co = math.sqrt(max(0.0, num / den)) * (-1 if fa == fs else 1)
    cxp, cyp = co * rx * dy / ry, -co * ry * dx / rx
    cx, cy = cxp + (x1 + x2) / 2, cyp + (y1 + y2) / 2

    def ang(ux, uy, vx, vy):
        return math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)
    t1 = ang(1, 0, (dx - cxp) / rx, (dy - cyp) / ry)
    dt = ang((dx - cxp) / rx, (dy - cyp) / ry, (-dx - cxp) / rx, (-dy - cyp) / ry)
    if not fs and dt > 0:
        dt -= 2 * math.pi
    if fs and dt < 0:
        dt += 2 * math.pi
    return [(cx + rx * math.cos(t1 + dt * k / n), cy + ry * math.sin(t1 + dt * k / n)) for k in range(n + 1)]


def mat_mul(a, b):
    return tuple(tuple(sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)) for i in range(3))


IDENT = ((1.0, 0.0, 0.0), (0.0, 1.0, 0.0), (0.0, 0.0, 1.0))


def m_translate(x, y): return ((1.0, 0.0, x), (0.0, 1.0, y), (0.0, 0.0, 1.0))
def m_scale(x, y): return ((x, 0.0, 0.0), (0.0, y, 0.0), (0.0, 0.0, 1.0))


def m_rotate(deg, cx=0.0, cy=0.0):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return mat_mul(mat_mul(m_translate(cx, cy), ((c, -s, 0.0), (s, c, 0.0), (0.0, 0.0, 1.0))), m_translate(-cx, -cy))


def eff_width(sw, m, stroked):
    """A stroke is scaled with its group. A scale that is not the same both ways would also change its shape: refused."""
    sx, sy = math.hypot(m[0][0], m[1][0]), math.hypot(m[0][1], m[1][1])
    if stroked and abs(sx - sy) > 1e-9:
        raise Unsupported('a stroke under a non-uniform scale')
    return sw * sx


def apply(m, pts):
    return [(m[0][0] * x + m[0][1] * y + m[0][2], m[1][0] * x + m[1][1] * y + m[1][2]) for x, y in pts]


def shapes_from_svg(svg_path):
    """[(polylines in viewBox units, fill, stroke, stroke-width, cap)] by reading the SVG directly (not through the converter's tree)."""
    root = ET.parse(svg_path).getroot()
    out = []

    def walk(el, style, m):
        tag = el.tag.replace(SVG, '')
        style = style_of(el, style)
        for op in (parse_transform(el.get('transform')) if el.get('transform') else []):
            m = mat_mul(m, {'translate': lambda o: m_translate(o[1], o[2]), 'scale': lambda o: m_scale(o[1], o[2]),
                            'rotate': lambda o: m_rotate(o[1], o[2], o[3])}[op[0]](op))
        if tag in ('svg', 'g'):
            for ch in el:
                walk(ch, style, m)
        elif tag in ('path', 'circle', 'ellipse'):
            if tag == 'path':
                toks = tokens(el.get('d'))
            elif tag == 'circle':
                r = float(el.get('r')); toks = tokens(circle_path(float(el.get('cx', 0)), float(el.get('cy', 0)), r, r))
            else:
                toks = tokens(circle_path(float(el.get('cx', 0)), float(el.get('cy', 0)), float(el.get('rx')), float(el.get('ry'))))
            polys = [apply(m, p) for p in flatten(toks)]
            fill, stroke = style.get('fill', 'none'), style.get('stroke', 'none')
            stroked = stroke != 'none'
            sw = eff_width(float(style.get('stroke-width', 1)), m, stroked)
            cap = style.get('stroke-linecap', 'butt')
            paint = (('#' + parse_color(fill)[3:]) if fill != 'none' else 'none', parse_opacity(style.get('fill-opacity')) if fill != 'none' else None,
                     ('#' + parse_color(stroke)[3:]) if stroked else 'none', parse_opacity(style.get('stroke-opacity')) if stroked else None,
                     round(sw, 4) if stroked else None, cap if stroked else None, style.get('stroke-linejoin', 'miter') if stroked else None)
            out.append((polys, fill, stroke, sw, cap, paint))
    walk(root, {}, IDENT)
    return out


def shapes_from_xml(xml_path):
    root = ET.parse(xml_path).getroot()
    out = []

    def a(el, name, default=None):
        return el.get(ANDROID + name, default)

    def walk(el, m):
        for ch in el:
            if ch.tag == 'group':
                # Android: scale about the pivot, then rotate about the pivot, then translate
                px, py = float(a(ch, 'pivotX', 0)), float(a(ch, 'pivotY', 0))
                g = mat_mul(m_translate(float(a(ch, 'translateX', 0)), float(a(ch, 'translateY', 0))),
                            mat_mul(m_translate(px, py), mat_mul(m_rotate(float(a(ch, 'rotation', 0))),
                                    mat_mul(m_scale(float(a(ch, 'scaleX', 1)), float(a(ch, 'scaleY', 1))), m_translate(-px, -py)))))
                walk(ch, mat_mul(m, g))
            elif ch.tag == 'path':
                polys = [apply(m, p) for p in flatten(tokens(a(ch, 'pathData')))]
                col = lambda s: None if s is None else '#' + s[3:]
                fill, stroke = col(a(ch, 'fillColor')) or 'none', col(a(ch, 'strokeColor')) or 'none'
                stroked = stroke != 'none'
                sw = eff_width(float(a(ch, 'strokeWidth', 1)), m, stroked)
                cap = a(ch, 'strokeLineCap', 'butt')
                paint = (fill, float(a(ch, 'fillAlpha', 1)) if fill != 'none' else None, stroke, float(a(ch, 'strokeAlpha', 1)) if stroked else None,
                         round(sw, 4) if stroked else None, cap if stroked else None, a(ch, 'strokeLineJoin', 'miter') if stroked else None)
                out.append((polys, fill, stroke, sw, cap, paint))
    walk(root, IDENT)
    vw, vh = float(root.get(ANDROID + 'viewportWidth')), float(root.get(ANDROID + 'viewportHeight'))
    return out, (vw, vh)


def raster(shapes, vw, vh, scale=8):
    from PIL import Image, ImageDraw
    img = Image.new('L', (int(vw * scale), int(vh * scale)), 0)
    d = ImageDraw.Draw(img)
    for polys, fill, stroke, sw, cap, _ in shapes:
        for p in polys:
            pts = [(x * scale, y * scale) for x, y in p]
            if len(pts) < 2:
                continue
            if fill != 'none' and len(pts) >= 3:
                d.polygon(pts, fill=255)
            if stroke != 'none':
                w = max(1, round(sw * scale))
                d.line(pts, fill=255, width=w, joint='curve')
                if cap == 'round':
                    for x, y in (pts[0], pts[-1]):
                        d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=255)
    return img


def paint_runs(shapes):
    """The paints of the shapes in drawing order, with neighbours of the same paint counted once: the converter joins neighbouring circles
    of the same paint into one path, so the number of shapes may differ between the two sides, but never the order of the paints."""
    runs = []
    for sh in shapes:
        if not runs or runs[-1] != sh[5]:
            runs.append(sh[5])
    return runs


def paints_differ(svg_path, xml_path):
    """The first place where the paints of the SVG and of the XML part, as (index, svg paint, xml paint), or None if they agree."""
    a, b = paint_runs(shapes_from_svg(svg_path)), paint_runs(shapes_from_xml(xml_path)[0])
    for i in range(max(len(a), len(b))):
        pa = a[i] if i < len(a) else None
        pb = b[i] if i < len(b) else None
        if pa != pb:
            return i, pa, pb
    return None


def verify(svg_path, xml_path):
    from PIL import ImageChops
    sh_svg = shapes_from_svg(svg_path)
    sh_xml, (vw, vh) = shapes_from_xml(xml_path)
    a, b = raster(sh_svg, vw, vh), raster(sh_xml, vw, vh)
    diff = ImageChops.difference(a, b)
    bad = sum(1 for v in diff.getdata() if v > 127)
    ink = sum(1 for v in a.getdata() if v > 127)
    return bad, ink


def main(argv):
    args = [x for x in argv if not x.startswith('--')]
    if len(args) != 2:
        print(__doc__)
        return 2
    svg_path, out_path = args
    name = svg_path.replace('\\', '/').split('assets/')[-1]
    try:
        text = convert(svg_path, f'Made from assets/{name} by tools/svg_to_vector.py. Edit the SVG and run the tool again.')
    except Unsupported as e:
        print(f'{svg_path}: not supported: {e}')
        return 1
    with open(out_path, 'w', encoding='utf-8') as f:
        f.write(text)
    msg = f'{svg_path} -> {out_path}'
    if '--verify' in argv:
        wrong = paints_differ(svg_path, out_path)
        if wrong:
            print(f'{msg}: the paints part at shape run {wrong[0]}: SVG {wrong[1]}, XML {wrong[2]}')
            return 1
        bad, ink = verify(svg_path, out_path)
        msg += f': {bad} of {ink} drawn pixels differ ({100.0 * bad / max(ink, 1):.4f} %), the paints agree'
        print(msg)
        return 0 if bad <= max(2, ink // 2000) else 1
    print(msg)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
