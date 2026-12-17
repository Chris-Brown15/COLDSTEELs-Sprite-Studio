package cs.csss.project;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.ChannelBuffer;
import cs.csss.engine.ColorPixel;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualValues;
import net.steelsoftworks.nvq.LayerKind;

/**
 * A layer type: the kind of values a nonvisual layer holds (NVQ spec §5.2). Every artboard has one nonvisual layer of each layer type.
 *
 * <p>
 * 	A layer type owns two palettes. Its <b>data palette</b> stores each distinct value once, as {@link NonVisualValues} encodes it, and its
 * 	layers' pixels are lookups into it, exactly as visual pixels are lookups into the visual palette. Its <b>display palette</b> holds, at
 * 	the same cell, the color the value is drawn with, which the data palette {@link ArtboardPalette#displayed() displays} with. The two
 * 	background cells of the display palette are transparent, so empty texels draw nothing.
 * </p>
 *
 * <p>
 * 	The kind, bit width and signedness are fixed once a layer type exists. Names and colors can change.
 * </p>
 */
public class NonVisualLayerPrototype {

	/**
	 * A named bit of a {@code FLAGS} layer type.
	 *
	 * @param bit the bit, below the layer type's bit width
	 * @param name its name
	 * @param color the color texels with only this bit are drawn with, as {@code 0xRRGGBB}
	 */
	public record FlagBit(int bit , String name , int color) {

		/**
		 * Checks the bit's name.
		 */
		public FlagBit {

			Objects.requireNonNull(name);

		}

	}

	/**
	 * The overlay opacity of new layer types.
	 */
	public static final float DEFAULT_OPACITY = 0.6f;

	/**
	 * The widest a layer type's values can be, in bits.
	 */
	public static final int MAX_BIT_WIDTH = 32;

	private final String name;
	private final LayerKind kind;
	private final int bitWidth;
	private final boolean signed;
	private final NVQEnumeration enumeration;
	private List<FlagBit> bits = List.of();
	private boolean hasRange;
	private long min , max;
	private int lowColor = 0x2050ff , highColor = 0xff5020;
	private float opacity = DEFAULT_OPACITY;

	final ArtboardPalette data , display;
	private final ChannelBuffer displayCell = new ChannelBuffer();

	private NonVisualLayerPrototype(String name , LayerKind kind , int bitWidth , boolean signed , NVQEnumeration enumeration) {

		this.name = Objects.requireNonNull(name);
		this.kind = Objects.requireNonNull(kind);
		this.bitWidth = bitWidth;
		this.signed = kind == LayerKind.SCALAR && signed;
		this.enumeration = enumeration;
		data = new ArtboardPalette(4);
		display = new ArtboardPalette(4);

	}

	/**
	 * Creates an {@code ENUMERATED} layer type. Call {@link #initialize()} before using it.
	 *
	 * @param name its name, unique among layer types
	 * @param bitWidth 1 to 32; every value of {@code enumeration} must fit
	 * @param enumeration the enumeration its values come from
	 * @return The layer type.
	 */
	public static NonVisualLayerPrototype enumerated(String name , int bitWidth , NVQEnumeration enumeration) {

		return new NonVisualLayerPrototype(name , LayerKind.ENUMERATED , bitWidth , false , Objects.requireNonNull(enumeration));

	}

	/**
	 * Creates a {@code FLAGS} layer type. Call {@link #initialize()} before using it.
	 *
	 * @param name its name, unique among layer types
	 * @param bitWidth 1 to 32
	 * @param bits the bits it names, each below {@code bitWidth}
	 * @return The layer type.
	 */
	public static NonVisualLayerPrototype flags(String name , int bitWidth , List<FlagBit> bits) {

		NonVisualLayerPrototype type = new NonVisualLayerPrototype(name , LayerKind.FLAGS , bitWidth , false , null);
		type.bits(bits);
		return type;

	}

