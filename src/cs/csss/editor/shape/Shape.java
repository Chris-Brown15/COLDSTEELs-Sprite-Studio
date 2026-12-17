package cs.csss.editor.shape;

import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.LiveObject;
import cs.csss.editor.LivePixels;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Base class for shapes. A shape fills a box of pixels of its artboard, given by its left and bottom indices and its width and height, and
 * draws itself into its layer's pixels, see {@link LiveObject}. Its border is drawn in its border color, and its inside in its fill color if
 * it is filled.
 */
public abstract class Shape extends LiveObject {

	/**
	 * Returns the number of channels a shape uses for a layer of {@code channels} channels: colors with no alpha get one.
	 *
	 * @param channels channels per pixel of a layer
	 * @return Channels per pixel for a shape.
	 * @throws IllegalArgumentException if {@code channels} is not between 1 and 4.
	 */
	public static int snapChannelsForShape(int channels) {

		if(channels < 1 || channels > 4) throw new IllegalArgumentException("Channels parameter invalid as a channels per pixel: " + channels);

		if(channels == 1) channels = 2;
		else if (channels == 3) channels = 4;

		return channels;

	}

	/**
	 * Writes {@code sourceColor} into {@code destinationColor} as a shape of {@code channels} channels stores it: two channel colors keep
	 * their alpha in green.
	 *
	 * @param sourceColor a color
	 * @param destinationColor where to write it
	 * @param channels channels per pixel of a shape
	 */
	public static void formatColor(ColorPixel sourceColor , ChannelBuffer destinationColor , int channels) {

		if(channels < 1 || channels > 4) {

			throw new IllegalArgumentException("Channels parameter invalid as a channels per pixel: " + channels);

		}

		Objects.requireNonNull(sourceColor);
		Objects.requireNonNull(destinationColor);

		byte z = (byte)0;
		if(channels == 2) destinationColor.set(sourceColor.r(), sourceColor.a(), z, z);
		else destinationColor.set(sourceColor);

	}

	/**
	 * Whether this shape's inside is filled.
	 */
	protected boolean fill;

	/**
	 * Colors of this shape's border and inside.
	 */
	protected ChannelBuffer borderColor = new ChannelBuffer(), fillColor = new ChannelBuffer();

	/**
	 * Channels per pixel of this shape's colors.
	 */
	protected final int channelsPerPixel;

	/**
	 * The box this shape fills, in artboard pixel indices. Width and height are at least 1.
	 */
	protected int leftX , bottomY , width , height;

	private boolean hide = false;

	//palette positions of the colors during a draw, null for a color that isn't drawn
	private LookupPixel drawingBorder , drawingFill;
	//nullable palette cells drawn with instead of the border and fill colors, in a visual layer
	private LookupPixel borderCell , fillCell;
	private LivePixels drawingInto;

	/**
	 * Creates a shape.
	 *
	 * @param leftX left x index of the shape's box
	 * @param bottomY bottom y index of the shape's box
	 * @param width width of the box
	 * @param height height of the box
	 * @param borderColor color of the border
	 * @param fillColor color of the inside
	 * @param channelsPerPixel channels per pixel of the layer the shape is in
	 * @param fill whether the inside is filled
	 * @param formatColor whether the colors are given as ordinary colors and should be formatted for this shape's channels
	 */
	protected Shape(
		int leftX ,
		int bottomY ,
		int width ,
		int height ,
		ColorPixel borderColor ,
		ColorPixel fillColor ,
		int channelsPerPixel ,
		boolean fill ,
		boolean formatColor
	) {

		this.channelsPerPixel = snapChannelsForShape(channelsPerPixel);
		this.fill = fill;
		bounds(leftX , bottomY , width , height);

		if(formatColor) {

			borderColor(borderColor);
			fillColor(fillColor);

		} else {

			this.borderColor.set(borderColor);
			this.fillColor.set(fillColor);

		}

	}

	/**
	 * Plots this shape's pixels through {@link #border} and {@link #inside}.
	 */
	@RenderThreadOnly protected abstract void plotShape();

	/**
	 * Creates a copy of this shape, which has not been drawn anywhere yet.
	 *
	 * @param <X> type of shape
	 * @return Copy of this shape.
	 */
	public abstract <X extends Shape> X copy();

