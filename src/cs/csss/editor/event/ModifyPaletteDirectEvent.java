/**
 * 
 */
package cs.csss.editor.event;

import cs.csss.engine.ColorPixel;
import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;

/**
 * Event used to modify an {@link ArtboardPalette} at a given position. This event can be undone, resetting the color at the given position to the last
 * color.
 */
@RenderThreadOnly public class ModifyPaletteDirectEvent extends CSSSEvent {

	private final ArtboardPalette palette;	
	private ColorPixel oldValue , newValue;
	private final int xIndex , yIndex;

	//nullable, used to refresh blended colors derived from the edited one
	private final CSSSProject project;

	/**
	 * Creates a new modify palette direct event that refreshes the blended colors of {@code project}'s artboards after each change.
	 *
	 * @param project the project owning {@code palette}
	 * @param palette the palette to modify
	 * @param xIndex the x index of the position to modify
	 * @param yIndex the y index of the position to modify
	 * @param newColor the new color to put in the given position
	 */
	public ModifyPaletteDirectEvent(CSSSProject project , ArtboardPalette palette , int xIndex , int yIndex , ColorPixel newColor) {

		super(true , false);
		this.project = project;
		this.palette = palette;
		this.xIndex = xIndex;
		this.yIndex = yIndex;
		this.newValue = newColor;

	}
	
	/**
	 * Creates a new modify palette direct event. 
	 * 
	 * @param palette — the palette to modify
	 * @param xIndex — the x index of the position to modify
	 * @param yIndex — the y index of the position to modify
	 * @param newColor — the new color to put in the given position
	 */
	public ModifyPaletteDirectEvent(ArtboardPalette palette , int xIndex , int yIndex , ColorPixel newColor) {

		this(null , palette , xIndex , yIndex , newColor);

	}

	@Override public void _do() {
		
		if(oldValue == null) oldValue = palette.get(xIndex, yIndex);
		palette.put(xIndex, yIndex, newValue);
		if(project != null) project.refreshArtboardsAfterPaletteEdit(palette);

	}

	@Override public void undo() {
		
		palette.put(xIndex, yIndex, oldValue);
		if(project != null) project.refreshArtboardsAfterPaletteEdit(palette);

	}

}
