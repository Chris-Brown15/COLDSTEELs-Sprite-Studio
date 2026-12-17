'''
Fills the Select Area selection on the current artboard with a gray gradient, in the active layer. Select a rectangle or a lasso with the
Select Area brush, then run this. Only selected pixels change. Undoable.
'''
from cs.csss.utils import ScriptingUtils2
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1

def GradientSelection(artboard , editor):
	selection = editor.selectAreaSelection()
	#returning None does nothing, which is right when nothing on this artboard is selected
	if not selection.active() or selection.artboard() != artboard:
		print("GradientSelection: select an area of the current artboard with the Select Area brush first.")
		return None
	return GradientSelectionEvent(artboard , selection)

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

class GradientSelectionEvent(CSSSEvent):
	def __init__(self , artboard , selection):
		super(GradientSelectionEvent , self).__init__(True , False)
		self.artboard = artboard
		#copied now, since the user may change the selection before this event is redone
		self.leftX = selection.leftX()
		self.bottomY = selection.bottomY()
		self.width = selection.width()
		self.height = selection.height()
		mask = selection.mask()
		self.mask = None if mask == None else [list(row) for row in mask]
		self.previousContents = None

	def selected(self , row , col):
		return self.mask == None or self.mask[row][col]

	def _do(self):
		artboard = self.artboard
		if self.previousContents == None:
			self.previousContents = artboard.getRegionOfLayerPixels(self.leftX , self.bottomY , self.width , self.height)

		channels = artboard.activeLayerChannelsPerPixel()
		for row in range(self.height):
			for col in range(self.width):
				if not self.selected(row , col):
					continue
				value = (float(col) / self.width * 127.0) + (float(row) / self.height * 127.0)
				pixel = artboard.createPalettePixel(opaque(channels , value , value , value))
				artboard.putColorInImage(self.leftX + col , self.bottomY + row , 1 , 1 , pixel)

	def undo(self):
		self.artboard.replace(self.leftX , self.bottomY , self.width , self.height , self.previousContents)
