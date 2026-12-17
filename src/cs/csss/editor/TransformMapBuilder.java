package cs.csss.editor;

/**
 * Makes {@link TransformMap}s for scaling and rotating regions. The {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush} asks
 * for a map each time the transform changes, so a way of resampling can be swapped for another without changing the brush.
 * <p>
 * 	A builder that needs to look at the pixels, such as one that smooths while rotating, is told about them once with
 * 	{@link #prepare(int, int, int[])} when a region is picked up, and lets go of what it kept with {@link #release()} when the region is
 * 	put down.
 * </p>
 */
public interface TransformMapBuilder {

	/**
	 * Tells this builder about the region that the following requests are for.
	 *
	 * @param width width of the region
	 * @param height height of the region
	 * @param signature for each position of the region, row major from the bottom left, a number that is the same for positions whose
	 * 					pixels are the same in every layer being moved, or -1 for positions with no pixel in any layer
	 */
	default void prepare(int width , int height , int[] signature) {}

	/**
	 * Lets go of anything kept by {@link #prepare(int, int, int[])}.
	 */
	default void release() {}

	/**
	 * Builds the map for a region. Maps are always built from the original region and the total steps, never from a previous result, so
	 * changing steps back and forth never degrades the region.
	 *
	 * @param request the size of the region, how far to scale and rotate it, and the pivot
	 * @return A map to apply to grids of the original size.
	 */
	TransformMap build(TransformRequest request);

}
