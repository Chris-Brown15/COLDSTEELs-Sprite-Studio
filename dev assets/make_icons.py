"""
Generates Sprite Studio's brush icons: one set per known theme plus a default set for Nuklear's default style.

Icons are drawn on a 16 x 16 grid with role letters, each shape is outlined automatically (any empty pixel 4-adjacent to the shape),
then colored from the theme and written at 2x (32 x 32) with nearest scaling.

Roles: b body, h body highlight, s body shade, a accent, l accent light, d accent dark, o outline/ink.
"""
import json, os, struct, sys
from PIL import Image

N = 16
ROOT = sys.argv[1]            # project root
OUT = os.path.join(ROOT, 'assets', 'icons')
SHEET = sys.argv[2]           # contact sheet path

# ---------------------------------------------------------------- drawing helpers

def blank():
	return [['.'] * N for _ in range(N)]

def ascii_layer(rows, ox=0, oy=0):
	g = blank()
	for y, row in enumerate(rows):
		for x, c in enumerate(row):
			if c != '.' and 0 <= x + ox < N and 0 <= y + oy < N: g[y + oy][x + ox] = c
	return g

def diagonal(center, sections):
	"""A tool lying from bottom left to top right. u = x - y runs along it, dv = x + y - center across it.
	sections: list of (u_from, u_to, half_width, colors) where colors(dv) gives the role."""
	g = blank()
	for y in range(N):
		for x in range(N):
			u, dv = x - y, x + y - center
			for u0, u1, hw, col in sections:
				if u0 <= u <= u1 and abs(dv) <= hw:
					g[y][x] = col(dv)
					break
	return g

def shade3(top, mid, bottom):
	return lambda dv: top if dv < 0 else (mid if dv == 0 else bottom)

def outlined(layer):
	"""The layer's pixels plus an outline around them."""
	g = [row[:] for row in layer]
	for y in range(N):
		for x in range(N):
			if layer[y][x] != '.': continue
			for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
				if 0 <= nx < N and 0 <= ny < N and layer[ny][nx] != '.':
					g[y][x] = 'o'
					break
	return g

def compose(*layers):
	"""Paints layers in order. Tuples (layer, False) are painted without an outline."""
	g = blank()
	for item in layers:
		layer, outline = (item if isinstance(item, tuple) else (item, True))
		if outline: layer = outlined(layer)
		for y in range(N):
			for x in range(N):
				if layer[y][x] != '.': g[y][x] = layer[y][x]
	return g

