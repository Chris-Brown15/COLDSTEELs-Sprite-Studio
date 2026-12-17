package cs.csss.editor;

/**
 * What a {@link TransformMapBuilder} is asked to make: how a region is scaled and then rotated about a pivot.
 * <p>
 * 	All positions are in pixels of the region, with {@code (0 , 0)} at its bottom left corner and y increasing upward, so pixel
 * 	{@code (column , row)} spans {@code column} to {@code column + 1} and {@code row} to {@code row + 1}.
 * </p>
 *
 * @param sourceWidth width of the region
 * @param sourceHeight height of the region
 * @param scaleSteps pixels to add to the longer side of the unrotated region, negative to remove; scaling is about the center of the
 * 					 region. Builders limit this, and {@link TransformMap#scaleSteps()} gives the number they reached.
 * @param angleDegrees clockwise rotation about the pivot in whole degrees, any integer
 * @param maxSide largest allowed length of the longer side of the scaled region, unless the region was already longer
 * @param pivotX x of the point the region is rotated about, which can be outside the region
 * @param pivotY y of the point the region is rotated about, which can be outside the region
 */
public record TransformRequest(
	int sourceWidth ,
	int sourceHeight ,
	int scaleSteps ,
	int angleDegrees ,
	int maxSide ,
	double pivotX ,
	double pivotY
) {

	/**
	 * Makes a request that rotates about the center of the region.
	 *
	 * @param sourceWidth width of the region
	 * @param sourceHeight height of the region
	 * @param scaleSteps pixels to add to the longer side, negative to remove
	 * @param angleDegrees clockwise rotation in whole degrees
	 * @param maxSide largest allowed length of the longer side of the scaled region
	 * @return New request with the pivot at the center.
	 */
	public static TransformRequest aboutCenter(int sourceWidth , int sourceHeight , int scaleSteps , int angleDegrees , int maxSide) {

		return new TransformRequest(sourceWidth , sourceHeight , scaleSteps , angleDegrees , maxSide , sourceWidth / 2.0 , sourceHeight / 2.0);

	}

}
