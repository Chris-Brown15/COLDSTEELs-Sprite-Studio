package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * A shape or line, which draws itself into the pixels of a layer and keeps track of what it drew in {@link LivePixels}, so it can be
 * redrawn when it changes and taken out when it is removed, hidden or saved.
 *
 * <p>
 * 	An object is new until it is first drawn, shown while its pixels are in its layer, and withdrawn after {@link #withdraw} took them out.
 * 	{@link #reset} draws it again from its geometry, while {@link #reapply} puts back what {@link #withdraw} took out, so pixels painted
 * 	over it stay painted. Everything that touches pixels runs on the render thread.
 * </p>
 */
public abstract class LiveObject {

	private static final byte NEW = 0 , SHOWN = 1 , WITHDRAWN = 2;

	/**
	 * The pixels this object drew.
	 */
	protected final LivePixels pixels = new LivePixels();

	private byte state = NEW;

	/**
	 * Draws this object through {@link LivePixels#write}. {@code layer} is the layer being drawn into, whose palette gives the lookups.
	 *
	 * @param pixels the pixels to draw through
	 * @param layer the layer being drawn into
	 */
	@RenderThreadOnly protected abstract void draw(LivePixels pixels , Layer layer);

	/**
	 * Redraws this object into {@code layer}: takes out what it drew before and draws it from its current geometry and colors. Nothing is
	 * drawn into a hidden layer; the object is drawn when the layer is shown.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer this object belongs to
	 */
	@RenderThreadOnly public final void reset(Artboard artboard , Layer layer) {

		if(state == SHOWN) pixels.withdraw(artboard , layer);
		pixels.clear();

		if(layer.hiding()) {

			state = NEW;
			return;

		}

		pixels.begin(artboard , layer);
		draw(pixels , layer);
		pixels.end();
		state = SHOWN;

	}

	/**
	 * Redraws this object into the active layer of {@code artboard}.
	 *
	 * @param artboard the artboard whose active layer this object belongs to
	 */
	@RenderThreadOnly public final void reset(Artboard artboard) {

		reset(artboard , artboard.activeLayer());

	}

	/**
	 * Takes this object's pixels out of {@code layer}, keeping what it needs to {@link #reapply} them.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer this object belongs to
	 */
	@RenderThreadOnly public final void withdraw(Artboard artboard , Layer layer) {

		if(state != SHOWN) return;
		pixels.withdraw(artboard , layer);
		state = WITHDRAWN;

	}

	/**
	 * Takes this object's pixels out of the active layer of {@code artboard}.
	 *
	 * @param artboard the artboard whose active layer this object belongs to
	 */
	@RenderThreadOnly public final void withdraw(Artboard artboard) {

		withdraw(artboard , artboard.activeLayer());

	}

	/**
	 * Puts back what {@link #withdraw} took out, or draws this object if it is new. Does nothing if it is already shown.
	 *
	 * @param artboard the artboard owning {@code layer}
	 * @param layer the layer this object belongs to
	 */
	@RenderThreadOnly public final void reapply(Artboard artboard , Layer layer) {

		if(state == NEW) reset(artboard , layer);
		else if(state == WITHDRAWN && !layer.hiding()) {

			pixels.reapply(artboard , layer);
			state = SHOWN;

		}

	}

	/**
	 * Forgets what this object drew, so it is drawn again from its geometry the next time it is {@link #reapply reapplied}. Use after
	 * {@link #withdraw} when the object's geometry changed while it was out.
	 */
	public final void forget() {

		if(state == SHOWN) throw new IllegalStateException("Withdraw this object before forgetting its pixels.");
		pixels.clear();
		state = NEW;

	}

	/**
	 * Sets whether this object was detached from its layer, leaving its pixels as ordinary paint.
	 *
	 * @param detached whether this object is detached
	 */
	public final void detached(boolean detached) {

		pixels.detached(detached);

	}

	/**
	 * Returns the pixels this object drew.
	 *
	 * @return This object's pixels.
	 */
	public final LivePixels pixels() {

		return pixels;

	}

	/**
	 * Returns the palette position of {@code color} in {@code layer}'s palette, adding it if needed, or {@code null} if it is transparent.
	 *
	 * @param layer a layer
	 * @param color a color
	 * @param channels channels per pixel the color is laid out for
	 * @return Lookup of {@code color}, or {@code null}.
	 */
	@RenderThreadOnly protected static LookupPixel lookupOf(Layer layer , ColorPixel color , int channels) {

		int alpha = Byte.toUnsignedInt(channels == 2 ? color.g() : channels == 4 ? color.a() : (byte) 0xff);
		if(alpha == 0) return null;
		return layer.palette().putOrGetColors(color);

	}

	/**
	 * Returns {@code cell} if it is set and {@code layer} is a visual layer, whose palette the cell belongs to, otherwise the lookup of
	 * {@code color} as {@link #lookupOf} gives it. A cell is used as it is, even if its color is transparent.
	 *
	 * @param layer a layer
	 * @param cell {@code @Nullable} lookup of a cell of the project's visual palette
	 * @param color the color to use without a cell
	 * @param channels channels per pixel the color is laid out for
	 * @return The lookup to draw with, or {@code null} to draw nothing.
	 */
	@RenderThreadOnly protected static LookupPixel cellOr(Layer layer , LookupPixel cell , ColorPixel color , int channels) {

		if(cell != null && layer.palette().paletteSet() != null) return cell;
		return lookupOf(layer , color , channels);

	}

}
