'''
Fills the active layer of the artboard with a blue gradient, dark at the bottom left and bright at the top right. In gray projects it is a
gray gradient. Undoable.
'''
from cs.csss.utils import ScriptingUtils2
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1

def ColoredGradient(artboard , editor):
	return ColoredGradientEvent(artboard)

def opaque(channels , red , green , blue):
	'''Returns the channel bytes of an opaque color, given as 0 to 255, for a project of 1 (gray), 2 (gray, alpha), 3 (RGB) or 4 (RGBA)
	channels.'''
	values = ScriptingUtils2.bytes(channels)
	if channels <= 2:
		#a gray as bright as the strongest channel, so the gradient still shows
		values[0] = ScriptingUtils2.doubleToByte(float(max(red , green , blue)))
	else:
		values[0] = ScriptingUtils2.doubleToByte(float(red))
		values[1] = ScriptingUtils2.doubleToByte(float(green))
		values[2] = ScriptingUtils2.doubleToByte(float(blue))
	if channels % 2 == 0:
		values[channels - 1] = -1
	return values

class ColoredGradientEvent(CSSSEvent):
	def __init__(self , artboard):
		super(ColoredGradientEvent , self).__init__(True , False)
		self.artboard = artboard
		self.previousContents = None

	def _do(self):
		artboard = self.artboard
		width = artboard.width()
		height = artboard.height()
		if self.previousContents == None:
			self.previousContents = artboard.getRegionOfLayerPixels(0 , 0 , width , height)

		channels = artboard.activeLayerChannelsPerPixel()
		for row in range(height):
			for col in range(width):
				blue = (float(col) / width * 127.0) + (float(row) / height * 128.0)
				pixel = artboard.createPalettePixel(opaque(channels , 0 , 0 , blue))
				artboard.putColorInImage(col , row , 1 , 1 , pixel)

	def undo(self):
		self.artboard.replace(0 , 0 , self.artboard.width() , self.artboard.height() , self.previousContents)