def marching_rect(x0, y0, x1, y1, on='b', off='o'):
	g = blank()
	perimeter = [(x, y0) for x in range(x0, x1 + 1)] + [(x1, y) for y in range(y0 + 1, y1 + 1)] + \
		[(x, y1) for x in range(x1 - 1, x0 - 1, -1)] + [(x0, y) for y in range(y1 - 1, y0, -1)]
	for i, (x, y) in enumerate(perimeter): g[y][x] = on if (i // 2) % 2 == 0 else off
	return g

def put(g, pts, c):
	for x, y in pts: g[y][x] = c
	return g

ARROW = [
	"a.....",
	"aa....",
	"ala...",
	"alaa..",
	"alaaa.",
	"alaaaa",
	"aaa...",
	"a..a..",
	"...aa.",
]

SMALL_ARROW = [
	"a....",
	"aa...",
	"ala..",
	"alaa.",
	"aaaaa",
	"a.a..",
	"...a.",
]

# ---------------------------------------------------------------- icons

def pencil():
	return compose(diagonal(15, [
		(-11, -9, 0, lambda dv: 'o'),
		(-8, -5, 1, shade3('h', 'b', 's')),
		(-4, 5, 1, shade3('l', 'a', 'd')),
		(6, 7, 1, shade3('s', 's', 's')),
		(8, 10, 1, shade3('h', 'b', 's')),
	]))

def eraser():
	block = diagonal(15, [
		(-7, 0, 2, lambda dv: 'l' if dv < -1 else ('a' if dv < 2 else 'd')),
		(1, 7, 2, lambda dv: 'h' if dv < -1 else ('b' if dv < 2 else 's')),
	])
	crumbs = put(blank(), [(1, 14), (3, 15)], 's')
	return compose(block, (crumbs, False))

def eye_dropper():
	return compose(diagonal(15, [
		(-11, -10, 0, lambda dv: 'a'),
		(-9, -5, 0, lambda dv: 'a'),
		(-4, -1, 0, lambda dv: 'h'),
		(0, 2, 1, shade3('s', 's', 's')),
		(3, 4, 1, shade3('l', 'a', 'd')),
		(5, 8, 2, lambda dv: 'l' if dv < 0 else ('a' if dv < 2 else 'd')),
		(9, 10, 1, shade3('l', 'a', 'd')),
	]))

def flood_fill():
	bucket = ascii_layer([
		"................",
		"................",
		"................",
		"................",
		"................",
		"..hhhhhhhhhhh...",
		"..hlllaaaaaaaa..",
		"..hbbbbbbbbbsa..",
		"..hbbbbbbbbbsa..",
		"...hbbbbbbbs.a..",
		"...hbbbbbbbs.a..",
		"...hbbbbbbbs.al.",
		"....hbbbbbs..ad.",
		"................",
		"................",
		"................",
	])
	handle = ascii_layer([
		"................",
		"................",
		"......oooo......",
		".....o....o.....",
		"....o......o....",
	])
	return compose(bucket, (handle, False))

def replace_all():
	return compose(ascii_layer([
		"................",
		".lllll..........",
		".laaad..........",
		".laaad.bbbbbb...",
		".laaad......b...",
		".ldddd......b...",
		"............b...",
		"...b.......bbb..",
		"..bbb.......b...",
		"...b............",
		"...b......hhhhh.",
		"...b......hbbbs.",
		"...bbbbbb.hbbbs.",
		"..........hbbbs.",
		"..........hssss.",
		"................",
	]))

def select_area():
	ants = marching_rect(1, 1, 14, 14)
	handles = put(blank(), [(x, y) for cx, cy in ((1, 1), (13, 1), (1, 13), (13, 13)) for x in (cx, cx + 1) for y in (cy, cy + 1)], 'a')
	return compose((ants, False), (handles, False))

def select_artboard():
	board = blank()
	for y in range(1, 10):
		for x in range(1, 11): board[y][x] = 'h' if ((x - 1) // 2 + (y - 1) // 2) % 2 == 0 else 'b'
	return compose(board, ascii_layer(ARROW, 8, 6))

def add_frame():
	film = blank()
	for y in range(2, 12):
		for x in range(1, 12):
			if y in (3, 10): film[y][x] = 's' if x % 2 == 0 else 'b'
			elif 5 <= y <= 8 and 3 <= x <= 9: film[y][x] = 'h'
			else: film[y][x] = 'b'
	plus = put(blank(), [(12, y) for y in range(10, 15)] + [(x, 12) for x in range(10, 15)], 'a')
	put(plus, [(12, 12)], 'l')
	return compose(film, plus)

def place_tile():
	grid = blank()
	for y in range(1, 14):
		for x in range(1, 14):
			if (x - 1) % 4 == 0 or (y - 1) % 4 == 0: grid[y][x] = 'b'
	tile = put(blank(), [(x, y) for y in range(6, 9) for x in range(6, 9)], 'a')
	put(tile, [(6, 6), (7, 6), (6, 7)], 'l')
	return compose(grid, (tile, False))

def shapes():
	square = blank()
	for y in range(1, 9):
		for x in range(1, 9): square[y][x] = 'h' if x == 1 or y == 1 else ('s' if x == 8 or y == 8 else 'b')
	circle = blank()
	for y in range(N):
		for x in range(N):
			d = (x - 10) ** 2 + (y - 10) ** 2
			if d <= 18: circle[y][x] = 'l' if (x - 10) + (y - 10) < -3 else ('d' if (x - 10) + (y - 10) > 3 else 'a')
	return compose(square, circle)

def lines():
	curve = blank()
	p0, p1, p2 = (2, 13), (3, 3), (13, 2)
	last = None
	for i in range(0, 201):
		t = i / 200
		x = round((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0])
		y = round((1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1])
		curve[y][x] = 'b'
	ends = blank()
	for cx, cy in (p0, p2):
		for x in range(cx - 1, cx + 2):
			for y in range(cy - 1, cy + 2): ends[y][x] = 'a'
	return compose(curve, ends)

def braces():
	left = [
		".bb",
		".b.",
		".b.",
		".b.",
		".b.",
		".b.",
		"b..",
		"b..",
		".b.",
		".b.",
		".b.",
		".b.",
		".b.",
		".bb",
	]
	right = [row[::-1] for row in left]
	g = ascii_layer(left, 0, 1)
	r = ascii_layer(right, 13, 1)
	for y in range(N):
		for x in range(N):
			if r[y][x] != '.': g[y][x] = r[y][x]
	return g

def script():
	return compose(braces(), ascii_layer(SMALL_ARROW, 6, 4))

ICONS = {
	'select_artboard': select_artboard,
	'pencil': pencil,
	'eraser': eraser,
	'eye_dropper': eye_dropper,
	'flood_fill': flood_fill,
	'replace_all': replace_all,
	'select_area': select_area,
	'add_frame': add_frame,
	'place_tile': place_tile,
	'shapes': shapes,
	'lines': lines,
	'script': script,
}

# ---------------------------------------------------------------- themes

def hexrgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def mix(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))
WHITE, BLACK = (255, 255, 255), (0, 0, 0)

def read_theme(path):
	"""Window color, text color, button normal color and checkbox cursor color from a .ctss file."""
	b = open(path, 'rb').read()
	p = 0
	def col():
		nonlocal p
		c = b[p:p + 4].hex().upper(); p += 4; return c
	window = col()
	count = struct.unpack('>i', b[p:p + 4])[0]; p += 4 + 4 * count
	text = col(); p += 8
	button = col()
	return {'window': window, 'text': text, 'button': button}

# folder name -> (theme file or None, accent). Monochrome themes get a gray accent so their icons stay monochrome.
SETS = {
	'default':        (None,                 '707070'),
	'dark-theme-v2':  ('Dark Theme v2.ctss', '808080'),
	'light-theme-v2': ('Light Theme v2.ctss','797979'),
	'light-theme':    ('Light Theme.ctss',   '5A5A5A'),
	'basic-dark':     ('basic-dark.ctss',    '3A7BD5'),
	'bubblegum':      ('bubblegum.ctss',     'FF6EC7'),
	'ember':          ('ember.ctss',         'E88444'),
	'neon':           ('neon.ctss',          'FF5CAA'),
	'paper':          ('paper.ctss',         '188078'),
	'pixel-tool':     ('pixel-tool.ctss',    '3B6FB6'),
	'slate':          ('slate.ctss',         '5896EB'),
}

# Nuklear's default style: window 2D2D2D, button 323232, text AFAFAF
DEFAULT_THEME = {'window': '2D2D2DFF', 'text': 'AFAFAFFF', 'button': '323232FF'}

def palette(theme, accent):
	window, text, button = hexrgb(theme['window']), hexrgb(theme['text']), hexrgb(theme['button'])
	a = hexrgb(accent)
	light = sum(button) / 3 >= 128
	if light:
		o = text
		bdy = mix(button, WHITE, 0.75)
		h = WHITE
		s = mix(bdy, text, 0.3)
	else:
		o = mix(window, BLACK, 0.55)
		bdy = text
		h = mix(text, WHITE, 0.55)
		s = mix(text, button, 0.4)
	return {'o': o, 'b': bdy, 'h': h, 's': s, 'a': a, 'l': mix(a, WHITE, 0.4), 'd': mix(a, BLACK, 0.3)}, button, light

def render(grid, pal, scale):
	img = Image.new('RGBA', (N * scale, N * scale), (0, 0, 0, 0))
	px = img.load()
	for y in range(N):
		for x in range(N):
			c = grid[y][x]
			if c == '.': continue
			r, g, b = pal[c]
			for dy in range(scale):
				for dx in range(scale): px[x * scale + dx, y * scale + dy] = (r, g, b, 255)
	return img

def main():
	grids = {name: fn() for name, fn in ICONS.items()}
	cell = 16 * 6
	sheet = Image.new('RGBA', (cell * len(ICONS) + 8, cell * len(SETS) + 8), (128, 128, 128, 255))
	for row, (folder, (file, accent)) in enumerate(SETS.items()):
		theme = DEFAULT_THEME if file is None else read_theme(os.path.join(ROOT, 'assets', 'themes', file))
		pal, button, light = palette(theme, accent)
		os.makedirs(os.path.join(OUT, folder), exist_ok=True)
		for col, (name, grid) in enumerate(grids.items()):
			render(grid, pal, 2).save(os.path.join(OUT, folder, name + '.png'))
			tile = Image.new('RGBA', (cell - 4, cell - 4), button + (255,))
			tile.alpha_composite(render(grid, pal, 5), (6, 6))
			sheet.paste(tile, (4 + col * cell, 4 + row * cell))
	sheet.save(SHEET)
	print('wrote', len(SETS), 'sets of', len(ICONS))

main()
