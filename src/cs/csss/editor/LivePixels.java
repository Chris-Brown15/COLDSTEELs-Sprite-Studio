package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;

/**
 * The pixels a {@link LiveObject} has drawn into a layer, each with the pixel it covered, so the object can be taken back out of the layer.
 *
 * <p>
 * 	Every pixel drawn is a {@link DrawnPixel}, which knows the object and the draw it came from. A pixel is only given back to what it
 * 	covered while the layer still holds that same pixel object, so anything painted over an object is kept when the object moves. Objects
 * 	can overlap: a pixel covered by other objects is found by following what each of them covered, and is cut out of that chain, so objects
 * 	can be withdrawn in any order. Undoing a brush stroke puts the same pixel objects back, so an object owns its pixels again afterward.
 * </p>
 *
 * <p>
 * 	The records are parallel arrays that grow as needed and are reused between draws. Everything here runs on the render thread.
 * </p>
 */
public final class LivePixels {

	/**
	 * A pixel drawn by an object.
	 */
	private static final class DrawnPixel extends LayerPixel {

		final LivePixels owner;
		//the draw it was made in, so a draw records each position once
		final int draw;
		//its index in its owner's records, kept up to date as records are removed
		int index;

		DrawnPixel(int x , int y , LookupPixel lookup , LivePixels owner , int draw , int index) {

			super(x , y , lookup);
			this.owner = owner;
			this.draw = draw;
			this.index = index;

		}

	}

	private int count = 0;
	private int[] xs = new int[32] , ys = new int[32];
	private LayerPixel[] under = new LayerPixel[32];
	private DrawnPixel[] drawn = new DrawnPixel[32];

	private int draw = 0;
	private Artboard artboard;
	private Layer layer;
	private boolean detached = false;

	//bounds of the records, inclusive; empty while maxX < minX
	private int minX , minY , maxX = -1 , maxY = -1;
	//bounds of what changed since begin
	private int dirtyMinX , dirtyMinY , dirtyMaxX , dirtyMaxY;

	/**
	 * Starts a draw into {@code layer} of {@code artboard}. Pixels are added with {@link #write}, and {@link #end} shows them.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer to draw into
	 */
	@RenderThreadOnly void begin(Artboard artboard , Layer layer) {

		this.artboard = artboard;
		this.layer = layer;
		draw++;
		resetDirty();

	}

	/**
	 * Draws {@code lookup} at a pixel, recording what it covers. Pixels outside the artboard and pixels already drawn in this draw are
	 * skipped.
	 *
	 * @param x x index of the pixel
	 * @param y y index of the pixel
	 * @param lookup the palette position to draw
	 */
	@RenderThreadOnly public void write(int x , int y , LookupPixel lookup) {

		if(x < 0 || y < 0 || x >= artboard.width() || y >= artboard.height()) return;

		LayerPixel current = layer.get(x , y);
		if(current instanceof DrawnPixel asDrawn && asDrawn.owner == this && asDrawn.draw == draw) return;

		grow();
		DrawnPixel pixel = new DrawnPixel(x , y , lookup , this , draw , count);
		xs[count] = x;
		ys[count] = y;
		under[count] = current;
		drawn[count] = pixel;
		count++;

		layer.putForObject(pixel);
		include(x , y);
		dirty(x , y);

	}

	/**
	 * Shows what was drawn since {@link #begin}.
	 */
	@RenderThreadOnly void end() {

		refreshDirty();
		artboard = null;
		layer = null;

	}

	/**
	 * Takes the drawn pixels out of {@code layer}, giving back what each covered. Records of pixels that were painted over or erased are
	 * dropped; the rest are kept for {@link #reapply}.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer the pixels were drawn into
	 */
	@RenderThreadOnly void withdraw(Artboard artboard , Layer layer) {

		this.artboard = artboard;
		resetDirty();

		int kept = 0;
		for(int i = 0 ; i < count ; i++) {

			int x = xs[i] , y = ys[i];
			DrawnPixel mine = drawn[i];
			LayerPixel current = layer.get(x , y);

			boolean keep;
			if(current == mine) {

				if(under[i] == null) layer.removeForObject(x , y);
				else layer.putForObject(under[i]);
				dirty(x , y);
				keep = true;

			} else keep = cutFromChain(current , mine , under[i]);

			if(!keep) continue;

			xs[kept] = x;
			ys[kept] = y;
			under[kept] = under[i];
			drawn[kept] = mine;
			mine.index = kept;
			kept++;

		}

		for(int i = kept ; i < count ; i++) {

			under[i] = null;
			drawn[i] = null;

		}

		count = kept;
		recomputeBounds();
		refreshDirty();
		this.artboard = null;

	}

	/**
	 * Draws the recorded pixels into {@code layer} again after {@link #withdraw}, covering what is there now.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer to draw into
	 */
	@RenderThreadOnly void reapply(Artboard artboard , Layer layer) {

		this.artboard = artboard;
		resetDirty();

		for(int i = 0 ; i < count ; i++) {

			under[i] = layer.get(xs[i] , ys[i]);
			layer.putForObject(drawn[i]);
			dirty(xs[i] , ys[i]);

		}

		refreshDirty();
		this.artboard = null;

	}

