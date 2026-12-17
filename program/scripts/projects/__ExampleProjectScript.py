'''
How to write a project script. Read artboards/__ExampleArtboardScript.py first: project scripts work like artboard scripts, except:
	the function named after the file receives (project , editor) instead of (artboard , editor), and
	project scripts never take arguments, so takesArguments and argumentDialogueText do nothing here.

The project's lists are Java iterators; walk them with hasNext() and next():
	project.allArtboards()		every artboard
	project.animations()		every animation
	project.visualLayers()		the visual layer types every artboard has

This example prints the project's animations, visual layers and artboards. It changes nothing, so it isn't a render event, and it is
transient: there is nothing to undo.
'''
from cs.csss.editor.event import CSSSEvent

scriptApiVersion = 1

def __ExampleProjectScript(project , editor):
	return PrintProjectEvent(project)

class PrintProjectEvent(CSSSEvent):
	def __init__(self , project):
		super(PrintProjectEvent , self).__init__(False , True)
		self.project = project

	def _do(self):
		animations = self.project.animations()
		while animations.hasNext():
			print("Animation: " + animations.next().name())

		layers = self.project.visualLayers()
		while layers.hasNext():
			print("Visual layer: " + layers.next().name())

		artboards = self.project.allArtboards()
		while artboards.hasNext():
			artboard = artboards.next()
			print("Artboard: %s, %d x %d" % (artboard.name() , artboard.width() , artboard.height()))

	def undo(self):
		pass
