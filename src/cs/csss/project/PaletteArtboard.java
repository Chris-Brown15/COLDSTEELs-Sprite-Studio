package cs.csss.project;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;

/**
 * The artboard the palette editor draws on, one per palette of a {@link PaletteSet}. Pixel {@code (x , y)} of this artboard is cell
 * {@code (x , y)} of its palette, and an empty pixel is a free cell.
 *
 * <p>
 * 	It is an ordinary artboard with one visual layer, whose pixels refer to a private scratch palette in the usual way, so every brush,
 * 	selection and undo works on it unchanged. Every edit of an artboard ends in {@link #refreshImage(int, int, int, int)}, which this class
 * 	overrides to copy the colors of the refreshed pixels into the real palette's cells. Changes made to the real palette elsewhere, such
 * 	as colors appended by drawing, are mirrored back with {@link #mirror(int, int, ColorPixel)}.
 * </p>
 * <p>
 * 	The two checkered background cells can't be drawn on, and while a subregion is {@link PaletteSet#solo() soloed} nothing outside it
 * 	can be. These artboards aren't in their project's list of artboards, so they are never saved, exported or listed as artboards.
 * </p>
 */
public class PaletteArtboard extends Artboard {

	private static final VisualLayerPrototype PROTOTYPE = new VisualLayerPrototype("Palette");

	private final PaletteSet set;
	private final ArtboardPalette target , scratch;
	private final VisualLayer layer;
	//set while changes are copied from the real palette, so they aren't copied back
	private boolean mirroring = false;

	/**
	 * Creates the artboard for editing {@code target}, filled with its occupied cells.
	 *
	 * @param set the set {@code target} belongs to
	 * @param target an initialized palette
	 */
	@RenderThreadOnly PaletteArtboard(PaletteSet set , ArtboardPalette target) {

		super("Palette" , target.width() , target.height());
		this.set = set;
		this.target = target;
		scratch = new ArtboardPalette(target.channelsPerPixel());
		scratch.initialize();
		layer = new VisualLayer(this , scratch , PROTOTYPE);
		addVisualLayer(layer);
		layer.writeFilter(this::canWrite);
		rebuild();

	}

	/**
	 * Replaces this artboard's pixels with the occupied cells of its palette. Used after the palette's cells are changed in bulk, such as
	 * by loading.
	 */
	@RenderThreadOnly public void rebuild() {

		int width = target.width() , height = target.height();
		for(int y = 0 ; y < height ; y++) for(int x = 0 ; x < width ; x++) {

			if(y == 0 && x < 2) continue;
			if(target.isOccupied(x , y)) layer.layerDataStore.put(new LayerPixel(x , y , scratch.putOrGetColors(target.get(x , y))));
			else if(layer.layerDataStore.modifiesAtIndex(x , y)) layer.layerDataStore.remove(x , y);

		}

		mirroring = true;
		try {

			super.refreshImage(0 , 0 , width , height);

		} finally {

			mirroring = false;

		}

	}

	private boolean canWrite(int x , int y) {

		if(y == 0 && x < 2) return false;
		Subregion solo = set.solo();
		return solo == null || solo.contains(x , y);

	}

	/**
	 * Shows {@code color} at cell {@code (x , y)} of this artboard, or empties it if {@code color} is {@code null}, without changing the
	 * real palette. Called after the real palette changed there.
	 *
	 * @param x x index of a cell
	 * @param y y index of a cell
	 * @param color {@code @Nullable} new color of the cell
	 */
	@RenderThreadOnly void mirror(int x , int y , ColorPixel color) {

		if(color != null) layer.layerDataStore.put(new LayerPixel(x , y , scratch.putOrGetColors(color)));
		else if(layer.layerDataStore.modifiesAtIndex(x , y)) layer.layerDataStore.remove(x , y);

		mirroring = true;
		try {

			refreshImage(x , y , 1 , 1);

		} finally {

			mirroring = false;

		}

	}

	@RenderThreadOnly @Override public void refreshImage(int leftX , int bottomY , int width , int height) {

		super.refreshImage(leftX , bottomY , width , height);
		if(mirroring) return;

		int rightX = Math.min(leftX + width , width());
		int topY = Math.min(bottomY + height , height());
		leftX = Math.max(leftX , 0);
		bottomY = Math.max(bottomY , 0);
		if(rightX <= leftX || topY <= bottomY) return;

		for(int y = bottomY ; y < topY ; y++) for(int x = leftX ; x < rightX ; x++) {

			if(y == 0 && x < 2) continue;
			LayerPixel pixel = layer.layerDataStore.get(x , y);
			if(pixel != null) target.putCell(x , y , scratch.get(pixel));
			else target.clearCell(x , y);

		}

		target.uploadRegion(leftX , bottomY , rightX - leftX , topY - bottomY);
		set.edited();

	}

	/**
	 * Returns the palette this artboard edits.
	 *
	 * @return The palette this artboard edits.
	 */
	public ArtboardPalette target() {

		return target;

	}

	/**
	 * Returns the set the palette this artboard edits belongs to.
	 *
	 * @return The palette set.
	 */
	public PaletteSet paletteSet() {

		return set;

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(isFreed()) return;
		super.shutDown();
		scratch.shutDown();

	}

}