	/**
	 * Creates a {@code SCALAR} layer type. Call {@link #initialize()} before using it.
	 *
	 * @param name its name, unique among layer types
	 * @param bitWidth 1 to 32
	 * @param signed whether its values are signed
	 * @param hasRange whether its values are limited to {@code [min , max]}
	 * @param min smallest value, if limited
	 * @param max largest value, if limited
	 * @return The layer type.
	 */
	public static NonVisualLayerPrototype scalar(String name , int bitWidth , boolean signed , boolean hasRange , long min , long max) {

		NonVisualLayerPrototype type = new NonVisualLayerPrototype(name , LayerKind.SCALAR , bitWidth , signed , null);
		type.range(hasRange , min , max);
		return type;

	}

	/**
	 * Creates this layer type's palettes on the GPU.
	 */
	@RenderThreadOnly public void initialize() {

		data.initialize();
		display.initialize();
		//empty texels point at the background cells, which draw nothing over the art
		ChannelBuffer clear = new ChannelBuffer((byte) 0 , (byte) 0 , (byte) 0 , (byte) 0);
		display.put(0 , 0 , clear);
		display.put(1 , 0 , clear);
		data.displayPalette = display;
		data.layout(new ArtboardPalette.CellLayout() {

			@Override public void appended(ArtboardPalette palette , int slot , ColorPixel color) {

				writeDisplayCell(slot , NonVisualValues.decode(color , signed));
				display.uploadRegion(slot % display.width() , slot / display.width() , 1 , 1);

			}

			@Override public void popped(ArtboardPalette palette , int slot) {

				display.clearCell(slot % display.width() , slot / display.width());
				display.uploadRegion(slot % display.width() , slot / display.width() , 1 , 1);

			}

		});

	}

	/**
	 * Frees this layer type's palettes.
	 */
	@RenderThreadOnly public void shutDown() {

		if(!data.isFreed()) data.shutDown();
		if(!display.isFreed()) display.shutDown();

	}

	/**
	 * Returns the smallest value a texel of this layer type may hold.
	 *
	 * @return Smallest allowed value.
	 */
	public long min() {

		return hasRange ? min : lowest();

	}

	/**
	 * Returns the largest value a texel of this layer type may hold.
	 *
	 * @return Largest allowed value.
	 */
	public long max() {

		return hasRange ? max : highest();

	}

	/**
	 * Returns the smallest value the bit width and signedness allow, whatever the range.
	 *
	 * @return Smallest value of the encoding.
	 */
	public long lowest() {

		return signed ? -(1L << (bitWidth - 1)) : 0;

	}

	/**
	 * Returns the largest value the bit width and signedness allow, whatever the range.
	 *
	 * @return Largest value of the encoding.
	 */
	public long highest() {

		return signed ? (1L << (bitWidth - 1)) - 1 : (1L << bitWidth) - 1;

	}

	/**
	 * Returns whether a texel of this layer type may hold {@code value}. Flags texels can't be 0, since a texel with no flags is empty.
	 *
	 * @param value a value
	 * @return Whether {@code value} is allowed.
	 */
	public boolean accepts(long value) {

		if(value < min() || value > max()) return false;
		return kind != LayerKind.FLAGS || value != 0;

	}

	/**
	 * Returns the color {@code value} is drawn with, as {@code 0xRRGGBB}.
	 *
	 * <ul>
	 * 	<li>Enumerated: the value's color in the enumeration, or a color made from the value if it isn't named.</li>
	 * 	<li>Flags: the average of the colors of the set bits; unnamed bits get a color made from the bit.</li>
	 * 	<li>Scalar: a blend from the low color at the smallest value to the high color at the largest.</li>
	 * </ul>
	 *
	 * @param value a value
	 * @return Its color.
	 */
	public int displayColor(long value) {

		switch(kind) {

			case ENUMERATED:
				return enumeration.colorOf(value);
			case FLAGS:
				int r = 0 , g = 0 , b = 0 , count = 0;
				for(int bit = 0 ; bit < bitWidth ; bit++) if((value >>> bit & 1) != 0) {

					int color = bitColor(bit);
					r += color >>> 16 & 0xff;
					g += color >>> 8 & 0xff;
					b += color & 0xff;
					count++;

				}

				return count == 0 ? 0 : (r / count) << 16 | (g / count) << 8 | (b / count);
			default:
				double span = (double) max() - min();
				double t = span <= 0 ? 0 : Math.clamp((value - min()) / span , 0 , 1);
				return blend(lowColor , highColor , t);

		}

	}

