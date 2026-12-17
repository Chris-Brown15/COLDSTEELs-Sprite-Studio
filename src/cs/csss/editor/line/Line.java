/**
 *
 */
package cs.csss.editor.line;

import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.LiveObject;
import cs.csss.editor.LivePixels;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Base class for all lines. A line draws itself into its layer's pixels, see {@link LiveObject}.
 */
public abstract class Line extends LiveObject {

	/**
	 * First endpoint of the line in artboard coordinates.
	 */
	protected int endpoint1X = -1 , endpoint1Y = -1;

	/**
	 * Second endpoint of the line in artboard coordinates.
	 */
	protected int endpoint2X = -1 , endpoint2Y = -1;

	/**
	 * Color the line will be.
	 */
	protected ChannelBuffer color = new ChannelBuffer((byte)0 , (byte)0 , (byte)0 , (byte)0);

	/**
	 * {@code @Nullable} palette cell this line draws with instead of its color, in a visual layer.
	 */
	protected LookupPixel cell;

	/**
	 * Thickness of this line.
	 */
	protected int thickness = 1;

	//where plot draws during a draw, set by draw
	private LivePixels drawingInto;
	private LookupPixel drawingLookup;

	/**
	 * Plots this line's pixels through {@link #plot}. Both endpoints have been set.
	 */
	@RenderThreadOnly protected abstract void plotLine();

	@RenderThreadOnly @Override protected final void draw(LivePixels pixels , Layer layer) {

		checkEndpoint1();
		checkEndpoint2();

		drawingLookup = cellOr(layer , cell , color , layer.palette().channelsPerPixel());
		if(drawingLookup == null) return;

		drawingInto = pixels;
		plotLine();
		drawingInto = null;
		drawingLookup = null;

	}

	/**
	 * Draws a square as wide as this line's thickness, centered on the given pixel.
	 *
	 * @param x x index of the pixel
	 * @param y y index of the pixel
	 */
	@RenderThreadOnly protected final void plot(int x , int y) {

		if(thickness == 1) {

			drawingInto.write(x , y , drawingLookup);
			return;

		}

		int left = x - (thickness >> 1) , bottom = y - (thickness >> 1);
		for(int row = 0 ; row < thickness ; row++) for(int col = 0 ; col < thickness ; col++) {

			drawingInto.write(left + col , bottom + row , drawingLookup);

		}

	}

	/**
	 * Sets the color of this line. {@link #reset(Artboard)} must be called to see the line's color change reflected in the artboard.
	 *
	 * @param newColor new color for this line
	 * @throws NullPointerException if {@code newColor} is <code>null</code>
	 */
	public void color(ChannelBuffer newColor) {

		this.color = Objects.requireNonNull(newColor);
		cell = null;

	}

	/**
	 * Returns the palette cell this line draws with instead of its color, or {@code null} if it draws with its color.
	 *
	 * @return The cell of this line.
	 */
	public LookupPixel cell() {

		return cell;

	}

	/**
	 * Sets the palette cell this line draws with instead of its color in a visual layer, or {@code null} to draw with its color. Reset it
	 * to see the change.
	 *
	 * @param cell {@code @Nullable} lookup of a cell of the project's visual palette
	 */
	public void cell(LookupPixel cell) {

		this.cell = cell;

	}

	/**
	 * Returns the color of this line.
	 *
	 * @return Color of this line.
	 */
	public ChannelBuffer color() {

		return color;

	}

	/**
	 * Sets one of the endpoints of this line. Coordinates outside {@code source} are moved to its nearest edge.
	 *
	 * @param source the artboard owning this line
	 * @param x x coordinate of the endpoint in artboard coordinates
	 * @param y y coordinate of the endpoint in artboard coordinates
	 */
	public void setEndpoint1(Artboard source , int x , int y) {

		endpoint1X = clamp(x , source.width());
		endpoint1Y = clamp(y , source.height());

	}

	/**
	 * Sets one of the endpoints of this line. Coordinates outside {@code source} are moved to its nearest edge.
	 *
	 * @param source the artboard owning this line
	 * @param x x coordinate of the endpoint in artboard coordinates
	 * @param y y coordinate of the endpoint in artboard coordinates
	 */
	public void setEndpoint2(Artboard source , int x , int y) {

		endpoint2X = clamp(x , source.width());
		endpoint2Y = clamp(y , source.height());

	}

