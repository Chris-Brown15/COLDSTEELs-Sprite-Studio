/**
 * 
 */
package cs.csss.editor.palette;

import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * The color harmonies of the given color: its complement, then split complements, triad, square and the hues between, in that order. Colors are rotated in {@link OkLch}, keeping their lightness and chroma. Grays have no hue, so this palette is empty for
 * them and for gray projects.
 */
public final class ComplementaryPalette extends ColorPalette {

	//hue rotations in degrees: complement, split complements, triad, square, then the rest of the circle in 30 degree steps
	private static final float[] OFFSETS = {180 , 150 , 210 , 120 , 240 , 90 , 270 , 60 , 300 , 30 , 330};

	//colors with less chroma than this are grays
	private static final float GRAY_CHROMA = 0.02f;
	private static final ChannelBuffer[] NONE = new ChannelBuffer[0];

	private ChannelBuffer[] palette;
	//the colors last generated, which are none for gray projects
	private volatile ChannelBuffer[] generated = NONE;

	private final float[] lch = new float[3];
	private final int[] rgb = new int[3];

	/**
	 * Creates a Harmonies palette.
	 *
	 * @param initialValueScale number of colors to generate
	 */
	public ComplementaryPalette(int initialValueScale) {

		super("Harmonies" , initialValueScale);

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

			OkLch.toSrgb(lch[0] , lch[1] , lch[2] + OFFSETS[i % OFFSETS.length] , rgb);
			palette[i].set((byte) rgb[0] , (byte) rgb[1] , (byte) rgb[2] , source.a());

		}

		generated = palette;
		return palette;

	}

	@Override public ColorPixel[] get() {

		return generated;

	}

}
