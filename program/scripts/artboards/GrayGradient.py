'''
Fills the active layer of the artboard with a gray gradient, dark at the bottom left and light at the top right. Undoable.
'''
from cs.csss.utils import ScriptingUtils2
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1

def GrayGradient(artboard , editor):
	return GrayGradientEvent(artboard)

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
	#2 and 4 channel projects have alpha in their last channel
	if channels % 2 == 0:
		values[channels - 1] = -1
	return values

class GrayGradientEvent(CSSSEvent):
	def __init__(self , artboard):
		#it changes pixels, so it runs on the render thread, and it can be undone
		super(GrayGradientEvent , self).__init__(True , False)
		self.artboard = artboard
		self.previousContents = None

	def _do(self):
		artboard = self.artboard
		width = artboard.width()
		height = artboard.height()
		#remember the active layer's pixels the first time, so undo can put them back; None marks an empty position
		if self.previousContents == None:
			self.previousContents = artboard.getRegionOfLayerPixels(0 , 0 , width , height)

		channels = artboard.activeLayerChannelsPerPixel()
		for row in range(height):
			for col in range(width):
				value = (float(col) / width * 127.0) + (float(row) / height * 128.0)
				pixel = artboard.createPalettePixel(opaque(channels , value , value , value))
				artboard.putColorInImage(col , row , 1 , 1 , pixel)

	def undo(self):
		#replace puts the old pixels back into the active layer, removes the ones that were empty, then redraws the artboard
		self.artboard.replace(0 , 0 , self.artboard.width() , self.artboard.height() , self.previousContents)