	/**
	 * Returns the x coordinate of the first endpoint.
	 *
	 * @return X coordinate of the first endpoint.
	 */
	public int endpoint1X() {

		return endpoint1X;

	}

	/**
	 * Returns the y coordinate of the first endpoint.
	 *
	 * @return Y coordinate of the first endpoint.
	 */
	public int endpoint1Y() {

		return endpoint1Y;

	}

	/**
	 * Returns the x coordinate of the second endpoint.
	 *
	 * @return X coordinate of the second endpoint.
	 */
	public int endpoint2X() {

		return endpoint2X;

	}

	/**
	 * Returns the y coordinate of the second endpoint.
	 *
	 * @return Y coordinate of the second endpoint.
	 */
	public int endpoint2Y() {

		return endpoint2Y;

	}

	/**
	 * Throws an exception if endpoint 2 is not set.
	 *
	 * @throws IllegalStateException if endpoint 2 is not set.
	 */
	protected void checkEndpoint2() {

		if(endpoint2X < 0 || endpoint2Y < 0) throw new IllegalStateException("Endpoint 2 has not been set yet.");

	}

	/**
	 * Throws an exception if endpoint 1 is not set.
	 *
	 * @throws IllegalStateException if endpoint 1 is not set.
	 */
	protected void checkEndpoint1() {

		if(endpoint1X < 0 || endpoint1Y < 0) throw new IllegalStateException("Endpoint 1 has not been set yet.");

	}

	/**
	 * Sets the thickness of this line.
	 *
	 * @param newThickness new thickness for this line
	 * @throws IllegalArgumentException if {@code newThickness} is not positive.
	 */
	public void thickness(int newThickness) {

		if(newThickness <= 0) throw new IllegalArgumentException(newThickness + " is invalid as a thickness.");
		this.thickness = newThickness;

	}

	/**
	 * Returns the thickness of this line.
	 *
	 * @return Thickness of this line.
	 */
	public int thickness() {

		return thickness;

	}

	/**
	 * Moves this line by the given amounts and redraws it.
	 *
	 * @param artboard the artboard owning this line
	 * @param x amount to move along the x axis
	 * @param y amount to move along the y axis
	 */
	@RenderThreadOnly public void translate(Artboard artboard , int x , int y) {

		setEndpoint1(artboard, endpoint1X + x, endpoint1Y + y);
		setEndpoint2(artboard, endpoint2X + x, endpoint2Y + y);
		reset(artboard);

	}

	/**
	 * Moves this line so the middle of its endpoints is at the given position, and redraws it.
	 *
	 * @param artboard the artboard owning this line
	 * @param x x coordinate in artboard coordinates
	 * @param y y coordinate in artboard coordinates
	 */
	@RenderThreadOnly public void moveTo(Artboard artboard , int x , int y) {

		int midX = Math.min(endpoint1X, endpoint2X) + (Math.abs(endpoint2X - endpoint1X) / 2);
		int midY = Math.min(endpoint1Y, endpoint2Y) + (Math.abs(endpoint2Y - endpoint1Y) / 2);
		translate(artboard , x - midX , y - midY);

	}

	/**
	 * Creates a copy of this line, which has not been drawn anywhere yet.
	 *
	 * @param <X> type of line
	 * @return Copy of this line.
	 */
	public abstract <X extends Line> X copy();

	/**
	 * Copies this line's endpoints, color and thickness into {@code copy}.
	 *
	 * @param copy a new line
	 */
	protected void copyInto(Line copy) {

		copy.endpoint1X = endpoint1X;
		copy.endpoint1Y = endpoint1Y;
		copy.endpoint2X = endpoint2X;
		copy.endpoint2Y = endpoint2Y;
		copy.thickness = thickness;
		copy.color = new ChannelBuffer(color.r() , color.g() , color.b() , color.a());
		copy.cell = cell;

	}

	private static int clamp(int index , int size) {

		return Math.max(0 , Math.min(index , size - 1));

	}

}
