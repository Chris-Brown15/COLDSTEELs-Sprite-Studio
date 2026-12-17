package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;

/**
 * Writes a region of pixels into the active layer of an artboard, or into a set of its layers at once. The region may lie partly off the
 * artboard, in which case it is clipped. Empty ({@code null}) positions of the region leave the artboard's pixels beneath them untouched.
 * Locked layers are left alone, and layers that have since left the artboard are skipped.
 */
@RenderThreadOnly public class PasteRegionEvent extends CSSSEvent {

	protected final Artboard artboard;

	//null means the active layer when the event runs
	private final Layer[] layers;
	private final LookupPixel[][][] clippedContents;
	private final LayerPixel[][][] previousContents;

	private final int
		leftX ,
		bottomY ,
		width ,
		height;

	/**
	 * Creates a paste region event for the active layer.
	 *
	 * @param artboard the artboard to paste into
	 * @param leftX left x index to paste at, which may be off the artboard
	 * @param bottomY bottom y index to paste at, which may be off the artboard
	 * @param contents pixels to paste, indexed {@code [row][column]} from the bottom left; {@code null} entries are skipped
	 * @throws IllegalArgumentException if no part of the region lies on {@code artboard}.
	 */
	public PasteRegionEvent(Artboard artboard , int leftX , int bottomY , LookupPixel[][] contents) {

		this(artboard , null , leftX , bottomY , new LookupPixel[][][] {contents} , null);

	}

	/**
	 * Creates a paste region event for a set of layers.
	 *
	 * @param artboard the artboard to paste into
	 * @param layers layers of {@code artboard} to paste into, hidden ones included, or {@code null} for the active layer
	 * @param leftX left x index to paste at, which may be off the artboard
	 * @param bottomY bottom y index to paste at, which may be off the artboard
	 * @param contents pixels to paste, indexed {@code [layer][row][column]} with {@code [layer]} parallel to {@code layers}; a layer whose
	 * 				   entry is {@code null} is left alone, and {@code null} pixels are skipped. Every non-null entry has the same size.
	 * @param mask which positions of the contents to paste, indexed {@code [row][column]}, or {@code null} to paste all of them
	 * @throws IllegalArgumentException if there is no pixel grid, or no part of the region lies on {@code artboard}.
	 */
	public PasteRegionEvent(Artboard artboard , Layer[] layers , int leftX , int bottomY , LookupPixel[][][] contents , boolean[][] mask) {

		super(true , false);

		this.artboard = artboard;
		this.layers = layers == null ? null : layers.clone();

		LookupPixel[][] reference = null;
		for(LookupPixel[][] grid : contents) if(grid != null) {

			reference = grid;
			break;

		}

		if(reference == null) throw new IllegalArgumentException("There are no pixels to paste.");

		int clippedLeftX = Math.max(leftX , 0);
		int clippedBottomY = Math.max(bottomY , 0);
		int clippedRightX = Math.min(leftX + reference[0].length , artboard.width());
		int clippedTopY = Math.min(bottomY + reference.length , artboard.height());

		if(clippedRightX <= clippedLeftX || clippedTopY <= clippedBottomY) {

			throw new IllegalArgumentException("The pasted region does not overlap the artboard.");

		}

		this.leftX = clippedLeftX;
		this.bottomY = clippedBottomY;
		this.width = clippedRightX - clippedLeftX;
		this.height = clippedTopY - clippedBottomY;

		clippedContents = new LookupPixel[contents.length][][];
		previousContents = new LayerPixel[contents.length][][];
		for(int i = 0 ; i < contents.length ; i++) {

			if(contents[i] == null) continue;

			LookupPixel[][] clipped = new LookupPixel[height][width];
			for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

				int sourceRow = row + clippedBottomY - bottomY , sourceCol = col + clippedLeftX - leftX;
				if(mask == null || mask[sourceRow][sourceCol]) clipped[row][col] = contents[i][sourceRow][sourceCol];

			}

			clippedContents[i] = clipped;
			previousContents[i] = (layers == null ? artboard.activeLayer() : layers[i]).get(this.leftX , this.bottomY , width , height);

		}

	}

	/*
	 * The layer to act on for index i, or null if it has left the artboard. The active layer form has just the one.
	 */
	private Layer layerAt(int i) {

		if(layers == null) return artboard.activeLayer();
		return EventLayers.live(artboard , layers[i]) ? layers[i] : null;

	}

	/**
	 * Returns whether this event has a pixel to write at a position, which it doesn't where the contents are empty or masked out.
	 *
	 * @param x x index on the artboard, inside the region this event writes to
	 * @param y y index on the artboard, inside the region this event writes to
	 * @return {@code true} if the first grid of contents has a pixel at the position.
	 */
	protected final boolean pastesAt(int x , int y) {

		for(LookupPixel[][] grid : clippedContents) if(grid != null) return grid[y - bottomY][x - leftX] != null;
		return false;

	}

	/**
	 * Writes the contents into the layers without refreshing the artboard.
	 */
	protected final void writeContents() {

		for(int i = 0 ; i < clippedContents.length ; i++) {

			Layer layer = layerAt(i);
			if(layer == null || clippedContents[i] == null) continue;

			//a single active layer that is hidden isn't drawn to, but a set of layers includes hidden ones
			if(layers == null && layer.hiding()) continue;

			artboard.putColorsInLayer(layer , leftX , bottomY , width , height , clippedContents[i]);

		}

	}

	/**
	 * Puts back what the layers held in the region before this event, without refreshing the artboard.
	 */
	protected final void restoreContents() {

		for(int i = 0 ; i < previousContents.length ; i++) {

			Layer layer = layerAt(i);
			if(layer != null && previousContents[i] != null) {

				artboard.replaceInLayer(layer , leftX , bottomY , width , height , previousContents[i]);

			}

		}

	}

	/**
	 * Refreshes the artboard over the region this event writes to.
	 */
	protected final void refreshWritten() {

		artboard.refreshImage(leftX , bottomY , width , height);

	}

	@Override public void _do() {

		writeContents();
		refreshWritten();

	}

	@Override public void undo() {

		restoreContents();
		refreshWritten();

	}

	/**
	 * Returns the left x index of the region this event writes to, after clipping.
	 *
	 * @return Left x index of the written region.
	 */
	public int leftX() {

		return leftX;

	}

	/**
	 * Returns the bottom y index of the region this event writes to, after clipping.
	 *
	 * @return Bottom y index of the written region.
	 */
	public int bottomY() {

		return bottomY;

	}

	/**
	 * Returns the width of the region this event writes to, after clipping.
	 *
	 * @return Width of the written region.
	 */
	public int width() {

		return width;

	}

	/**
	 * Returns the height of the region this event writes to, after clipping.
	 *
	 * @return Height of the written region.
	 */
	public int height() {

		return height;

	}

}
