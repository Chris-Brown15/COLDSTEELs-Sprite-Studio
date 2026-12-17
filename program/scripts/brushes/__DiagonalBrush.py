'''
An example of a brush with a radius. See __SimpleBrush.py for how brush scripts work.

A brush extending CSSSModifyingBrush has a radius, which the user sets in the brush's options (double click the Script Brush's icon) or
with the Brush Size Up and Down controls. It gives the brush:
	self.radius()			the radius
	self.centerAroundRadius(xIndex , yIndex , artboardWidth , artboardHeight)
					the square of pixels within the radius of (xIndex , yIndex), cut to the artboard, as a list of four
					numbers: [left x , bottom y , width , height]. Working within it never reaches past the artboard's edges.
Sprite Studio draws the square around the cursor while the brush is chosen.

This brush draws a diagonal line, from bottom left to top right, across the square under the cursor, in the color chosen in the color
panel.
'''
from cs.csss.engine import Control
from cs.csss.editor.brush import CSSSModifyingBrush
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1
tooltip = "Draws a diagonal line across the brush's square."
stateful = False

def __DiagonalBrush(tooltip , stateful):
	return DiagonalBrush(tooltip , stateful)

def diagonal(region):
	'''Returns the pixels on the diagonal of a region from centerAroundRadius(), from its bottom left corner.'''
	leftX , bottomY , width , height = region[0] , region[1] , region[2] , region[3]
	return [(leftX + i , bottomY + i) for i in range(min(width , height))]

class DiagonalBrush(CSSSModifyingBrush):
	def canUse(self , artboard , editor , xIndex , yIndex):
		#the usual idiom: only while the button for drawing is held
		if not Control.ARTBOARD_INTERACT.pressed():
			return False
		#and only if some pixel of the line would change, so a stroke over a finished line doesn't fill the undo stack
		color = editor.currentColor()
		region = self.centerAroundRadius(xIndex , yIndex , artboard.width() , artboard.height())
		for (x , y) in diagonal(region):
			if not artboard.doColorsMatch(color , x , y):
				return True
		return False

	def use(self , artboard , editor , xIndex , yIndex):
		#copied, since centerAroundRadius returns the same array each time it is called
		region = list(self.centerAroundRadius(xIndex , yIndex , artboard.width() , artboard.height()))
		return DiagonalEvent(artboard , region , editor.currentColor())

class DiagonalEvent(CSSSEvent):
	def __init__(self , artboard , region , color):
		super(DiagonalEvent , self).__init__(True , False)
		self.artboard = artboard
		self.region = region
		self.color = color
		self.previousContents = None

	def _do(self):
		leftX , bottomY , width , height = self.region
		if self.previousContents == None:
			self.previousContents = self.artboard.getRegionOfLayerPixels(leftX , bottomY , width , height)
		#putColorInImage2 takes the current color whether it is a color or a palette cell
		for (x , y) in diagonal(self.region):
			self.artboard.putColorInImage2(x , y , 1 , 1 , self.color)

	def undo(self):
		leftX , bottomY , width , height = self.region
		self.artboard.replace(leftX , bottomY , width , height , self.previousContents)
