'''
Copies the active layer's pixels in the Select Area selection into a new artboard the size of the selection's bounds. With a lasso, only
the selected pixels are copied. The new artboard can't be removed by undo; remove it from the artboard's inspector.
'''
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1

def SelectionToArtboard(artboard , editor):
	selection = editor.selectAreaSelection()
	if not selection.active() or selection.artboard() != artboard:
		print("SelectionToArtboard: select an area of the current artboard with the Select Area brush first.")
		return None
	return SelectionToArtboardEvent(artboard , editor.project() , selection)

class SelectionToArtboardEvent(CSSSEvent):
	def __init__(self , artboard , project , selection):
		#making an artboard uses the graphics card, and this can't be undone
		super(SelectionToArtboardEvent , self).__init__(True , True)
		self.artboard = artboard
		self.project = project
		self.leftX = selection.leftX()
		self.bottomY = selection.bottomY()
		self.width = selection.width()
		self.height = selection.height()
		mask = selection.mask()
		self.mask = None if mask == None else [list(row) for row in mask]

	def _do(self):
		#read here, on the render thread, rather than when the event was made: the pixels are read where they are changed
		pixels = self.artboard.getRegionOfLayerPixels(self.leftX , self.bottomY , self.width , self.height)
		if self.mask != None:
			for row in range(self.height):
				for col in range(self.width):
					#positions left None aren't written into the new artboard
					if not self.mask[row][col]:
						pixels[row][col] = None

		newArtboard = self.project.createArtboard(self.width , self.height)
		newArtboard.putColorsInImage(0 , 0 , self.width , self.height , pixels)

	def undo(self):
		pass
