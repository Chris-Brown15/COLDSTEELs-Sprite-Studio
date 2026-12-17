package cs.csss.editor;

import java.lang.reflect.Array;

/**
 * Says where each pixel of a transformed region comes from in the original region, for moves that resample a region such as scaling and
 * rotating it. A map is made by a {@link TransformMapBuilder} for one source size and can then be {@linkplain #apply(Object[][]) applied}
 * to any number of grids of that size, such as the pixels of several layers and the mask of a selection, so they are all transformed the
 * same way and stay lined up with each other.
 * <p>
 * 	Regions are indexed {@code [row][column]} from the bottom left, and {@code null} (or {@code false}) entries are empty positions.
 * </p>
 */
public final class TransformMap {

	private final int
		sourceWidth ,
		sourceHeight ,
		destWidth ,
		destHeight ,
		offsetX ,
		offsetY ,
		scaleSteps;

	//row major over the destination; sourceRow * sourceWidth + sourceColumn, or -1 for a position with no source
	private final int[] sourceIndex;

	private final boolean identity;

	/**
	 * Creates a transform map.
	 *
	 * @param sourceWidth width of the regions this map can be applied to
	 * @param sourceHeight height of the regions this map can be applied to
	 * @param destWidth width of the regions this map makes
	 * @param destHeight height of the regions this map makes
	 * @param offsetX x of the left of the result relative to the left of the source, which is negative if the result starts further left
	 * @param offsetY y of the bottom of the result relative to the bottom of the source
	 * @param sourceIndex for each position of the result, row major, the position in the source it comes from as
	 * 					  {@code row * sourceWidth + column}, or -1 for none
	 * @param scaleSteps the scale steps this map actually reached, which may be fewer than those asked for
	 * @param identity whether the result is the same as the source
	 * @throws IllegalArgumentException if {@code sourceIndex} is not {@code destWidth * destHeight} long.
	 */
	public TransformMap(
		int sourceWidth ,
		int sourceHeight ,
		int destWidth ,
		int destHeight ,
		int offsetX ,
		int offsetY ,
		int[] sourceIndex ,
		int scaleSteps ,
		boolean identity
	) {

		if(sourceIndex.length != destWidth * destHeight) {

			throw new IllegalArgumentException("Expected " + destWidth * destHeight + " source indices but got " + sourceIndex.length + ".");

		}

		this.sourceWidth = sourceWidth;
		this.sourceHeight = sourceHeight;
		this.destWidth = destWidth;
		this.destHeight = destHeight;
		this.offsetX = offsetX;
		this.offsetY = offsetY;
		this.sourceIndex = sourceIndex;
		this.scaleSteps = scaleSteps;
		this.identity = identity;

	}

	/**
	 * Makes the transformed version of {@code source}. Positions with no source are {@code null}.
	 *
	 * @param <T> type of the entries
	 * @param source region of this map's source size
	 * @return New region of this map's result size.
	 * @throws IllegalArgumentException if {@code source} is not this map's source size.
	 */
	@SuppressWarnings("unchecked") public <T> T[][] apply(T[][] source) {

		checkSource(source.length , source.length == 0 ? 0 : source[0].length);

		T[][] result = (T[][]) Array.newInstance(source.getClass().getComponentType().getComponentType() , destHeight , destWidth);
		for(int row = 0 ; row < destHeight ; row++) for(int col = 0 ; col < destWidth ; col++) {

			int index = sourceIndex[row * destWidth + col];
			if(index >= 0) result[row][col] = source[index / sourceWidth][index % sourceWidth];

		}

		return result;

	}

	/**
	 * Makes the transformed version of {@code mask}. Positions with no source are {@code false}.
	 *
	 * @param mask mask of this map's source size
	 * @return New mask of this map's result size.
	 * @throws IllegalArgumentException if {@code mask} is not this map's source size.
	 */
	public boolean[][] apply(boolean[][] mask) {

		checkSource(mask.length , mask.length == 0 ? 0 : mask[0].length);

		boolean[][] result = new boolean[destHeight][destWidth];
		for(int row = 0 ; row < destHeight ; row++) for(int col = 0 ; col < destWidth ; col++) {

			int index = sourceIndex[row * destWidth + col];
			if(index >= 0) result[row][col] = mask[index / sourceWidth][index % sourceWidth];

		}

		return result;

	}

	private void checkSource(int height , int width) {

		if(width != sourceWidth || height != sourceHeight) {

			throw new IllegalArgumentException(width + " x " + height + " is not the expected " + sourceWidth + " x " + sourceHeight + ".");

		}

	}

	/**
	 * Returns the width of the regions this map makes.
	 *
	 * @return Width of the result.
	 */
	public int destWidth() {

		return destWidth;

	}

	/**
	 * Returns the height of the regions this map makes.
	 *
	 * @return Height of the result.
	 */
	public int destHeight() {

		return destHeight;

	}

	/**
	 * Returns where the left of the result is relative to the left of the source.
	 *
	 * @return x of the result's left edge, in pixels from the source's left edge.
	 */
	public int offsetX() {

		return offsetX;

	}

	/**
	 * Returns where the bottom of the result is relative to the bottom of the source.
	 *
	 * @return y of the result's bottom edge, in pixels from the source's bottom edge.
	 */
	public int offsetY() {

		return offsetY;

	}

	/**
	 * Returns the scale steps this map actually reached. Builders limit how far a region can be scaled, so this can be fewer than were asked
	 * for. Keeping it lets further steps respond right away instead of first winding back past the limit.
	 *
	 * @return Scale steps of this map, in pixels added to the longer side.
	 */
	public int scaleSteps() {

		return scaleSteps;

	}

	/**
	 * Returns whether applying this map gives back the source unchanged, so there is nothing to place.
	 *
	 * @return {@code true} if the result is the same as the source.
	 */
	public boolean identity() {

		return identity;

	}

}
