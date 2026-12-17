'''
An exporter script: writes the exported image's bytes as they are, with no header, to a .raw file. Choose it in the export dialogue's
Script row.

An exporter script defines scriptApiVersion = 1 and a function named export (whatever the file is called), receiving:
	filepath	where to write: the export folder and name, with no extension, so the script adds its own
	pixelData	a Java ByteBuffer of the image's pixels, channels bytes per pixel, as read from the graphics card: the first
			row is the image's bottom row
	width , height	the image's size in pixels
	channels	bytes per pixel: 1 (gray), 2 (gray, alpha), 3 (RGB) or 4 (RGBA)

Other exporters may run at the same time, so pixelData is the script's own view of the pixels: moving its position affects no one else.
Don't keep it after export returns, since Sprite Studio frees the pixels then. If export raises an error, it is shown, and the other
formats chosen in the dialogue are still exported. Choosing Export Palettes also exports each palette through the script.
'''
from java.io import FileOutputStream

scriptApiVersion = 1

def export(filepath , pixelData , width , height , channels):
	#set first, so finally can tell whether the file was opened
	writer = None
	try:
		writer = FileOutputStream(filepath + ".raw")
		while pixelData.hasRemaining():
			writer.write(pixelData.get())
	finally:
		if writer != None:
			writer.close()