	private int bitColor(int bit) {

		for(FlagBit x : bits) if(x.bit == bit) return x.color;
		return NonVisualValues.hashedColor(bit);

	}

	private static int blend(int from , int to , double t) {

		int r = (int) Math.round((from >>> 16 & 0xff) + ((to >>> 16 & 0xff) - (from >>> 16 & 0xff)) * t);
		int g = (int) Math.round((from >>> 8 & 0xff) + ((to >>> 8 & 0xff) - (from >>> 8 & 0xff)) * t);
		int b = (int) Math.round((from & 0xff) + ((to & 0xff) - (from & 0xff)) * t);
		return r << 16 | g << 8 | b;

	}

	/**
	 * Returns how {@code value} reads: its name in the enumeration, the names of its set bits joined with {@code |}, or the number.
	 *
	 * @param value a value
	 * @return The value as text.
	 */
	public String valueText(long value) {

		return appendValueText(new StringBuilder() , value).toString();

	}

	/**
	 * Appends how {@code value} reads to {@code text}, as {@link #valueText(long)} gives it, without allocating, for text laid out every
	 * frame.
	 *
	 * @param text where to append
	 * @param value a value
	 * @return {@code text}.
	 */
	public StringBuilder appendValueText(StringBuilder text , long value) {

		switch(kind) {

			case ENUMERATED:
				String valueName = enumeration.nameOf(value);
				if(valueName != null) text.append(valueName).append(" (").append(value).append(')');
				else text.append(value);
				return text;
			case FLAGS:
				int start = text.length();
				for(int bit = 0 ; bit < bitWidth ; bit++) if((value >>> bit & 1) != 0) {

					if(text.length() > start) text.append('|');
					String bitName = bitName(bit);
					if(bitName != null) text.append(bitName);
					else text.append("bit ").append(bit);

				}

				return text;
			default:
				return text.append(value);

		}

	}

	/**
	 * Writes the display color of every value in the data palette again, after a color, a name or the opacity changed.
	 */
	@RenderThreadOnly public void refreshDisplay() {

		for(int slot = data.occupiedCells().nextSetBit(2) ; slot >= 0 ; slot = data.occupiedCells().nextSetBit(slot + 1)) {

			writeDisplayCell(slot , NonVisualValues.decode(data.get(slot % data.width() , slot / data.width()) , signed));

		}

		display.uploadRegion(0 , 0 , display.width() , display.height());

	}

	private void writeDisplayCell(int slot , long value) {

		int color = displayColor(value);
		displayCell.set((byte) (color >>> 16) , (byte) (color >>> 8) , (byte) color , (byte) Math.round(opacity * 255));
		display.putCell(slot % display.width() , slot / display.width() , displayCell);

	}

	/**
	 * Returns the number of texels of all artboards of {@code project} holding values outside {@code [min , max]}, used to refuse a range
	 * that existing data doesn't fit.
	 *
	 * @param project the project this layer type belongs to
	 * @param min smallest value of a proposed range
	 * @param max largest value of a proposed range
	 * @return Number of texels outside the range.
	 */
	public int countValuesOutside(CSSSProject project , long min , long max) {

		//values are stored once in the data palette, so checking its cells is enough to know whether any texel could hold one
		boolean any = false;
		for(int slot = data.occupiedCells().nextSetBit(2) ; slot >= 0 && !any ; slot = data.occupiedCells().nextSetBit(slot + 1)) {

			long value = NonVisualValues.decode(data.get(slot % data.width() , slot / data.width()) , signed);
			any = value < min || value > max;

		}

		if(!any) return 0;
		int[] count = {0};
		project.forEachNonShallowCopiedArtboard(artboard -> {

			NonVisualLayer layer = artboard.getNonVisualLayer(this);
			if(layer == null) return;
			layer.forEachModification(pixel -> {

				long value = NonVisualValues.decode(data.get(pixel.lookupX , pixel.lookupY) , signed);
				if(value < min || value > max) count[0]++;

			});

		});

		return count[0];

	}