	@RenderThreadOnly @Override protected final void draw(LivePixels pixels , Layer layer) {

		if(hide) return;

		drawingBorder = cellOr(layer , borderCell , borderColor , channelsPerPixel);
		drawingFill = fill ? cellOr(layer , fillCell , fillColor , channelsPerPixel) : null;
		drawingInto = pixels;
		plotShape();
		drawingInto = null;
		drawingBorder = drawingFill = null;

	}

	/**
	 * Draws a pixel of the border.
	 *
	 * @param x x index
	 * @param y y index
	 */
	protected final void border(int x , int y) {

		if(drawingBorder != null) drawingInto.write(x , y , drawingBorder);

	}

	/**
	 * Draws a pixel of the inside, if this shape is filled. Pixels already drawn as border are kept.
	 *
	 * @param x x index
	 * @param y y index
	 */
	protected final void inside(int x , int y) {

		if(drawingFill != null) drawingInto.write(x , y , drawingFill);

	}

	/**
	 * Returns whether this shape draws its inside.
	 *
	 * @return Whether this shape is filled.
	 */
	public boolean fill() {

		return fill;

	}

	/**
	 * Sets whether this shape draws its inside. Reset it to see the change.
	 *
	 * @param fill whether this shape is filled
	 */
	public void fill(boolean fill) {

		this.fill = fill;

	}

	/**
	 * Flips whether this shape draws its inside. Reset it to see the change.
	 */
	public void toggleFill() {

		fill = !fill;

	}

	/**
	 * Sets the box this shape fills. Reset it to see the change.
	 *
	 * @param leftX left x index
	 * @param bottomY bottom y index
	 * @param width width, made at least 1
	 * @param height height, made at least 1
	 */
	public void bounds(int leftX , int bottomY , int width , int height) {

		this.leftX = leftX;
		this.bottomY = bottomY;
		this.width = Math.max(1 , width);
		this.height = Math.max(1 , height);

	}

	/**
	 * Moves this shape's box so its bottom left is at the given indices. Reset it to see the change.
	 *
	 * @param leftX left x index
	 * @param bottomY bottom y index
	 */
	public void position(int leftX , int bottomY) {

		this.leftX = leftX;
		this.bottomY = bottomY;

	}

	/**
	 * Sets the width and height of this shape's box, keeping its bottom left. Reset it to see the change.
	 *
	 * @param width new width
	 * @param height new height
	 */
	public void dimensions(int width , int height) {

		bounds(leftX , bottomY , width , height);

	}

	/**
	 * Sets the width of this shape's box, keeping its left side. Reset it to see the change.
	 *
	 * @param width new width
	 * @return This shape.
	 */
	public Shape shapeWidth(int width) {

		this.width = Math.max(1 , width);
		return this;

	}

	/**
	 * Sets the height of this shape's box, keeping its bottom. Reset it to see the change.
	 *
	 * @param height new height
	 * @return This shape.
	 */
	public Shape shapeHeight(int height) {

		this.height = Math.max(1 , height);
		return this;

	}

	/**
	 * Returns the width of this shape's box.
	 *
	 * @return Width in pixels.
	 */
	public int shapeWidth() {

		return width;

	}

	/**
	 * Returns the height of this shape's box.
	 *
	 * @return Height in pixels.
	 */
	public int shapeHeight() {

		return height;

	}

	/**
	 * Returns the left x index of this shape's box.
	 *
	 * @return Left x index.
	 */
	public int leftX() {

		return leftX;

	}

	/**
	 * Returns the bottom y index of this shape's box.
	 *
	 * @return Bottom y index.
	 */
	public int bottomY() {

		return bottomY;

	}

	/**
	 * Returns the x index just right of this shape's box.
	 *
	 * @return Left x index plus width.
	 */
	public int rightX() {

		return leftX + width;

	}

	/**
	 * Returns the y index just above this shape's box.
	 *
	 * @return Bottom y index plus height.
	 */
	public int topY() {

		return bottomY + height;

	}

	/**
	 * Returns the x coordinate of the middle of this shape's box, in artboard pixels.
	 *
	 * @return Middle x coordinate.
	 */
	public float midX() {

		return leftX + width / 2f;

	}

