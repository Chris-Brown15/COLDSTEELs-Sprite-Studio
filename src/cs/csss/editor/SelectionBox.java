package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Rectangular selection of pixels on one artboard, used by the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush}.
 * <p>
 * 	A selection is drawn like in most image editors: pressing sets an anchor pixel and dragging stretches the rectangle from the anchor to
 * 	the pixel under the cursor, in any direction. Both corners are inclusive, so the rectangle always covers whole pixels. The selection
 * 	is kept in the artboard's pixel coordinates and is always clamped to the bounds of the artboard it was started on.
 * </p>
 */
public class SelectionBox implements PixelSelection {

	private Artboard artboard;

	private int
		anchorX ,
		anchorY ,
		leftX ,
		bottomY ,
		width ,
		height;

	//set once the cursor leaves the anchor pixel, so a click with no drag can be told apart from a drag
	private boolean dragged;

	/**
	 * Starts a new selection on {@code artboard} anchored at the given pixel, which is clamped to the artboard. The selection covers only
	 * the anchor pixel until {@link #dragTo(int, int) dragTo} is called.
	 *
	 * @param artboard the artboard to select on
	 * @param pixelX x index of the anchor pixel
	 * @param pixelY y index of the anchor pixel
	 */
	@Override public void begin(Artboard artboard , int pixelX , int pixelY) {

		this.artboard = artboard;
		anchorX = clamp(pixelX , artboard.width());
		anchorY = clamp(pixelY , artboard.height());
		dragged = false;
		dragTo(anchorX , anchorY);

	}

	/**
	 * Stretches the selection from its anchor to the given pixel, clamped to the artboard.
	 *
	 * @param pixelX x index of the pixel under the cursor
	 * @param pixelY y index of the pixel under the cursor
	 */
	@Override public void dragTo(int pixelX , int pixelY) {

		if(artboard == null) return;

		int x = clamp(pixelX , artboard.width());
		int y = clamp(pixelY , artboard.height());

		if(x != anchorX || y != anchorY) dragged = true;

		leftX = Math.min(anchorX , x);
		bottomY = Math.min(anchorY , y);
		width = Math.abs(x - anchorX) + 1;
		height = Math.abs(y - anchorY) + 1;

	}

	/**
	 * Sets this selection to the given region of {@code artboard}. The region is clipped to the artboard, and if nothing of it lies on
	 * the artboard, the selection is cleared.
	 *
	 * @param artboard the artboard to select on
	 * @param leftX left x index of the region, which may be off the artboard
	 * @param bottomY bottom y index of the region, which may be off the artboard
	 * @param width width of the region
	 * @param height height of the region
	 */
	@Override public void set(Artboard artboard , int leftX , int bottomY , int width , int height) {

		int clippedLeftX = Math.max(leftX , 0);
		int clippedBottomY = Math.max(bottomY , 0);
		int clippedRightX = Math.min(leftX + width , artboard.width());
		int clippedTopY = Math.min(bottomY + height , artboard.height());

		if(clippedRightX <= clippedLeftX || clippedTopY <= clippedBottomY) {

			clear();
			return;

		}

		this.artboard = artboard;
		this.leftX = anchorX = clippedLeftX;
		this.bottomY = anchorY = clippedBottomY;
		this.width = clippedRightX - clippedLeftX;
		this.height = clippedTopY - clippedBottomY;
		dragged = true;

	}

	/**
	 * Moves this selection by the given number of pixels, stopping at the edges of the artboard.
	 *
	 * @param x pixels to move along the x axis
	 * @param y pixels to move along the y axis
	 */
	@Override public void translate(int x , int y) {

		if(artboard == null) return;

		leftX = Math.max(0 , Math.min(leftX + x , artboard.width() - width));
		bottomY = Math.max(0 , Math.min(bottomY + y , artboard.height() - height));

	}

	/**
	 * Removes this selection.
	 */
	@Override public void clear() {

		artboard = null;
		dragged = false;

	}

	/**
	 * Returns whether something is selected.
	 *
	 * @return {@code true} if something is selected.
	 */
	@Override public boolean active() {

		return artboard != null;

	}

	/**
	 * Returns whether the cursor has left the anchor pixel since the selection began.
	 *
	 * @return {@code true} if this selection was dragged out, {@code false} if it was only clicked.
	 */
	@Override public boolean dragged() {

		return dragged;

	}

	/**
	 * Returns whether the given pixel of {@code artboard} is inside this selection.
	 *
	 * @param artboard an artboard
	 * @param pixelX x index of a pixel
	 * @param pixelY y index of a pixel
	 * @return {@code true} if this selection is on {@code artboard} and contains the pixel.
	 */
	@Override public boolean contains(Artboard artboard , int pixelX , int pixelY) {

		return
			this.artboard != null && this.artboard == artboard &&
			pixelX >= leftX && pixelX < leftX + width &&
			pixelY >= bottomY && pixelY < bottomY + height;

	}

	/**
	 * Renders this selection as a dashed black and white outline, which shows up over any color. Nothing is rendered if nothing is
	 * selected.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 * @param worldUnitsPerScreenPixel how many world units one screen pixel covers at the current zoom
	 */
	@Override @RenderThreadOnly public void render(SCNanoVGFrame frame , float worldUnitsPerScreenPixel) {

		if(artboard == null) return;

		float lx = artboard.leftX() + leftX;
		float by = artboard.bottomY() + bottomY;

		SelectionOutline.rectangle(frame , lx , by , lx + width , by + height , worldUnitsPerScreenPixel);

	}

	private static int clamp(int value , int size) {

		return Math.max(0 , Math.min(value , size - 1));

	}

	/**
	 * Returns the artboard this selection is on.
	 *
	 * @return Artboard of this selection, or {@code null} if nothing is selected.
	 */
	@Override public Artboard artboard() {

		return artboard;

	}

	/**
	 * Returns the left x index of this selection.
	 *
	 * @return Left x index of this selection.
	 */
	@Override public int leftX() {

		return leftX;

	}

	/**
	 * Returns the bottom y index of this selection.
	 *
	 * @return Bottom y index of this selection.
	 */
	@Override public int bottomY() {

		return bottomY;

	}

	/**
	 * Returns the width of this selection.
	 *
	 * @return Width of this selection.
	 */
	@Override public int width() {

		return width;

	}

	/**
	 * Returns the height of this selection.
	 *
	 * @return Height of this selection.
	 */
	@Override public int height() {

		return height;

	}

}
