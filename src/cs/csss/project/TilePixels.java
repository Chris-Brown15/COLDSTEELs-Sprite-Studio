package cs.csss.project;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;

/**
 * The art a {@link TilePlacement} draws: a grid of lookups into the project's palette, with {@code null} for empty pixels. Coordinates
 * are from the bottom left, like an artboard's.
 */
public interface TilePixels {

	/** @return the art's width in pixels */
	int width();

	/** @return the art's height in pixels */
	int height();

	/**
	 * @param x a column, from the left
	 * @param y a row, from the bottom
	 * @return the lookup there, or {@code null} for an empty pixel
	 */
	@RenderThreadOnly LookupPixel lookupOrNull(int x , int y);

	/**
	 * The visible art of an artboard, as placements of artboards drew it before tile sets were loaded from files. Only old projects use it,
	 * to turn their placements into paint.
	 *
	 * @param artboard the artboard, which isn't a shallow copy
	 */
	record OfArtboard(Artboard artboard) implements TilePixels {

		@Override public int width() {

			return artboard.width();

		}

		@Override public int height() {

			return artboard.height();

		}

		@Override public LookupPixel lookupOrNull(int x , int y) {

			return artboard.visualCompositeOrNull(x , y);

		}

	}

}