	/**
	 * Returns the y coordinate of the middle of this shape's box, in artboard pixels.
	 *
	 * @return Middle y coordinate.
	 */
	public float midY() {

		return bottomY + height / 2f;

	}

	/**
	 * Returns how far the middle of this shape is from the middle of {@code artboard} along the x axis.
	 *
	 * @param artboard the artboard owning this shape
	 * @return Horizontal offset in pixels.
	 */
	public float xOffsetFrom(Artboard artboard) {

		return midX() - artboard.width() / 2f;

	}

	/**
	 * Returns how far the middle of this shape is from the middle of {@code artboard} along the y axis.
	 *
	 * @param artboard the artboard owning this shape
	 * @return Vertical offset in pixels.
	 */
	public float yOffsetFrom(Artboard artboard) {

		return midY() - artboard.height() / 2f;

	}

	/**
	 * Returns whether {@code (x , y)} is inside this shape's box.
	 *
	 * @param x x index
	 * @param y y index
	 * @return {@code true} if inside.
	 */
	public boolean boxContains(int x , int y) {

		return x >= leftX && x < leftX + width && y >= bottomY && y < bottomY + height;

	}

	/**
	 * Returns the border color.
	 *
	 * @return Border color.
	 */
	public ColorPixel borderColor() {

		return borderColor;

	}

	/**
	 * Sets the border color, formatted for this shape's channels. Reset it to see the change.
	 *
	 * @param borderColor the border color
	 */
	public void borderColor(ColorPixel borderColor) {

		formatColor(borderColor , this.borderColor , channels());
		borderCell = null;

	}

	/**
	 * Returns the palette cell the border is drawn with instead of the border color, or {@code null}.
	 *
	 * @return The border cell.
	 */
	public LookupPixel borderCell() {

		return borderCell;

	}

	/**
	 * Sets the palette cell the border is drawn with instead of the border color in a visual layer, or {@code null} to use the color.
	 * Reset it to see the change.
	 *
	 * @param borderCell {@code @Nullable} lookup of a cell of the project's visual palette
	 */
	public void borderCell(LookupPixel borderCell) {

		this.borderCell = borderCell;

	}

	/**
	 * Returns the palette cell the inside is drawn with instead of the fill color, or {@code null}.
	 *
	 * @return The fill cell.
	 */
	public LookupPixel fillCell() {

		return fillCell;

	}

	/**
	 * Sets the palette cell the inside is drawn with instead of the fill color in a visual layer, or {@code null} to use the color. Reset
	 * it to see the change.
	 *
	 * @param fillCell {@code @Nullable} lookup of a cell of the project's visual palette
	 */
	public void fillCell(LookupPixel fillCell) {

		this.fillCell = fillCell;

	}

	/**
	 * Returns the fill color.
	 *
	 * @return Fill color.
	 */
	public ColorPixel fillColor() {

		return fillColor;

	}

	/**
	 * Sets the fill color, formatted for this shape's channels. Reset it to see the change.
	 *
	 * @param fillColor the fill color
	 */
	public void fillColor(ColorPixel fillColor) {

		formatColor(fillColor, this.fillColor, channels());
		fillCell = null;

	}

	/**
	 * Returns whether this shape is hidden. A hidden shape draws nothing.
	 *
	 * @return Whether this shape is hidden.
	 */
	public boolean hide() {

		return hide;

	}

	/**
	 * Sets whether this shape is hidden. Reset it to see the change.
	 *
	 * @param hide whether this shape is hidden
	 */
	public void hide(boolean hide) {

		this.hide = hide;

	}

	/**
	 * Flips whether this shape is hidden. Reset it to see the change.
	 */
	public void toggleHide() {

		hide = !hide;

	}

	/**
	 * Returns the channels per pixel of this shape's colors.
	 *
	 * @return Channels per pixel.
	 */
	public int channels() {

		return channelsPerPixel;

	}

	/**
	 * Copies this shape's colors, fill and hidden state into {@code copy}.
	 *
	 * @param copy a new shape
	 */
	protected void copyInto(Shape copy) {

		copy.borderColor.set(borderColor);
		copy.fillColor.set(fillColor);
		copy.borderCell = borderCell;
		copy.fillCell = fillCell;
		copy.fill = fill;
		copy.hide = hide;

	}

}
