package cs.csss.editor.palette;

/**
 * Conversions between 8 bit sRGB and OKLCH, the cylindrical form of Bjorn Ottosson's OKLab. OKLab is perceptually uniform: equal steps in
 * lightness look equal, and changing hue keeps lightness and colorfulness, which simple RGB math doesn't. The built in palettes generate
 * their colors in it.
 *
 * <p>
 * 	L is lightness from 0 (black) to 1 (white), C is chroma (0 is gray, sRGB colors reach about 0.32), and h is hue in degrees.
 * </p>
 */
public final class OkLch {

	private OkLch() {}

	/**
	 * Converts an sRGB color to OKLCH.
	 *
	 * @param r red, 0 to 255
	 * @param g green, 0 to 255
	 * @param b blue, 0 to 255
	 * @param lch destination for lightness, chroma and hue in degrees
	 */
	public static void fromSrgb(int r , int g , int b , float[] lch) {

		double lr = toLinear(r / 255.0) , lg = toLinear(g / 255.0) , lb = toLinear(b / 255.0);

		double l = Math.cbrt(0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb);
		double m = Math.cbrt(0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb);
		double s = Math.cbrt(0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb);

		double L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s;
		double A = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s;
		double B = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;

		lch[0] = (float) L;
		lch[1] = (float) Math.sqrt(A * A + B * B);
		lch[2] = (float) wrapHue(Math.toDegrees(Math.atan2(B , A)));

	}

	/**
	 * Converts an OKLCH color to sRGB. A color sRGB can't show keeps its lightness and hue and loses chroma until it fits.
	 *
	 * @param L lightness, 0 to 1
	 * @param C chroma, 0 or more
	 * @param h hue in degrees
	 * @param rgb destination for red, green and blue, each 0 to 255
	 */
	public static void toSrgb(float L , float C , float h , int[] rgb) {

		L = Math.max(0f , Math.min(1f , L));
		C = Math.max(0f , C);

		double[] linear = new double[3];
		if(!toLinearSrgb(L , C , h , linear)) {

			//binary search for the most chroma that is still in gamut
			double low = 0 , high = C;
			for(int i = 0 ; i < 16 ; i++) {

				double mid = (low + high) / 2;
				if(toLinearSrgb(L , mid , h , linear)) low = mid;
				else high = mid;

			}

			toLinearSrgb(L , low , h , linear);

		}

		for(int i = 0 ; i < 3 ; i++) rgb[i] = (int) Math.round(Math.max(0 , Math.min(1 , toGamma(linear[i]))) * 255);

	}

	/**
	 * Returns {@code hue} moved toward {@code target} by up to {@code degrees}, the short way around.
	 *
	 * @param hue a hue in degrees
	 * @param target the hue to move toward, in degrees
	 * @param degrees most to move, in degrees
	 * @return The moved hue, from 0 to 360.
	 */
	public static float shiftToward(float hue , float target , float degrees) {

		double difference = wrapHue(target - hue + 180) - 180;
		double moved = Math.copySign(Math.min(Math.abs(difference) , degrees) , difference);
		return (float) wrapHue(hue + moved);

	}

	/**
	 * Returns {@code hue} in degrees wrapped to 0 up to 360.
	 *
	 * @param hue a hue in degrees
	 * @return The same hue from 0 to 360.
	 */
	public static double wrapHue(double hue) {

		hue %= 360;
		return hue < 0 ? hue + 360 : hue;

	}

	//returns whether the color is in the sRGB gamut, writing it as linear sRGB either way
	private static boolean toLinearSrgb(double L , double C , double h , double[] linear) {

		double radians = Math.toRadians(h);
		double A = C * Math.cos(radians) , B = C * Math.sin(radians);

		double l = L + 0.3963377774 * A + 0.2158037573 * B;
		double m = L - 0.1055613458 * A - 0.0638541728 * B;
		double s = L - 0.0894841775 * A - 1.2914855480 * B;
		l = l * l * l;
		m = m * m * m;
		s = s * s * s;

		linear[0] = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s;
		linear[1] = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s;
		linear[2] = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s;

		final double epsilon = 1e-4;
		for(double x : linear) if(x < -epsilon || x > 1 + epsilon) return false;
		return true;

	}

	private static double toLinear(double c) {

		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055 , 2.4);

	}

	private static double toGamma(double c) {

		return c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(c , 1 / 2.4) - 0.055;

	}

}
