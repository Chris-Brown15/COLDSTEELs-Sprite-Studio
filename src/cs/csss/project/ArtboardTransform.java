package cs.csss.project;

/**
 * A reflection or quarter turn rotation of a whole artboard, applied by {@link Artboard#transform(ArtboardTransform)}. Rotations are
 * counterclockwise.
 */
public enum ArtboardTransform {

	/**
	 * Mirrors the artboard left to right, negating x.
	 */
	REFLECT_X ,
	/**
	 * Mirrors the artboard top to bottom, negating y.
	 */
	REFLECT_Y ,
	/**
	 * Rotates the artboard a quarter turn counterclockwise. Only square artboards can be rotated this way.
	 */
	ROTATE_90 ,
	/**
	 * Rotates the artboard a half turn.
	 */
	ROTATE_180 ,
	/**
	 * Rotates the artboard three quarter turns counterclockwise, which is one quarter turn clockwise. Only square artboards can be rotated
	 * this way.
	 */
	ROTATE_270;

	/**
	 * Returns the transform that undoes this one.
	 *
	 * @return Inverse of this transform.
	 */
	public ArtboardTransform inverse() {

		return switch(this) {

			case ROTATE_90 -> ROTATE_270;
			case ROTATE_270 -> ROTATE_90;
			default -> this;

		};

	}

	/**
	 * Returns whether this transform swaps the x and y axes, which only keeps every pixel of a square artboard.
	 *
	 * @return {@code true} if this transform is a quarter turn.
	 */
	public boolean swapsAxes() {

		return this == ROTATE_90 || this == ROTATE_270;

	}

	/**
	 * Returns the x component of a vector from the middle of the artboard once transformed.
	 *
	 * @param x x component of the vector
	 * @param y y component of the vector
	 * @return Transformed x component.
	 */
	float x(float x , float y) {

		return switch(this) {

			case REFLECT_X , ROTATE_180 -> -x;
			case REFLECT_Y -> x;
			case ROTATE_90 -> -y;
			case ROTATE_270 -> y;

		};

	}

	/**
	 * Returns the y component of a vector from the middle of the artboard once transformed.
	 *
	 * @param x x component of the vector
	 * @param y y component of the vector
	 * @return Transformed y component.
	 */
	float y(float x , float y) {

		return switch(this) {

			case REFLECT_X -> y;
			case REFLECT_Y , ROTATE_180 -> -y;
			case ROTATE_90 -> x;
			case ROTATE_270 -> -x;

		};

	}

}
