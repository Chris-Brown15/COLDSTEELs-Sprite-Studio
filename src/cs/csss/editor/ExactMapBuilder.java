package cs.csss.editor;

/**
 * Builds maps that rotate by quarter turns and scale with nearest neighbor sampling.
 * Both only move pixels, so nothing is lost or invented, and four turns return the original region.
 * <p>
 * 	Scale steps change the longer side of the region by a pixel each, keeping its aspect ratio. Neither side shrinks below one pixel. The
 * 	rotation is about the request's pivot, so the result is the same pixels wherever the pivot is, only placed differently: its box is
 * 	the one centered on the region, turned about the pivot and rounded down to whole pixels.
 * </p>
 */
public final class ExactMapBuilder implements TransformMapBuilder {

	/**
	 * Builds the map for a request, whose angle must be a multiple of 90 degrees.
	 *
	 * @param request the region, scale and rotation to make a map for
	 * @return The map.
	 * @throws IllegalArgumentException if the angle is not a multiple of 90 degrees.
	 */
	@Override public TransformMap build(TransformRequest request) {

		if(request.angleDegrees() % 90 != 0) throw new IllegalArgumentException(request.angleDegrees() + " is not a quarter turn.");

		int sourceWidth = request.sourceWidth() , sourceHeight = request.sourceHeight();
		int turns = Math.floorMod(Math.floorDiv(request.angleDegrees() , 90) , 4);
		boolean swapsDimensions = (turns & 1) == 1;
		int rotatedWidth = swapsDimensions ? sourceHeight : sourceWidth;
		int rotatedHeight = swapsDimensions ? sourceWidth : sourceHeight;

		int longer = Math.max(rotatedWidth , rotatedHeight);
		int scaledLonger = Math.max(1 , Math.min(longer + request.scaleSteps() , Math.max(request.maxSide() , longer)));
		double factor = scaledLonger / (double)longer;
		int scaledWidth = Math.max(1 , (int)Math.round(rotatedWidth * factor));
		int scaledHeight = Math.max(1 , (int)Math.round(rotatedHeight * factor));

		int[] sourceIndex = new int[scaledWidth * scaledHeight];
		for(int row = 0 ; row < scaledHeight ; row++) for(int col = 0 ; col < scaledWidth ; col++) {

			//sample at the center of each scaled pixel, which gives the position in the rotated region
			int rotatedRow = (int)((row + 0.5) * rotatedHeight / scaledHeight);
			int rotatedCol = (int)((col + 0.5) * rotatedWidth / scaledWidth);

			//and undo the rotation to find the position in the original, rows going up
			int sourceRow , sourceCol;
			switch(turns) {

				case 0 -> {

					sourceRow = rotatedRow;
					sourceCol = rotatedCol;

				}

				case 1 -> {

					sourceRow = rotatedCol;
					sourceCol = sourceWidth - 1 - rotatedRow;

				}

				case 2 -> {

					sourceRow = sourceHeight - 1 - rotatedRow;
					sourceCol = sourceWidth - 1 - rotatedCol;

				}

				default -> {

					sourceRow = sourceHeight - 1 - rotatedCol;
					sourceCol = rotatedRow;

				}

			}

			sourceIndex[row * scaledWidth + col] = sourceRow * sourceWidth + sourceCol;

		}

		//the result's box is centered on the region, then turned about the pivot with the region
		double centerX = sourceWidth / 2.0 , centerY = sourceHeight / 2.0;
		double fromPivotX = centerX - request.pivotX() , fromPivotY = centerY - request.pivotY();
		double turnedX , turnedY;
		switch(turns) {

			case 0 -> {

				turnedX = fromPivotX;
				turnedY = fromPivotY;

			}

			case 1 -> {

				turnedX = fromPivotY;
				turnedY = -fromPivotX;

			}

			case 2 -> {

				turnedX = -fromPivotX;
				turnedY = -fromPivotY;

			}

			default -> {

				turnedX = -fromPivotY;
				turnedY = fromPivotX;

			}

		}

		int offsetX = (int)Math.floor(request.pivotX() + turnedX - scaledWidth / 2.0);
		int offsetY = (int)Math.floor(request.pivotY() + turnedY - scaledHeight / 2.0);

		boolean identity = turns == 0 && scaledWidth == sourceWidth && scaledHeight == sourceHeight;

		return new TransformMap(
			sourceWidth ,
			sourceHeight ,
			scaledWidth ,
			scaledHeight ,
			offsetX ,
			offsetY ,
			sourceIndex ,
			Math.max(scaledWidth , scaledHeight) - longer ,
			identity
		);

	}

}
