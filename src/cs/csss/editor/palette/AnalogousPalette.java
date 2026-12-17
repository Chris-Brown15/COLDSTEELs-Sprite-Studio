/**
 * 
 */
package cs.csss.editor.palette;

import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * Colors whose hues neighbor the given color's, in steps of 15 degrees on each side, from the farthest counterclockwise to the farthest clockwise. Colors are rotated in {@link OkLch}, keeping their lightness and chroma. Grays have no hue, so this palette is empty for
 * them and for gray projects.
 */
public class AnalogousPalette extends ColorPalette {

	//degrees of hue between neighboring colors
	private static final float HUE_STEP = 15f;

	//colors with less chroma than this are grays
	private static final float GRAY_CHROMA = 0.02f;
	private static final ChannelBuffer[] NONE = new ChannelBuffer[0];

	private ChannelBuffer[] palette;
	//the colors last generated, which are none for gray projects
	private volatile ChannelBuffer[] generated = NONE;

	private final float[] lch = new float[3];
	private final int[] rgb = new int[3];

	/**
	 * Creates an Analogous palette.
	 *
	 * @param initialValueScale number of colors to generate
	 */
	public AnalogousPalette(int initialValueScale) {

		super("Analogous" , initialValueScale);

	}

	@Override public void setValueScale(int valueScale) {

		super.defaultSetValueScale(valueScale);
		synchronized(this) {

			palette = resizePalette(palette, new ChannelBuffer[valueScale], () -> new ChannelBuffer());

		}

	}

	@Override public synchronized ColorPixel[] generate(ColorPixel source, int channels) {

		if(channels < 1 || channels > 4) throw new IllegalArgumentException(channels + " is not a valid number of channels for a pixel.");

		if(channels <= 2) {

			generated = NONE;
			return NONE;

		}

		OkLch.fromSrgb(source.ur() , source.ug() , source.ub() , lch);
		//a gray has no hue to rotate, so every color would be the same gray
		if(lch[1] < GRAY_CHROMA) {

			generated = NONE;
			return NONE;

		}

		for(int i = 0 ; i < palette.length ; i++) {

			OkLch.toSrgb(lch[0] , lch[1] , lch[2] + offset(i , palette.length) , rgb);
			palette[i].set((byte) rgb[0] , (byte) rgb[1] , (byte) rgb[2] , source.a());

		}

		generated = palette;
		return palette;

	}

	@Override public ColorPixel[] get() {

		return generated;

	}

	/**
	 * Returns the hue offset of color {@code index} of {@code count}: the first half counterclockwise, the rest clockwise, nearest in the
	 * middle.
	 */
	private static float offset(int index , int count) {

		int half = count / 2;
		return index < half ? -(half - index) * HUE_STEP : (index - half + 1) * HUE_STEP;

	}

}
