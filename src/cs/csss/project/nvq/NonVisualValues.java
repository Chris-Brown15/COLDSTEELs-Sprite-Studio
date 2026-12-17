package cs.csss.project.nvq;

import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;

/**
 * Converts between nonvisual values and the palette cells that store them. A nonvisual layer stores each texel as a lookup into its layer
 * type's data palette, like a visual layer stores colors, and each data palette cell holds the 32 bit pattern of one value as four bytes,
 * least significant first. Brushes, undo and copying therefore move values exactly as they move colors.
 */
public final class NonVisualValues {

	private NonVisualValues() {}

	/**
	 * Returns the palette cell contents for {@code value}.
	 *
	 * @param value a value that fits in 32 bits, signed or unsigned
	 * @return The four bytes of its 32 bit pattern.
	 */
	public static ChannelBuffer encode(long value) {

		int bits = (int) value;
		return new ChannelBuffer((byte) bits , (byte) (bits >>> 8) , (byte) (bits >>> 16) , (byte) (bits >>> 24));

	}

	/**
	 * Writes the palette cell contents for {@code value} into an existing buffer, without allocating.
	 *
	 * @param value a value that fits in 32 bits, signed or unsigned
	 * @param destination buffer to write the four bytes into
	 * @return {@code destination}.
	 */
	public static ChannelBuffer encode(long value , ChannelBuffer destination) {

		int bits = (int) value;
		destination.set((byte) bits , (byte) (bits >>> 8) , (byte) (bits >>> 16) , (byte) (bits >>> 24));
		return destination;

	}

	/**
	 * Returns the 32 bit pattern stored in a palette cell.
	 *
	 * @param cell a data palette cell's contents
	 * @return Its bits.
	 */
	public static int bits(ColorPixel cell) {

		return (cell.r() & 0xff) | (cell.g() & 0xff) << 8 | (cell.b() & 0xff) << 16 | (cell.a() & 0xff) << 24;

	}

	/**
	 * Returns the value stored in a palette cell.
	 *
	 * @param cell a data palette cell's contents
	 * @param signed whether the layer type's values are signed
	 * @return The value.
	 */
	public static long decode(ColorPixel cell , boolean signed) {

		int bits = bits(cell);
		return signed ? bits : Integer.toUnsignedLong(bits);

	}

	/**
	 * Returns a distinct color for a number, packed as {@code 0xRRGGBB}, for values and bits that have no color of their own. Neighboring
	 * numbers get hues far apart.
	 *
	 * @param number any number
	 * @return A saturated, light color.
	 */
	public static int hashedColor(long number) {

		//golden ratio steps spread consecutive numbers around the hue circle
		double hue = (number * 0.6180339887498949) % 1.0;
		if(hue < 0) hue += 1.0;
		return hsvToRGB(hue , 0.65 , 0.95);

	}

	/**
	 * Converts a color from hue, saturation and value, each from 0 to 1, to {@code 0xRRGGBB}.
	 *
	 * @param hue hue, from 0 to 1
	 * @param saturation saturation, from 0 to 1
	 * @param value value, from 0 to 1
	 * @return The color.
	 */
	public static int hsvToRGB(double hue , double saturation , double value) {

		double h = hue * 6.0;
		int sector = (int) Math.floor(h) % 6;
		double f = h - Math.floor(h);
		double p = value * (1 - saturation) , q = value * (1 - f * saturation) , t = value * (1 - (1 - f) * saturation);
		double r , g , b;
		switch(sector) {

			case 0 -> {

				r = value;
				g = t;
				b = p;

			}

			case 1 -> {

				r = q;
				g = value;
				b = p;

			}

			case 2 -> {

				r = p;
				g = value;
				b = t;

			}

			case 3 -> {

				r = p;
				g = q;
				b = value;

			}

			case 4 -> {

				r = t;
				g = p;
				b = value;

			}

			default -> {

				r = value;
				g = p;
				b = q;

			}

		}

		return (int) Math.round(r * 255) << 16 | (int) Math.round(g * 255) << 8 | (int) Math.round(b * 255);

	}

}
