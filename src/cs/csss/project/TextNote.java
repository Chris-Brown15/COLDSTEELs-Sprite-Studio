package cs.csss.project;

import static sc.core.graphics.SCRendererConstants.*;

import java.nio.ByteBuffer;
import java.util.Objects;

import org.joml.Matrix4f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.engine.LookupPixel;
import cs.csss.engine.TextRasterizer;
import cs.csss.engine.TextSettings;
import cs.csss.misc.utils.FlexableGraphic;
import sc.core.SCShutDown;
import sc.core.graphics.SCTexture;
import sc.core.graphics.SCVAO;
import sc.core.graphics.utils.SCVertexBufferBuilder;

/**
 * Rasterized text that floats in the project at a fixed world position, outside of any artboard's layers. Notes stay editable: they keep
 * their {@link TextSettings} and rasterize again when those change. Notes are drawn over artboards and are part of exported images.
 * <p>
 * 	The pixels of a note are computed on whatever thread changes it, and its GPU resources are rebuilt on the render thread the next time
 * 	it is drawn.
 * </p>
 */
public class TextNote implements SCShutDown {

	private final int channels;

	private volatile TextSettings settings;
	private volatile boolean[][] pixels;
	private volatile int leftX , bottomY;
	private volatile boolean hidden = false;

	//set when the pixels change so the render thread rebuilds the texture
	private volatile boolean dirty = true;
	private boolean freed = false;

	private SCTexture texture;
	//only exists while exporting palette lookups
	private SCTexture lookupTexture;
	private SCVAO vao;
	private int textureWidth , textureHeight;

	/**
	 * Creates a note.
	 *
	 * @param settings the text of this note and how it looks
	 * @param leftX world x coordinate of the left side of this note
	 * @param bottomY world y coordinate of the bottom of this note
	 * @param channels channels per pixel of the project, which decides how the color looks
	 * @throws IllegalArgumentException if {@code settings} covers no pixels or names a font that is not available.
	 */
	public TextNote(TextSettings settings , int leftX , int bottomY , int channels) {

		this.channels = channels;
		this.leftX = leftX;
		this.bottomY = bottomY;
		settings(settings);

	}

	/**
	 * Changes the text of this note and how it looks, rasterizing it again.
	 *
	 * @param settings new settings for this note
	 * @throws IllegalArgumentException if {@code settings} covers no pixels or names a font that is not available.
	 */
	public void settings(TextSettings settings) {

		Objects.requireNonNull(settings);
		boolean[][] newPixels = TextRasterizer.THE_RASTERIZER.rasterize(settings);
		if(newPixels == null) throw new IllegalArgumentException("The text \"" + settings.text() + "\" covers no pixels.");

		this.settings = settings;
		pixels = newPixels;
		dirty = true;

	}

	/**
	 * Returns the settings of this note.
	 *
	 * @return Settings of this note.
	 */
	public TextSettings settings() {

		return settings;

	}

	/**
	 * Moves this note so its bottom left pixel is at the given world coordinates.
	 *
	 * @param leftX world x coordinate of the left side of this note
	 * @param bottomY world y coordinate of the bottom of this note
	 */
	public void moveTo(int leftX , int bottomY) {

		this.leftX = leftX;
		this.bottomY = bottomY;

	}

	/**
	 * Returns the world x coordinate of the left side of this note.
	 *
	 * @return Left x coordinate.
	 */
	public int leftX() {

		return leftX;

	}

	/**
	 * Returns the world y coordinate of the bottom of this note.
	 *
	 * @return Bottom y coordinate.
	 */
	public int bottomY() {

		return bottomY;

	}

	/**
	 * Returns the world x coordinate of the right side of this note.
	 *
	 * @return Right x coordinate.
	 */
	public int rightX() {

		return leftX + width();

	}

	/**
	 * Returns the world y coordinate of the top of this note.
	 *
	 * @return Top y coordinate.
	 */
	public int topY() {

		return bottomY + height();

	}

	/**
	 * Returns the width of this note in pixels.
	 *
	 * @return Width of this note.
	 */
	public int width() {

		return pixels[0].length;

	}

	/**
	 * Returns the height of this note in pixels.
	 *
	 * @return Height of this note.
	 */
	public int height() {

		return pixels.length;

	}

	/**
	 * Returns whether this note is hidden. Hidden notes are not drawn or exported.
	 *
	 * @return {@code true} if this note is hidden.
	 */
	public boolean hidden() {

		return hidden;

	}

	/**
	 * Sets whether this note is hidden.
	 *
	 * @param hidden whether this note is hidden
	 */
	public void hidden(boolean hidden) {

		this.hidden = hidden;

	}

