'''
How to write a brush script. Read artboards/__ExampleArtboardScript.py first: it explains the API version, events, threads and errors,
which brushes share.

A brush script makes the Script Brush in the brush strip. Pick the script by double clicking the Script Brush's icon. The script defines:
	scriptApiVersion	required, 1
	tooltip			optional, the brush's description, "" if missing
	stateful		optional, False if missing. A stateful brush's update() is called every frame.
	a function named after the file (without .py), receiving (tooltip , stateful) and returning the brush.

The brush is an instance of a class extending one of two Java classes:
	cs.csss.editor.brush.CSSSBrush			a brush with no size
	cs.csss.editor.brush.CSSSModifyingBrush		a brush with a radius the user sets in the brush's options, like the pencil.
							See __DiagonalBrush.py.
Their constructors take the tooltip and stateful values. Without an __init__, the function's arguments go straight to the constructor, as
below.

THE BRUSH'S METHODS
All of them run on the render thread, so they may change pixels.
	canUse(artboard , editor , xIndex , yIndex)	returns whether the brush should be used now. It runs every frame the cursor is over
							the current artboard; xIndex and yIndex are the pixel under the cursor. Only when it
							returns True is use() called, so return False whenever using the brush would change
							nothing: every use makes an event, and each one takes a place on the undo stack.
	use(artboard , editor , xIndex , yIndex)	returns the event that does what the brush does, or None to do nothing.
	update(artboard , editor)			optional, called every frame before canUse() if stateful is True. artboard may be
							None.

Typical canUse() idioms: Control.ARTBOARD_INTERACT.pressed() is true while the button for drawing is held, so the brush is used every
frame of a stroke; Control.ARTBOARD_INTERACT.struck() is true only on the frame it was pressed, so the brush is used once per click.

Brushes can read the Select Area selection like any script, through editor.selectAreaSelection(); its outline stays on screen while the
Script Brush is chosen.

If the brush raises an error, Sprite Studio shows it and goes back to the pencil.

This example prints when clicked, and prints again backward when undone.
'''
from cs.csss.engine import Control
from cs.csss.editor.brush import CSSSBrush
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1
tooltip = "Prints a message when clicked."
stateful = False

def __SimpleBrush(tooltip , stateful):
	return SimpleBrush(tooltip , stateful)

class SimpleBrush(CSSSBrush):
	def canUse(self , artboard , editor , xIndex , yIndex):
		return Control.ARTBOARD_INTERACT.struck()

	def use(self , artboard , editor , xIndex , yIndex):
		return SimpleBrushEvent(xIndex , yIndex)

class SimpleBrushEvent(CSSSEvent):
	def __init__(self , xIndex , yIndex):
		#printing changes no pixels, so this isn't a render event; it can be undone
		super(SimpleBrushEvent , self).__init__(False , False)
		self.xIndex = xIndex
		self.yIndex = yIndex

	def _do(self):
		print("Hello from pixel (%d , %d)" % (self.xIndex , self.yIndex))

	def undo(self):
		print(")%d , %d( lexip morf olleH" % (self.yIndex , self.xIndex))
