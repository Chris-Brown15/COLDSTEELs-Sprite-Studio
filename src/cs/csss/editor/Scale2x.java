package cs.csss.editor;

/**
 * The Scale2x (EPX) pixel art enlargement, done on the indices of pixels rather than on colors. Each pixel becomes four, each either the
 * pixel itself or one of its four direct neighbors, chosen so that diagonal lines and corners come out smoother. Nothing is blended, so
 * the result only holds pixels that were already there. This is the first step of RotSprite.
 * <p>
 * 	Whether two pixels are the same is decided by a signature given for every pixel, so pixels can be compared across several layers at
 * 	once and all of them are smoothed the same way.
 * </p>
 */
public final class Scale2x {

	private Scale2x() {}

	/**
	 * Enlarges a region by two for each pass.
	 *
	 * @param signature for each position of the region, row major from the bottom left, a number that is the same for pixels that look the
	 * 					same; -1 is just another value, so empty positions are treated like any other pixel
	 * @param width width of the region
	 * @param height height of the region
	 * @param passes how many times to double the size, 0 or more
	 * @return Row major from the bottom left, the position in the original region that each position of the enlarged region comes from,
	 * 		   as {@code row * width + column}. It is {@code width * 2^passes} wide.
	 */
	public static int[] expand(int[] signature , int width , int height , int passes) {

		int[] grid = new int[width * height];
		for(int i = 0 ; i < grid.length ; i++) grid[i] = i;

		int gridWidth = width , gridHeight = height;
		for(int pass = 0 ; pass < passes ; pass++) {

			int nextWidth = gridWidth * 2;
			int[] next = new int[nextWidth * gridHeight * 2];

			for(int row = 0 ; row < gridHeight ; row++) for(int col = 0 ; col < gridWidth ; col++) {

				int middle = grid[row * gridWidth + col];
				//a neighbor past the edge is taken to be the pixel itself
				int up = row + 1 < gridHeight ? grid[(row + 1) * gridWidth + col] : middle;
				int down = row > 0 ? grid[(row - 1) * gridWidth + col] : middle;
				int left = col > 0 ? grid[row * gridWidth + col - 1] : middle;
				int right = col + 1 < gridWidth ? grid[row * gridWidth + col + 1] : middle;

				int upSignature = signature[up] , downSignature = signature[down];
				int leftSignature = signature[left] , rightSignature = signature[right];

				int topLeft = leftSignature == upSignature && leftSignature != downSignature && upSignature != rightSignature ? up : middle;
				int topRight = upSignature == rightSignature && upSignature != leftSignature && rightSignature != downSignature ? right : middle;
				int bottomLeft = downSignature == leftSignature && downSignature != rightSignature && leftSignature != upSignature ? left : middle;
				int bottomRight = rightSignature == downSignature && rightSignature != upSignature && downSignature != leftSignature ? down : middle;

				int bottom = row * 2 * nextWidth + col * 2 , top = bottom + nextWidth;
				next[bottom] = bottomLeft;
				next[bottom + 1] = bottomRight;
				next[top] = topLeft;
				next[top + 1] = topRight;

			}

			grid = next;
			gridWidth = nextWidth;
			gridHeight *= 2;

		}

		return grid;

	}

}