	/**
	 * Returns the pixels of this note.
	 *
	 * @return Grid indexed {@code [row][column]} from the bottom left, {@code true} where the text is. Do not modify it.
	 */
	public boolean[][] pixels() {

		return pixels;

	}

	/**
	 * Returns the pixels of this note in the color of this note, in the format of a palette with {@code channels} channels.
	 *
	 * @param paletteChannels channels per pixel of the palette the colors are for
	 * @return Grid indexed {@code [row][column]} from the bottom left, {@code null} where the text is not.
	 */
	public ColorPixel[][] colors(int paletteChannels) {

		return TextRasterizer.colors(pixels , settings.colorFor(paletteChannels));

	}

	/**
	 * Draws this note unless it is hidden.
	 *
	 * @param projection projection matrix of the camera
	 * @param view view matrix of the camera
	 */
	@RenderThreadOnly public void render(Matrix4f projection , Matrix4f view) {

		if(freed || hidden) return;
		if(dirty) rebuild();

		Matrix4f translation = new Matrix4f().translate(leftX + textureWidth / 2f , bottomY + textureHeight / 2f , 0);

		TextureShader shader = CSSSProject.theTextureShader();
		shader.updatePassVariables(projection , view , translation);
		shader.updateTextures(null , lookupTexture != null ? lookupTexture : texture);
		shader.activate();
		vao.activate();
		vao.draw();
		vao.deactivate();

	}

	/**
	 * Until {@link #endExportingLookups()}, draws this note as lookups into {@code palette} instead of as colors, the way artboards are
	 * drawn when exporting indices. The color of this note is added to {@code palette} if it is not in it.
	 *
	 * @param palette the visual palette of the project
	 */
	@RenderThreadOnly public void beginExportingLookups(ArtboardPalette palette) {

		if(freed) return;
		if(dirty) rebuild();

		LookupPixel lookup = palette.putOrGetColors(settings.colorFor(channels));
		ChannelBuffer value = new ChannelBuffer(lookup.lookupX() , lookup.lookupY() , (byte)0 , (byte)0xff);
		lookupTexture = textureOf(pixels , value);

	}

	/**
	 * Draws this note as colors again after {@link #beginExportingLookups(ArtboardPalette)}.
	 */
	@RenderThreadOnly public void endExportingLookups() {

		if(lookupTexture == null) return;
		lookupTexture.shutDown();
		lookupTexture = null;

	}

	@RenderThreadOnly private void rebuild() {

		dirty = false;

		if(texture != null) texture.shutDown();
		if(vao != null) vao.shutDown();

		texture = textureOf(pixels , rgba(settings.displayedColor(channels)));

		textureWidth = width();
		textureHeight = height();

		vao = new SCVAO();
		SCVertexBufferBuilder builder = new SCVertexBufferBuilder(POSITION_2D|UV);
		builder.dimensions(textureWidth , textureHeight);
		vao.initialize(builder.attributes , STATIC_DRAW , builder.get());
		vao.drawAsElements(6 , UINT);

	}

	/**
	 * Unpacks a color.
	 *
	 * @param color a color as {@code 0xRRGGBBAA}
	 * @return The color as a pixel.
	 */
	public static ChannelBuffer rgba(int color) {

		return new ChannelBuffer((byte)(color >>> 24) , (byte)(color >> 16) , (byte)(color >> 8) , (byte)color);

	}

	/**
	 * Makes a nearest filtered RGBA texture that is {@code value} where {@code grid} is {@code true} and fully transparent elsewhere.
	 *
	 * @param grid grid indexed {@code [row][column]} from the bottom left
	 * @param value channel values for the pixels that are {@code true}
	 * @return The texture, which the caller shuts down.
	 */
	@RenderThreadOnly public static SCTexture textureOf(boolean[][] grid , ColorPixel value) {

		int width = grid[0].length , height = grid.length;
		byte zero = 0;
		FlexableGraphic graphic = new FlexableGraphic(width , height , 4 , new ChannelBuffer(zero , zero , zero , zero));
		ByteBuffer data = graphic.data();

		//row 0 of the texture is its bottom, like the grid
		for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) if(grid[row][col]) {

			int offset = (row * width + col) * 4;
			for(int i = 0 ; i < 4 ; i++) data.put(offset + i , value.i(i));

		}

		SCTexture made = new SCTexture(graphic , MIN_FILTER_NEAREST|MAG_FILTER_NEAREST);
		graphic.shutDown();
		return made;

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(freed) return;
		freed = true;

		if(texture != null) texture.shutDown();
		if(lookupTexture != null) lookupTexture.shutDown();
		if(vao != null) vao.shutDown();

	}

	@Override public boolean isFreed() {

		return freed;

	}

	@Override public String toString() {

		return "Text note \"" + settings.text() + "\" at (" + leftX + " , " + bottomY + ")";

	}

}
