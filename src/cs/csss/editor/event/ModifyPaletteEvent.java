package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.PaletteArtboard;

/**
 * Overwrites a palette pixel to a new value. Every index pixel that pointed to that value will display a different color after this.
 */
@RenderThreadOnly public class ModifyPaletteEvent extends CSSSEvent {

	private final int xIndex , yIndex;

	private final ColorPixel newValue , oldValue;
	
	private final Artboard artboard;

	//nullable, used to refresh blended colors derived from the edited one
	private final CSSSProject project;

	/**
	 * Creates a modify palette event that refreshes the blended colors of every artboard of {@code project} that uses the edited color.
	 *
	 * @param project the project owning {@code artboard}
	 * @param artboard an artboard
	 * @param paletteXIndex x index of the palette pixel to change
	 * @param paletteYIndex y index of the palette pixel to change
	 * @param newValue new color to write in the palette
	 */
	public ModifyPaletteEvent(CSSSProject project , Artboard artboard , int paletteXIndex , int paletteYIndex , ColorPixel newValue) {

		super(true , false);
		this.project = project;
		this.artboard = artboard;
		this.xIndex = paletteXIndex;
		this.yIndex = paletteYIndex;
		this.newValue = newValue;
		this.oldValue = artboard.getColorFromIndicesOfPalette(paletteXIndex, paletteYIndex);

	}

	/**
	 * Creates a modify palette event.
	 * 
	 * @param artboard an artboard
	 * @param paletteXIndex x index of the palette pixel to change
	 * @param paletteYIndex y index of the palette pixel to change
	 * @param newValue new color to write in the palette
	 */
	public ModifyPaletteEvent(Artboard artboard , int paletteXIndex , int paletteYIndex , ColorPixel newValue) {

		//without a project, only this artboard's blends can be refreshed
		this(null , artboard , paletteXIndex , paletteYIndex , newValue);

	}

	@Override public void _do() {
				
		artboard.replacePalettePixelAtIndex(xIndex, yIndex, newValue);
		refreshBlends();

	}

	@Override public void undo() {
		
		artboard.replacePalettePixelAtIndex(xIndex, yIndex, oldValue);
		refreshBlends();

	}

	private void refreshBlends() {

		//the palette editor's colors are copied into the real palette when its artboard refreshes
		if(artboard instanceof PaletteArtboard) artboard.refreshImage();
		else if(project != null) project.refreshArtboardsAfterPaletteEdit(artboard.activeLayer().palette());
		else if(artboard.isActiveLayerVisual()) artboard.refreshImage();

	}

}
