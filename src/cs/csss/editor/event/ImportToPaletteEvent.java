package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.RegionClipboard.Source;
import cs.csss.engine.LookupPixel;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.IndexPixel;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;
import cs.csss.project.PaletteArtboard;

/**
 * Pastes colors copied from an artboard into the palette editor's canvas, which writes them into the palette's cells, and optionally points
 * the pixels they were copied from at those cells, so the copied art draws from the palette from then on. Undoing puts back both.
 * <p>
 * 	A source pixel is pointed at the cell its color was pasted into only if that cell holds the same color in the primary palette, which
 * 	skips cells the canvas refused (the checkered background cells, cells outside a soloed subregion) and pixels changed since the copy.
 * 	The primary palette must be shown, since the cells of other palettes aren't written into the primary.
 * </p>
 */
@RenderThreadOnly public class ImportToPaletteEvent extends PasteRegionEvent {

	private final Source source;
	private final boolean remap;
	//where the contents' bottom left pixel was placed, before clipping to the canvas
	private final int placeLeftX , placeBottomY;

	//built the first time this event is done, then reused on redo
	private LayerPixel[] previous , remapped;
	private int remapLeftX , remapBottomY , remapRightX , remapTopY;

	/**
	 * Creates an import to palette event.
	 *
	 * @param canvas the shown palette's canvas
	 * @param leftX left x index to paste at, which may be off the canvas
	 * @param bottomY bottom y index to paste at, which may be off the canvas
	 * @param contents lookups into the canvas's palette, indexed {@code [row][column]} from the bottom left; {@code null} entries are skipped
	 * @param source where {@code contents[0][0]} was copied from
	 * @param remap whether to point the source pixels at the cells they are pasted into
	 * @throws IllegalArgumentException if no part of the region lies on {@code canvas}.
	 */
	public ImportToPaletteEvent(PaletteArtboard canvas , int leftX , int bottomY , LookupPixel[][] contents , Source source , boolean remap) {

		super(canvas , leftX , bottomY , contents);
		this.source = source;
		this.remap = remap;
		placeLeftX = leftX;
		placeBottomY = bottomY;

	}

	@Override public void _do() {

		super._do();
		if(!remap || source.artboard().isFreed()) return;

		if(remapped == null) findRemapped();
		if(remapped.length == 0) return;

		Layer layer = source.layer();
		for(LayerPixel x : remapped) layer.put(x);
		refreshSource();

	}

	@Override public void undo() {

		if(remapped != null && remapped.length != 0 && !source.artboard().isFreed()) {

			Layer layer = source.layer();
			for(LayerPixel x : previous) layer.put(x);
			refreshSource();

		}

		super.undo();

	}

	/*
	 * Finds the source pixels whose color now sits in the cell they were pasted into, in the primary palette, and the pixels they become.
	 */
	private void findRemapped() {

		PaletteArtboard canvas = (PaletteArtboard) artboard;
		ArtboardPalette primary = canvas.paletteSet().primary().palette();
		Layer layer = source.layer();

		//only the shown palette's cells are written, so with another palette shown the primary's cells don't hold the pasted colors
		if(canvas.target() != primary) {

			previous = remapped = new LayerPixel[0];
			return;

		}

		int count = 0;
		LayerPixel[] before = new LayerPixel[width() * height()] , after = new LayerPixel[before.length];
		remapLeftX = Integer.MAX_VALUE;
		remapBottomY = Integer.MAX_VALUE;
		remapRightX = Integer.MIN_VALUE;
		remapTopY = Integer.MIN_VALUE;

		for(int cellY = bottomY() ; cellY < bottomY() + height() ; cellY++) for(int cellX = leftX() ; cellX < leftX() + width() ; cellX++) {

			int x = source.leftX() + cellX - placeLeftX , y = source.bottomY() + cellY - placeBottomY;
			if(x < 0 || y < 0 || x >= source.artboard().width() || y >= source.artboard().height()) continue;

			//positions outside a lasso's shape were not pasted, so the pixels they were copied from stay as they are
			if(!pastesAt(cellX , cellY)) continue;

			LayerPixel pixel = layer.get(x , y);
			if(pixel == null || !primary.isOccupied(cellX , cellY) || !layer.canWrite(x , y)) continue;
			if(pixel.unsignedLookupX() == cellX && pixel.unsignedLookupY() == cellY) continue;
			if(primary.get(pixel).compareTo(primary.get(cellX , cellY)) != 0) continue;

			before[count] = pixel;
			after[count++] = new LayerPixel(x , y , new IndexPixel(cellX , cellY));
			remapLeftX = Math.min(remapLeftX , x);
			remapBottomY = Math.min(remapBottomY , y);
			remapRightX = Math.max(remapRightX , x + 1);
			remapTopY = Math.max(remapTopY , y + 1);

		}

		previous = new LayerPixel[count];
		remapped = new LayerPixel[count];
		System.arraycopy(before , 0 , previous , 0 , count);
		System.arraycopy(after , 0 , remapped , 0 , count);

	}

	private void refreshSource() {

		source.artboard().refreshImage(remapLeftX , remapBottomY , remapRightX - remapLeftX , remapTopY - remapBottomY);

	}

	/**
	 * Returns how many source pixels this event points at palette cells, which is 0 before it is first done.
	 *
	 * @return Number of remapped pixels.
	 */
	public int numberRemapped() {

		return remapped == null ? 0 : remapped.length;

	}

}
