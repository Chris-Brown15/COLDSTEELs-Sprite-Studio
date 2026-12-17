'''
How to write an artboard script. This file is the reference for all script types: the others point back here for what they share.

Scripts are Python 2.7, run by Jython, which ships inside Sprite Studio, so nobody needs Python installed. Scripts call Sprite Studio's Java
classes directly: import them like Python modules (from cs.csss.project import Artboard) and call their public methods.

THE FOUR SCRIPT TYPES
Each type has its own folder in program/scripts:
	artboards	act on the current artboard (this file)
	projects	act on the whole project
	brushes		make a brush for the brush strip
	exporters	write exported images in a format of their own

EVERY SCRIPT DECLARES ITS API VERSION
	scriptApiVersion = 1
Sprite Studio refuses scripts written for another version of the scripting API and says which version they need.

WHAT AN ARTBOARD SCRIPT DEFINES
	scriptApiVersion	required, see above
	takesArguments		optional, False if missing. If True, the user is asked to type arguments before the script runs.
	argumentDialogueText	optional, text shown when asking for arguments.
	a function named after the file (without .py), receiving (artboard , editor), or (artboard , editor , arguments) if takesArguments is
	True. arguments is a Java List of strings: what the user typed, split on spaces, with "double quotes" grouping words.

The function returns an event, an instance of a class extending CSSSEvent, which Sprite Studio then does and puts on the undo stack.
It may return None instead when there is nothing to do; nothing is pushed then.

EVENTS
Almost every change in Sprite Studio is an event. An event extends cs.csss.editor.event.CSSSEvent and calls its constructor with two
booleans:
	isRenderEvent		True if the event changes pixels, or anything else on the graphics card. Render events run on the render
				thread, which is not the main thread when Sprite Studio is launched with -mt. Anything that changes an
				artboard's pixels must be a render event.
	isTransientEvent	True if the event can't be undone. It isn't kept on the undo stack. It still defines undo(), which
				does nothing.

	_do()	does the event's work. It runs again when the user redoes the event, so it must give the same result every time.
	undo()	takes the work back. To undo pixel changes, save the active layer's pixels the first time _do() runs, with
		artboard.getRegionOfLayerPixels(leftX , bottomY , width , height), and put them back in undo() with
		artboard.replace(leftX , bottomY , width , height , savedPixels). See GrayGradient.py.

__init__() runs on the main thread when the event is made. Don't change pixels there; do that in _do().

An event that holds memory that must be freed by hand, such as a Java ByteBuffer, extends cs.csss.editor.event.CSSSMemoryEvent instead
and defines shutDown() and isFreed(). Sprite Studio calls shutDown() once the event can no longer be undone or redone, as for its own
events. Its constructor takes a third value, when to shut down: CSSSMemoryEvent.SHUTDOWN_ON_REMOVE_FROM_UNDO,
CSSSMemoryEvent.SHUTDOWN_ON_REMOVE_FROM_REDO, or both joined with |.

THE SELECT AREA SELECTION
Scripts don't select pixels themselves. The user selects with the Select Area brush (rectangle or lasso), then runs a script, which reads
the selection with editor.selectAreaSelection():
	selection.active()		whether anything is selected
	selection.artboard()		the artboard it is on; check it is the artboard your script was given
	selection.leftX() , .bottomY() , .width() , .height()	its bounds, in the artboard's pixel indices
	selection.mask()		None if every pixel of the bounds is selected, otherwise a grid indexed [row][column] from the
					bounds' bottom left, True where selected
See GradientSelection.py and SelectionToArtboard.py.

ERRORS
When a script raises an error, Sprite Studio shows it in a notification with the end of the Python traceback and keeps running. The whole
traceback is written to the console, so launch Sprite Studio with a console while writing scripts.

EDITING SCRIPTS
A script is loaded again whenever its file changes, so edits take effect the next time it runs. Module level variables keep their values
between runs until then.

WHAT SCRIPTS SHOULDN'T TOUCH
Nonvisual layers hold data that follows the NVQ specification, and level tiles follow STEEL's Tiles. Scripts aren't given ways to edit
either, and artboard and project scripts don't run while a nonvisual layer is active.

This example prints the arguments it was given when done, and prints them reversed when undone.
'''
from cs.csss.editor.event import CSSSEvent
from java.lang import StringBuilder

scriptApiVersion = 1
takesArguments = True
argumentDialogueText = "This text appears when the user is asked for arguments. Separate them with spaces."

def __ExampleArtboardScript(artboard , editor , arguments):
	return ExampleEvent(artboard , arguments)

class ExampleEvent(CSSSEvent):
	def __init__(self , artboard , arguments):
		#printing changes no pixels, so this isn't a render event, and it can be undone, so it isn't transient
		super(ExampleEvent , self).__init__(False , False)
		self.artboard = artboard
		self.arguments = arguments

	def _do(self):
		for argument in self.arguments:
			print(argument)

	def undo(self):
		for argument in self.arguments:
			print(StringBuilder(argument).reverse().toString())
