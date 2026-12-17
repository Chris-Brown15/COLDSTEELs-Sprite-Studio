package cs.csss.engine;

import java.util.Objects;

/**
 * Everything needed to rasterize a piece of text with the {@link TextRasterizer}.
 *
 * @param text the text; lines are separated by {@code \n}
 * @param font file name, without its extension, of a font in {@code assets/fonts}
 * @param size height in pixels the font is scaled to
 * @param color color of the text, as {@code 0xRRGGBBAA}; projects with one or two channels use red as the gray value
 * @param lineSpacing extra pixels between lines, may be negative
 * @param alignment how lines are aligned with each other
 * @param cutoff coverage, {@code 1 <= cutoff <= 255}, at or above which a pixel becomes part of the text
 */
public record TextSettings(String text , String font , int size , int color , int lineSpacing , Alignment alignment , int cutoff) {

	/**
	 * Default coverage cutoff, half covered.
	 */
	public static final int DEFAULT_CUTOFF = 128;

	/**
	 * How lines of text are aligned with each other.
	 */
	public enum Alignment {

		LEFT("Left") ,
		CENTER("Center") ,
		RIGHT("Right");

		/**
		 * Name shown in the UI.
		 */
		public final String text;

		Alignment(String text) {

			this.text = text;

		}

	}

	/**
	 * Creates text settings, checking them.
	 *
	 * @throws NullPointerException if {@code text}, {@code font} or {@code alignment} is {@code null}.
	 * @throws IllegalArgumentException if {@code size} is not positive or {@code cutoff} is not between 1 and 255.
	 */
	public TextSettings {

		Objects.requireNonNull(text);
		Objects.requireNonNull(font);
		Objects.requireNonNull(alignment);
		if(size < 1) throw new IllegalArgumentException("Size is not positive: " + size);
		if(cutoff < 1 || cutoff > 255) throw new IllegalArgumentException("Cutoff is not between 1 and 255: " + cutoff);

	}

	/**
	 * Returns a copy of these settings with different text.
	 *
	 * @param newText the text of the copy
	 * @return Copy of these settings with {@code newText} as its text.
	 */
	public TextSettings withText(String newText) {

		return new TextSettings(newText , font , size , color , lineSpacing , alignment , cutoff);

	}

	/**
	 * Returns a copy of these settings with a different font.
	 *
	 * @param newFont the font of the copy
	 * @return Copy of these settings with {@code newFont} as its font.
	 */
	public TextSettings withFont(String newFont) {

		return new TextSettings(text , newFont , size , color , lineSpacing , alignment , cutoff);

	}

	/**
	 * Returns the red channel of the color.
	 *
	 * @return Red channel of the color, {@code 0 <= red <= 255}.
	 */
	public int red() {

		return color >>> 24;

	}

	/**
	 * Returns the green channel of the color.
	 *
	 * @return Green channel of the color, {@code 0 <= green <= 255}.
	 */
	public int green() {

		return (color >> 16) & 0xff;

	}

	/**
	 * Returns the blue channel of the color.
	 *
	 * @return Blue channel of the color, {@code 0 <= blue <= 255}.
	 */
	public int blue() {

		return (color >> 8) & 0xff;

	}

	/**
	 * Returns the alpha channel of the color.
	 *
	 * @return Alpha channel of the color, {@code 0 <= alpha <= 255}.
	 */
	public int alpha() {

		return color & 0xff;

	}

	/**
	 * Packs channels into a color as {@code 0xRRGGBBAA}.
	 *
	 * @param red red channel
	 * @param green green channel
	 * @param blue blue channel
	 * @param alpha alpha channel
	 * @return The packed color.
	 */
	public static int color(int red , int green , int blue , int alpha) {

		return (red & 0xff) << 24 | (green & 0xff) << 16 | (blue & 0xff) << 8 | (alpha & 0xff);

	}

	/**
	 * Returns the color as a pixel in the format of a palette with {@code channels} channels: gray for one channel, gray and alpha for
	 * two, and red, green, blue and alpha otherwise.
	 *
	 * @param channels channels per pixel of the palette the color is for
	 * @return The color in the palette's format.
	 */
	public ChannelBuffer colorFor(int channels) {

		ChannelBuffer pixel = new ChannelBuffer();
		if(channels == 2) pixel.set((short)red() , (short)alpha() , (short)0 , (short)0);
		else pixel.set((short)red() , (short)green() , (short)blue() , (short)alpha());
		return pixel;

	}

	/**
	 * Converts a pixel in the format of a palette with {@code channels} channels back into a color, the reverse of
	 * {@link #colorFor(int)}. Channels the format lacks become opaque or gray.
	 *
	 * @param pixel a pixel in a palette's format
	 * @param channels channels per pixel of that palette
	 * @return The color as {@code 0xRRGGBBAA}.
	 */
	public static int colorOf(ColorPixel pixel , int channels) {

		return switch(channels) {

			case 1 -> color(pixel.ur() , pixel.ur() , pixel.ur() , 255);
			case 2 -> color(pixel.ur() , pixel.ur() , pixel.ur() , pixel.ug());
			case 3 -> color(pixel.ur() , pixel.ug() , pixel.ub() , 255);
			default -> color(pixel.ur() , pixel.ug() , pixel.ub() , pixel.ua());

		};

	}

	/**
	 * Returns the color as it looks in a project with {@code channels} channels, as {@code 0xRRGGBBAA}. One and two channel projects
	 * show the red channel as gray.
	 *
	 * @param channels channels per pixel of the project
	 * @return The displayed color.
	 */
	public int displayedColor(int channels) {

		return colorOf(colorFor(channels) , channels);

	}

}
