/**
 * 
 */
package cs.csss.editor.palette;

import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * A ramp of shades of the given color, darkest first, with the given color in the middle, or nearer an end when it's too dark or light
 * for shades on that side. It's made the way pixel artists make ramps: each
 * step changes lightness evenly in {@link OkLch}, darker shades shift their hue toward a cool blue and lighter ones toward a warm yellow, and
 * the ends lose a little chroma. Grays keep their hue, and gray projects get a plain lightness ramp.
 */
public final class MonochromaticPalette extends ColorPalette {

	//most lightness between neighboring shades, the most hue shift and the chroma lost at the ends of the ramp
	private static final float LIGHTNESS_STEP = 0.09f , HUE_SHIFT = 20f , CHROMA_LOSS = 0.2f;
	//the hues highlights and shadows shift toward
	private static final float WARM_HUE = 70f , COOL_HUE = 265f;
	//colors with less chroma than this are grays, whose hue means nothing and isn't shifted
	private static final float GRAY_CHROMA = 0.02f;
	//the darkest and lightest the ramp goes
	private static final float MIN_LIGHTNESS = 0.06f , MAX_LIGHTNESS = 0.98f;
	//the least lightness between shades for them to look different; a side with less room gives its shades to the other
	private static final float MIN_STEP = 0.04f;

	protected volatile ChannelBuffer[] palette;

	private final float[] lch = new float[3];
	private final int[] rgb = new int[3];

	/**
	 * Creates a shades palette.
	 *
	 * @param valueScale number of shades, including the given color
	 */
	public MonochromaticPalette(int valueScale) {

		super("Shades" , valueScale);

	}

	@Override public synchronized ChannelBuffer[] generate(ColorPixel source, int channels) {

		if(channels < 1 || channels > 4) throw new IllegalArgumentException(channels + " is not a valid number of channels for a pixel.");

		//gray projects keep their gray in red and their alpha in green
		boolean gray = channels <= 2;
		if(gray) OkLch.fromSrgb(source.ur() , source.ur() , source.ur() , lch);
		else OkLch.fromSrgb(source.ur() , source.ug() , source.ub() , lch);

		float lightness = lch[0] , chroma = gray ? 0 : lch[1] , hue = lch[2];
		boolean neutral = chroma < GRAY_CHROMA;

		int count = palette.length , middle = count / 2;
		int darker = middle , lighter = count - 1 - middle;
		float darkRoom = Math.max(lightness - MIN_LIGHTNESS , 0f) , lightRoom = Math.max(MAX_LIGHTNESS - lightness , 0f);
		//near black or white, shades that would look the same go to the other side
		while(darker > 0 && darkRoom / darker < MIN_STEP && lightRoom / (lighter + 1) >= MIN_STEP) {

			darker--;
			lighter++;

		}

		while(lighter > 0 && lightRoom / lighter < MIN_STEP && darkRoom / (darker + 1) >= MIN_STEP) {

			lighter--;
			darker++;

		}

		middle = darker;
		//steps shrink when the color is near black or white so the ramp still fits
		float darkStep = darker == 0 ? 0 : Math.min(LIGHTNESS_STEP , darkRoom / darker);
		float lightStep = lighter == 0 ? 0 : Math.min(LIGHTNESS_STEP , lightRoom / lighter);

		for(int i = 0 ; i < count ; i++) {

			int step = i - middle;
			if(step == 0) {

				palette[i].set(source.r() , source.g() , source.b() , source.a());
				continue;

			}

			//how far toward the end of its side of the ramp this shade is, from 0 to 1
			float distance = step < 0 ? (float) -step / darker : (float) step / lighter;
			float shadeLightness = lightness + step * (step < 0 ? darkStep : lightStep);
			float shadeChroma = chroma * (1 - CHROMA_LOSS * distance);
			float shadeHue = neutral ? hue : OkLch.shiftToward(hue , step < 0 ? COOL_HUE : WARM_HUE , HUE_SHIFT * distance);

			OkLch.toSrgb(shadeLightness , shadeChroma , shadeHue , rgb);
			if(gray) palette[i].set((byte) rgb[0] , source.g() , source.b() , source.a());
			else palette[i].set((byte) rgb[0] , (byte) rgb[1] , (byte) rgb[2] , source.a());

		}

		return palette;

	}

	@Override public void setValueScale(int valueScale) {

		super.defaultSetValueScale(valueScale);
	 	ChannelBuffer[] newPalette = new ChannelBuffer[valueScale];
	 	synchronized(this) {

	 		this.palette = resizePalette(palette, newPalette, () -> new ChannelBuffer());

	 	}

	}

	@Override public ChannelBuffer[] get() {

		return palette;

	}

}
