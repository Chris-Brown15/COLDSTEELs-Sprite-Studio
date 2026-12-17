'''
Draws the Mandelbrot set into the active layer of the artboard. Undoable. Its argument is the number of iterations, 1000 if none is given.

Based on https://en.wikipedia.org/wiki/Mandelbrot_set, with the normalization from
https://stats.stackexchange.com/questions/281162/scale-a-number-between-a-range

This isn't optimized and may hold up Sprite Studio for a while on large artboards and slower machines.
'''
from cs.csss.utils import ScriptingUtils2
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1
takesArguments = True
argumentDialogueText = "Input the number of iterations, or nothing for 1000."

X_MIN = -2.0
X_MAX = 0.47
Y_MIN = -1.12
Y_MAX = 1.12

def Mandelbrot(artboard , editor , arguments):
	iterations = int(arguments.get(0)) if arguments.size() > 0 else 1000
	return MandelbrotEvent(artboard , max(iterations , 1))

def opaque(channels , red , green , blue):
	'''Returns the channel bytes of an opaque color, given as 0 to 255, for a project of 1 (gray), 2 (gray, alpha), 3 (RGB) or 4 (RGBA)
	channels.'''
	values = ScriptingUtils2.bytes(channels)
	if channels <= 2:
		values[0] = ScriptingUtils2.doubleToByte(float(red + green + blue) / 3.0)
	else:
		values[0] = ScriptingUtils2.doubleToByte(float(red))
		values[1] = ScriptingUtils2.doubleToByte(float(green))
		values[2] = ScriptingUtils2.doubleToByte(float(blue))
	if channels % 2 == 0:
		values[channels - 1] = -1
	return values

class MandelbrotEvent(CSSSEvent):
	def __init__(self , artboard , iterations):
		super(MandelbrotEvent , self).__init__(True , False)
		self.artboard = artboard
		self.iterations = iterations
		self.width = artboard.width()
		self.height = artboard.height()
		self.previousContents = None

	def _do(self):
		artboard = self.artboard
		if self.previousContents == None:
			self.previousContents = artboard.getRegionOfLayerPixels(0 , 0 , self.width , self.height)

		#one color per iteration count, made again on redo since the palette may have changed since
		channels = artboard.activeLayerChannelsPerPixel()
		colors = []
		for i in range(self.iterations):
			#pow with a modulus keeps the numbers small, where i to the power i would overflow
			red = pow(i , i , 256)
			green = pow(i , 2 , 256)
			blue = pow(i , 3 , 256)
			colors.append(artboard.createPalettePixel(opaque(channels , red , green , blue)))

		for row in range(self.height):
			y0 = float(row) / self.height * (Y_MAX - Y_MIN) + Y_MIN
			for col in range(self.width):
				x0 = float(col) / self.width * (X_MAX - X_MIN) + X_MIN
				x = 0.0
				y = 0.0
				i = 0
				while (x * x) + (y * y) <= 4 and i < self.iterations:
					xtemp = (x * x) - (y * y) + x0
					y = (2 * x * y) + y0
					x = xtemp
					i = i + 1

				artboard.putColorInImage(col , row , 1 , 1 , colors[min(i , self.iterations - 1)])

	def undo(self):
		self.artboard.replace(0 , 0 , self.width , self.height , self.previousContents)
