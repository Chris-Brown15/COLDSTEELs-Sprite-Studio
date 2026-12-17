package cs.csss.editor;

import sc.core.SCShutDown;

/**
 * Builds maps that rotate a region by any angle about any pivot with the RotSprite method, and scale it at the same time.
 * <p>
 * 	RotSprite keeps pixel art crisp by sampling a much larger version of it. The region is enlarged eight times with
 * 	{@link Scale2x}, which smooths diagonals without making new colors, and each pixel of the result takes whatever the enlarged region
 * 	holds at the middle of that pixel once the rotation is undone. Because the enlarged region is made of indices of the original pixels,
 * 	the map only ever points at pixels that were there, and a map applied to several layers keeps them lined up.
 * </p>
 * <p>
 * 	Angles that are multiples of 90 degrees are left to the {@link ExactMapBuilder}, which moves the pixels without smoothing them, and so
 * 	does a scale without rotation.
 * </p>
 * <p>
 * 	The enlarged region is made by {@link #prepare(int, int, int[])}, kept until {@link #release()}, and costs 64 indices per pixel of the
 * 	region. Larger regions are enlarged less so that this stays under a limit, down to not at all.
 * </p>
 */
public final class RotSpriteMapBuilder implements TransformMapBuilder , SCShutDown {

	//the most indices the enlarged region may hold, about 16 MB
	private static final long MAX_ENLARGED_POSITIONS = 4_000_000L;

	private static final int MAX_PASSES = 3;

	//a corner exactly on a pixel boundary shouldn't add a row or column
	private static final double EPSILON = 1e-7;

	private final ExactMapBuilder exact = new ExactMapBuilder();

	private int preparedWidth , preparedHeight;
	private int passes;
	private int[] enlarged;
	private boolean freed;

	@Override public void prepare(int width , int height , int[] signature) {

		release();

		passes = MAX_PASSES;
		while(passes > 0 && (long)width * height << 2 * passes > MAX_ENLARGED_POSITIONS) passes--;

		preparedWidth = width;
		preparedHeight = height;
		enlarged = passes == 0 ? null : Scale2x.expand(signature , width , height , passes);

	}

	@Override public void release() {

		enlarged = null;
		passes = 0;
		preparedWidth = preparedHeight = 0;

	}

	/**
	 * Returns how many times the prepared region was doubled in size, which is fewer than three for large regions.
	 *
	 * @return Number of times the region was doubled, 0 if there is no prepared region or it was too large.
	 */
	public int passes() {

		return enlarged == null ? 0 : passes;

	}

	@Override public TransformMap build(TransformRequest request) {

		if(request.angleDegrees() % 90 == 0) return exact.build(request);

		int width = request.sourceWidth() , height = request.sourceHeight();

		int longer = Math.max(width , height);
		int scaledLonger = Math.max(1 , Math.min(longer + request.scaleSteps() , Math.max(request.maxSide() , longer)));
		double scale = scaledLonger / (double)longer;

		double angle = Math.toRadians(request.angleDegrees());
		double cos = Math.cos(angle) , sin = Math.sin(angle);
		double pivotX = request.pivotX() , pivotY = request.pivotY();
		double centerX = width / 2.0 , centerY = height / 2.0;

		//the box around the scaled region's corners once they are turned clockwise about the pivot
		double minX = Double.MAX_VALUE , minY = Double.MAX_VALUE , maxX = -Double.MAX_VALUE , maxY = -Double.MAX_VALUE;
		for(int corner = 0 ; corner < 4 ; corner++) {

			double cornerX = centerX + scale * ((corner == 1 || corner == 2 ? width : 0) - centerX);
			double cornerY = centerY + scale * ((corner >= 2 ? height : 0) - centerY);
			double fromPivotX = cornerX - pivotX , fromPivotY = cornerY - pivotY;
			double turnedX = pivotX + fromPivotX * cos + fromPivotY * sin;
			double turnedY = pivotY - fromPivotX * sin + fromPivotY * cos;

			minX = Math.min(minX , turnedX);
			maxX = Math.max(maxX , turnedX);
			minY = Math.min(minY , turnedY);
			maxY = Math.max(maxY , turnedY);

		}

		int offsetX = (int)Math.floor(minX + EPSILON) , offsetY = (int)Math.floor(minY + EPSILON);
		int destWidth = Math.max(1 , (int)Math.ceil(maxX - EPSILON) - offsetX);
		int destHeight = Math.max(1 , (int)Math.ceil(maxY - EPSILON) - offsetY);

		boolean usable = enlarged != null && preparedWidth == width && preparedHeight == height;
		int factor = usable ? 1 << passes : 1;
		int enlargedWidth = width * factor;

		int[] sourceIndex = new int[destWidth * destHeight];
		for(int row = 0 ; row < destHeight ; row++) for(int col = 0 ; col < destWidth ; col++) {

			//undo the rotation about the pivot, then the scale about the center, to find the point of the region under this pixel's center
			double fromPivotX = offsetX + col + 0.5 - pivotX , fromPivotY = offsetY + row + 0.5 - pivotY;
			double unturnedX = pivotX + fromPivotX * cos - fromPivotY * sin;
			double unturnedY = pivotY + fromPivotX * sin + fromPivotY * cos;
			double sourceX = centerX + (unturnedX - centerX) / scale;
			double sourceY = centerY + (unturnedY - centerY) / scale;

			if(sourceX < 0 || sourceY < 0 || sourceX >= width || sourceY >= height) {

				sourceIndex[row * destWidth + col] = -1;
				continue;

			}

			int enlargedCol = Math.min((int)(sourceX * factor) , enlargedWidth - 1);
			int enlargedRow = Math.min((int)(sourceY * factor) , height * factor - 1);
			sourceIndex[row * destWidth + col] = usable ?
				enlarged[enlargedRow * enlargedWidth + enlargedCol] :
				(int)sourceY * width + (int)sourceX;

		}

		return new TransformMap(width , height , destWidth , destHeight , offsetX , offsetY , sourceIndex , scaledLonger - longer , false);

	}

	@Override public void shutDown() {

		release();
		freed = true;

	}

	@Override public boolean isFreed() {

		return freed;

	}

}
