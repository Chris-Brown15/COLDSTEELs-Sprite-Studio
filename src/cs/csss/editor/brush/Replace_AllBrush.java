package cs.csss.editor.brush;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.ModifyPaletteEvent;
import cs.csss.editor.event.NOPEvent;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.Pixel;
import cs.csss.project.Artboard;

/**
 * Brush used to replace a color within a palette to the selected color in the left hand side panel.
 */
@RenderThreadOnly public class Replace_AllBrush extends CSSSBrush {

	/**
	 * Creates a new replace all brush.
	 */
	public Replace_AllBrush() {

		super("Replaces all pixels of the value of the clicked pixel on the current artboard with the active color." , false);

	}

	@Override public CSSSEvent use(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		LookupPixel clickedPixel = artboard.getIndexPixelAtIndices(xIndex, yIndex);		
		Pixel editorSelected = editor.selectedColorValues();
		if(editorSelected instanceof LookupPixel) return new NOPEvent();
		return new ModifyPaletteEvent(editor.project() , artboard , clickedPixel.unsignedLookupX() , clickedPixel.unsignedLookupY() , (ColorPixel)editorSelected);

	}

	@Override public boolean canUse(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		if(!super.canUse(artboard, editor, xIndex, yIndex) || !editor.cursorInBoundsForBrush()) return false;

		LookupPixel clickedPixel = artboard.getIndexPixelAtIndices(xIndex, yIndex);
		//(0 , 0) and (1 , 0) are the checkered background colors, replacing them would recolor the background everywhere
		if(clickedPixel.unsignedLookupY() == 0 && clickedPixel.unsignedLookupX() < 2) return false;

		//only replace when it would change something, otherwise holding the mouse would push an event every frame
		if(!(editor.selectedColorValues() instanceof ColorPixel selected)) return false;
		return artboard.getColorPointedToBy(clickedPixel).compareTo(selected) != 0;

	}

}