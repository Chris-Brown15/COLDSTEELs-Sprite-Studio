package cs.csss.editor;

/**
 * Helpers for masks, which say which positions of a region are selected, indexed {@code [row][column]} from the bottom left.
 */
public final class RegionMasks {

	private RegionMasks() {}

	/**
	 * Returns the part of a mask that is left when the region it covers is placed partly off an artboard and clipped.
	 *
	 * @param mask {@code @Nullable} mask of the whole region
	 * @param placeLeftX left x index the whole region was placed at, which may be off the artboard
	 * @param placeBottomY bottom y index the whole region was placed at, which may be off the artboard
	 * @param clippedLeftX left x index of the part that is on the artboard
	 * @param clippedBottomY bottom y index of the part that is on the artboard
	 * @param width width of the part that is on the artboard
	 * @param height height of the part that is on the artboard
	 * @return New mask of the clipped part, or {@code null} if {@code mask} is {@code null}.
	 */
	public static boolean[][] clip(
		boolean[][] mask ,
		int placeLeftX ,
		int placeBottomY ,
		int clippedLeftX ,
		int clippedBottomY ,
		int width ,
		int height
	) {

		if(mask == null) return null;

		boolean[][] clipped = new boolean[height][width];
		for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

			clipped[row][col] = mask[row + clippedBottomY - placeBottomY][col + clippedLeftX - placeLeftX];

		}

		return clipped;

	}

}
