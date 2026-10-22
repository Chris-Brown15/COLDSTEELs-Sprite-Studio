package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.Pixel;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;

/**
 * Generic event for modifying an artboard index texture layers. This event will write to the index texture conditionally based on layer 
 * logic. This event therefore does its own logic based on the active layer.
 * 
 * @author Chris Brown
 *
 */
@RenderThreadOnly public class ModifyArtboardImageEvent extends CSSSEvent {

	private final Artboard artboard;
	private final int xIndex , yIndex , width , height;	
	private final Pixel color;
	private int numberAddedColors = 0 , usedSlotsAfter = 0;
	private final LookupPixel[][] previousRegion;

	/**
	 * Creates a modify artboard image event.
	 * 
	 * @param artboard an artboard to modify
	 * @param xIndex left x index of a region
	 * @param yIndex bottom y index of a region
	 * @param width width of a region
	 * @param height height of a region
	 * @param color color to put in the region
	 */
	public ModifyArtboardImageEvent(Artboard artboard , int xIndex , int yIndex , int width , int height , Pixel color) {

		super(true , false);

		if(xIndex < 0) { 
			
			//shave off the extra
			width += xIndex;
			xIndex = 0;
			
		} 
		
		if(yIndex < 0) {
			
			height +=  yIndex;
			yIndex = 0;
			
		} 

		if(xIndex + width > artboard.width()) width = artboard.width() - xIndex;
		if(yIndex + height > artboard.height()) height = artboard.height() - yIndex;
		
		this.artboard = artboard;
		this.xIndex = xIndex;
		this.yIndex = yIndex;
		this.width = width;
		this.height = height;
		
		this.previousRegion = artboard.getRegionOfLayerPixels(xIndex, yIndex, width, height);

		this.color = color.clone();
		
	}

	@Override public void _do() {

		ArtboardPalette palette = artboard.activeLayer().palette();
		int usedSlotsBefore = usedSlots(palette);

		artboard.putColorInImage3(xIndex, yIndex, width, height, color);

		//blending can add many colors at once, possibly spanning rows, so count slots rather than columns
		usedSlotsAfter = usedSlots(palette);
		numberAddedColors = usedSlotsAfter - usedSlotsBefore;

	}

	@Override public void undo() {

		ArtboardPalette palette = artboard.activeLayer().palette();

		/*
		 * Only pop when this event's colors are still the newest. Refreshes outside of events (hiding a layer, editing the palette) can
		 * append blended colors that the image still points at, and popping those instead would leave pixels pointing at cleared slots.
		 * Colors that aren't popped just stay in the palette.
		 */
		if(numberAddedColors != 0 && usedSlots(palette) == usedSlotsAfter) {

			for(int i = 0 ; i < numberAddedColors ; i++) palette.popRecentColor();

		}

		artboard.replace(xIndex, yIndex, width, height, previousRegion);
		
	}

	private static int usedSlots(ArtboardPalette palette) {

		return palette.currentRow() * palette.width() + palette.currentCol();

	}

}