	/** @return The layer type's name. */
	public String name() {

		return name;

	}

	/** @return How its values are read. */
	public LayerKind kind() {

		return kind;

	}

	/** @return Its bit width, from 1 to 32. */
	public int bitWidth() {

		return bitWidth;

	}

	/** @return Whether its values are signed; only {@code SCALAR} layer types can be. */
	public boolean signed() {

		return signed;

	}

	/** @return The enumeration an {@code ENUMERATED} layer type uses, otherwise {@code null}. */
	public NVQEnumeration enumeration() {

		return enumeration;

	}

	/** @return The named bits of a {@code FLAGS} layer type, in increasing bit order. */
	public List<FlagBit> bits() {

		return Collections.unmodifiableList(bits);

	}

	/**
	 * Replaces the named bits. Callers check that bits are below the bit width and that bits and names are unique.
	 *
	 * @param bits new named bits, in any order
	 */
	public void bits(List<FlagBit> bits) {

		List<FlagBit> sorted = new ArrayList<>(bits);
		sorted.sort((a , b) -> Integer.compare(a.bit , b.bit));
		this.bits = List.copyOf(sorted);

	}

	/**
	 * Returns the name of a bit, or {@code null} if it has none.
	 *
	 * @param bit a bit
	 * @return Its name, or {@code null}.
	 */
	public String bitName(int bit) {

		for(FlagBit x : bits) if(x.bit == bit) return x.name;
		return null;

	}

	/** @return Whether a {@code SCALAR} layer type's values are limited to a declared range. */
	public boolean hasRange() {

		return hasRange;

	}

	/**
	 * Sets the declared range of a {@code SCALAR} layer type. Callers check that the range fits the bit width, and that every stored value
	 * lies in it.
	 *
	 * @param hasRange whether values are limited
	 * @param min smallest value, if limited
	 * @param max largest value, if limited
	 */
	public void range(boolean hasRange , long min , long max) {

		this.hasRange = kind == LayerKind.SCALAR && hasRange;
		this.min = this.hasRange ? min : 0;
		this.max = this.hasRange ? max : 0;

	}

	/** @return The color a {@code SCALAR} layer type's smallest value is drawn with, as {@code 0xRRGGBB}. */
	public int lowColor() {

		return lowColor;

	}

	/** @return The color a {@code SCALAR} layer type's largest value is drawn with, as {@code 0xRRGGBB}. */
	public int highColor() {

		return highColor;

	}

	/**
	 * Sets the colors a {@code SCALAR} layer type's values blend between. Call {@link #refreshDisplay()} afterward.
	 *
	 * @param low color of the smallest value, as {@code 0xRRGGBB}
	 * @param high color of the largest value, as {@code 0xRRGGBB}
	 */
	public void gradient(int low , int high) {

		lowColor = low & 0xffffff;
		highColor = high & 0xffffff;

	}

	/** @return How opaque values are drawn over the art, from 0 to 1. */
	public float opacity() {

		return opacity;

	}

	/**
	 * Sets how opaque values are drawn over the art. Call {@link #refreshDisplay()} afterward.
	 *
	 * @param opacity from 0 to 1
	 */
	public void opacity(float opacity) {

		this.opacity = Math.clamp(opacity , 0f , 1f);

	}

	/**
	 * Returns the palette this layer type's values are stored in.
	 *
	 * @return The data palette.
	 */
	public ArtboardPalette dataPalette() {

		return data;

	}

	/**
	 * Returns a short description, such as {@code Hits: flags, 4 bits}.
	 *
	 * @return UI friendly description of this layer type.
	 */
	public String UIString() {

		StringBuilder text = new StringBuilder(name).append(": ");
		switch(kind) {

			case ENUMERATED -> text.append(enumeration.name());
			case FLAGS -> text.append("flags");
			case SCALAR -> text.append(signed ? "signed" : "unsigned");

		}

		return text.append(", ").append(bitWidth).append(bitWidth == 1 ? " bit" : " bits").toString();

	}

}
