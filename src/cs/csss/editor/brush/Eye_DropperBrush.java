package cs.csss.editor.brush;

import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.SetActiveColorEvent;
import cs.csss.engine.Pixel;
import cs.csss.project.Artboard;
import cs.csss.project.IndexPixel;
import cs.csss.project.LayerPixel;

/**
 * Sets the current color in the left hand side panel to a clicked pixel
 */
public class Eye_DropperBrush extends CSSSBrush {

	public Eye_DropperBrush() {
		
		super("Eyedropper sets the active color to the color of a clicked pixel on an artboard, or the palette cell while drawing with cells." , false);
		
	}

	@Override public CSSSEvent use(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		LayerPixel layerPixel = artboard.activeLayer().get(xIndex, yIndex);
		Pixel color;

		if(layerPixel == null) color = editor.currentColor();
		//while drawing with palette cells, the cell is picked rather than its color
		else if(editor.usingPaletteCell()) color = new IndexPixel(layerPixel.unsignedLookupX() , layerPixel.unsignedLookupY());
		else color = artboard.getColorFromIndicesOfPalette(layerPixel.lookupX, layerPixel.lookupY);

		return new SetActiveColorEvent(editor , color);

	}

	@Override public boolean canUse(Artboard artboard, Editor editor, int xIndex, int yIndex) {

		if(!super.canUse(artboard, editor, xIndex, yIndex) || !editor.cursorInBoundsForBrush()) return false;

		//only pick when the color would change, otherwise holding the mouse would push an undoable event every frame
		LayerPixel layerPixel = artboard.activeLayer().get(xIndex, yIndex);
		if(layerPixel == null) return false;
		if(editor.usingPaletteCell()) return layerPixel.compareTo(editor.currentColor()) != 0;
		return artboard.getColorFromIndicesOfPalette(layerPixel.lookupX, layerPixel.lookupY).compareTo(editor.selectedColorValues()) != 0;

	}

}