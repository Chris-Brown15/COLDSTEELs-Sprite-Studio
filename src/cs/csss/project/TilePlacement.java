package cs.csss.project;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.LiveObject;
import cs.csss.editor.LivePixels;
import cs.csss.engine.LookupPixel;

/**
 * A tile drawn into a layer of an artboard: a cell of a level map (see {@link LevelMap}), drawing a loaded tile's art. It draws into its
 * layer's pixels like a shape or line does (see {@link LiveObject}), so compositing, exporting and thumbnails need to know nothing about
 * tiles, and it is withdrawn around saves like other objects.
 *
 * <p>
 * 	Empty pixels of the tile draw nothing, so what is under them stays.
 * </p>
 */
public final class TilePlacement extends LiveObject {

	private final TilePixels source;
	private final Artboard target;
	private final Layer layer;
	private final int leftX , bottomY;

	/**
	 * Creates a placement, which does nothing until it is added to its project.
	 *
	 * @param source the art to draw
	 * @param target the artboard to draw it in, which isn't a shallow copy
	 * @param layer the layer of {@code target} to draw into
	 * @param leftX left x index in {@code target}
	 * @param bottomY bottom y index in {@code target}
	 */
	public TilePlacement(TilePixels source , Artboard target , Layer layer , int leftX , int bottomY) {

		this.source = source;
		this.target = target;
		this.layer = layer;
		this.leftX = leftX;
		this.bottomY = bottomY;

	}

	@RenderThreadOnly @Override protected void draw(LivePixels pixels , Layer layer) {

		for(int y = 0 , height = source.height() ; y < height ; y++) for(int x = 0 , width = source.width() ; x < width ; x++) {

			LookupPixel lookup = source.lookupOrNull(x , y);
			if(lookup != null) pixels.write(leftX + x , bottomY + y , lookup);

		}

	}

	/**
	 * Returns whether this placement's box contains a pixel.
	 *
	 * @param x x index in the target
	 * @param y y index in the target
	 * @return Whether the pixel is in this placement's box.
	 */
	public boolean contains(int x , int y) {

		return x >= leftX && y >= bottomY && x < leftX + source.width() && y < bottomY + source.height();

	}

	/**
	 * Returns whether this placement's box overlaps another's.
	 */
	boolean overlaps(TilePlacement other) {

		return
			leftX < other.leftX + other.source.width() &&
			other.leftX < leftX + source.width() &&
			bottomY < other.bottomY + other.source.height() &&
			other.bottomY < bottomY + source.height();

	}

	/**
	 * Returns the art this placement draws.
	 *
	 * @return The source.
	 */
	public TilePixels source() {

		return source;

	}

	/**
	 * Returns the artboard this placement is in.
	 *
	 * @return The target artboard.
	 */
	public Artboard target() {

		return target;

	}

	/**
	 * Returns the layer this placement draws into.
	 *
	 * @return The layer.
	 */
	public Layer layer() {

		return layer;

	}

	/**
	 * Returns the left x index of this placement in its target.
	 *
	 * @return Left x index.
	 */
	public int leftX() {

		return leftX;

	}

	/**
	 * Returns the bottom y index of this placement in its target.
	 *
	 * @return Bottom y index.
	 */
	public int bottomY() {

		return bottomY;

	}

}
