package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * A selection of pixels on one artboard, as used by the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush}. A selection is
 * made by {@link #begin(Artboard, int, int) beginning} it at a pixel, {@link #dragTo(int, int) dragging} it, and then {@link #end() ending}
 * it. It is kept in the artboard's pixel coordinates and always has a rectangular {@linkplain #leftX() bounds}. Selections that aren't a
 * full rectangle also have a {@linkplain #mask() mask} saying which pixels of the bounds are selected.
 */
public interface PixelSelection {

	/**
	 * Starts a new selection on {@code artboard} at the given pixel, which is clamped to the artboard.
	 *
	 * @param artboard the artboard to select on
	 * @param pixelX x index of the first pixel
	 * @param pixelY y index of the first pixel
	 */
	void begin(Artboard artboard , int pixelX , int pixelY);

	/**
	 * Extends the selection being made to the given pixel, clamped to the artboard.
	 *
	 * @param pixelX x index of the pixel under the cursor
	 * @param pixelY y index of the pixel under the cursor
	 */
	void dragTo(int pixelX , int pixelY);

	/**
	 * Finishes the selection being made. Selections that only know their shape once the drag is over, such as a lasso, settle it here. The
	 * default does nothing.
	 */
	default void end() {}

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
	void set(Artboard artboard , int leftX , int bottomY , int width , int height);

	/**
	 * Moves this selection by the given number of pixels, stopping at the edges of the artboard.
	 *
	 * @param x pixels to move along the x axis
	 * @param y pixels to move along the y axis
	 */
	void translate(int x , int y);

	/**
	 * Removes this selection.
	 */
	void clear();

	/**
	 * Returns whether something is selected.
	 *
	 * @return {@code true} if something is selected.
	 */
	boolean active();

	/**
	 * Returns whether the cursor has left the pixel the selection began at since it began.
	 *
	 * @return {@code true} if this selection was dragged out, {@code false} if it was only clicked.
	 */
	boolean dragged();

	/**
	 * Returns whether the given pixel of {@code artboard} is selected.
	 *
	 * @param artboard an artboard
	 * @param pixelX x index of a pixel
	 * @param pixelY y index of a pixel
	 * @return {@code true} if this selection is on {@code artboard} and contains the pixel.
	 */
	boolean contains(Artboard artboard , int pixelX , int pixelY);

	/**
	 * Returns which pixels of this selection's bounds are selected.
	 *
	 * @return {@code @Nullable} grid indexed {@code [row][column]} from the bounds' bottom left, {@code true} where selected, or
	 * 		   {@code null} if every pixel of the bounds is selected. The default is {@code null}.
	 */
	default boolean[][] mask() {

		return null;

	}

	/**
	 * Renders this selection as an outline that shows up over any color. Nothing is rendered if nothing is selected.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 * @param worldUnitsPerScreenPixel how many world units one screen pixel covers at the current zoom
	 */
	@RenderThreadOnly void render(SCNanoVGFrame frame , float worldUnitsPerScreenPixel);

	/**
	 * Returns the artboard this selection is on.
	 *
	 * @return Artboard of this selection, or {@code null} if nothing is selected.
	 */
	Artboard artboard();

	/**
	 * Returns the left x index of this selection's bounds.
	 *
	 * @return Left x index of this selection.
	 */
	int leftX();

	/**
	 * Returns the bottom y index of this selection's bounds.
	 *
	 * @return Bottom y index of this selection.
	 */
	int bottomY();

	/**
	 * Returns the width of this selection's bounds.
	 *
	 * @return Width of this selection.
	 */
	int width();

	/**
	 * Returns the height of this selection's bounds.
	 *
	 * @return Height of this selection.
	 */
	int height();

}