	/**
	 * Forgets every record, leaving the layer as it is.
	 */
	void clear() {

		for(int i = 0 ; i < count ; i++) {

			under[i] = null;
			drawn[i] = null;

		}

		count = 0;
		maxX = maxY = -1;
		minX = minY = 0;

	}

	/**
	 * Sets whether the pixels belong to an object that was detached from its layer, in which case they count as ordinary paint to other
	 * objects.
	 *
	 * @param detached whether the object is detached
	 */
	void detached(boolean detached) {

		this.detached = detached;

	}

	/**
	 * Returns whether a recorded pixel is within {@code slack} pixels of {@code (x , y)}.
	 *
	 * @param x x index
	 * @param y y index
	 * @param slack largest distance along either axis that counts
	 * @return {@code true} if a recorded pixel is close enough.
	 */
	public boolean covers(int x , int y , int slack) {

		if(isEmpty() || x < minX - slack || x > maxX + slack || y < minY - slack || y > maxY + slack) return false;
		for(int i = 0 ; i < count ; i++) if(Math.abs(xs[i] - x) <= slack && Math.abs(ys[i] - y) <= slack) return true;
		return false;

	}

	/**
	 * Returns whether nothing is recorded.
	 *
	 * @return {@code true} if there are no records.
	 */
	public boolean isEmpty() {

		return count == 0;

	}

	/**
	 * Returns the number of recorded pixels.
	 *
	 * @return Number of records.
	 */
	public int size() {

		return count;

	}

	/**
	 * Returns the left x index of the recorded pixels. Only meaningful if not {@link #isEmpty() empty}.
	 *
	 * @return Leftmost x index.
	 */
	public int minX() {

		return minX;

	}

	/**
	 * Returns the bottom y index of the recorded pixels. Only meaningful if not {@link #isEmpty() empty}.
	 *
	 * @return Bottom y index.
	 */
	public int minY() {

		return minY;

	}

	/**
	 * Returns the right x index of the recorded pixels, inclusive. Only meaningful if not {@link #isEmpty() empty}.
	 *
	 * @return Rightmost x index.
	 */
	public int maxX() {

		return maxX;

	}

	/**
	 * Returns the top y index of the recorded pixels, inclusive. Only meaningful if not {@link #isEmpty() empty}.
	 *
	 * @return Top y index.
	 */
	public int maxY() {

		return maxY;

	}

	/*
	 * Follows what the objects above mine covered, starting at the pixel the layer holds. If mine is found, the record that covered it
	 * takes what mine covered instead, so mine is out of the layer; otherwise something painted over mine and its record is dropped.
	 */
	private static boolean cutFromChain(LayerPixel current , DrawnPixel mine , LayerPixel mineCovered) {

		while(current instanceof DrawnPixel above && above.owner != mine.owner && !above.owner.detached) {

			LivePixels owner = above.owner;
			int index = above.index;
			if(index >= owner.count || owner.drawn[index] != above) return false;

			LayerPixel next = owner.under[index];
			if(next == mine) {

				owner.under[index] = mineCovered;
				return true;

			}

			current = next;

		}

		return false;

	}

	private void grow() {

		if(count < xs.length) return;

		int size = xs.length * 2;
		int[] newXs = new int[size] , newYs = new int[size];
		LayerPixel[] newUnder = new LayerPixel[size];
		DrawnPixel[] newDrawn = new DrawnPixel[size];
		System.arraycopy(xs , 0 , newXs , 0 , count);
		System.arraycopy(ys , 0 , newYs , 0 , count);
		System.arraycopy(under , 0 , newUnder , 0 , count);
		System.arraycopy(drawn , 0 , newDrawn , 0 , count);
		xs = newXs;
		ys = newYs;
		under = newUnder;
		drawn = newDrawn;

	}

	private void include(int x , int y) {

		if(maxX < minX) {

			minX = maxX = x;
			minY = maxY = y;
			return;

		}

		if(x < minX) minX = x;
		if(x > maxX) maxX = x;
		if(y < minY) minY = y;
		if(y > maxY) maxY = y;

	}

	private void recomputeBounds() {

		maxX = maxY = -1;
		minX = minY = 0;
		for(int i = 0 ; i < count ; i++) include(xs[i] , ys[i]);

	}

	private void resetDirty() {

		dirtyMinX = dirtyMinY = Integer.MAX_VALUE;
		dirtyMaxX = dirtyMaxY = -1;

	}

	private void dirty(int x , int y) {

		if(x < dirtyMinX) dirtyMinX = x;
		if(x > dirtyMaxX) dirtyMaxX = x;
		if(y < dirtyMinY) dirtyMinY = y;
		if(y > dirtyMaxY) dirtyMaxY = y;

	}

	private void refreshDirty() {

		if(dirtyMaxX < 0) return;
		artboard.refreshImage(dirtyMinX , dirtyMinY , dirtyMaxX - dirtyMinX + 1 , dirtyMaxY - dirtyMinY + 1);

	}

}
