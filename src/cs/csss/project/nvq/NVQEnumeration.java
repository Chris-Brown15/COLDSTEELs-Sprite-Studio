package cs.csss.project.nvq;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A named list of values, each with a name and a display color (NVQ spec §5.1). Enumerated layer types take their values from one, and
 * named tag types take their payloads from one. Values and names are each unique within an enumeration.
 */
public class NVQEnumeration {

	/**
	 * One value of an enumeration.
	 *
	 * @param value the value
	 * @param name its name
	 * @param color the color it's drawn with on artboards, as {@code 0xRRGGBB}
	 */
	public record Entry(int value , String name , int color) {

		/**
		 * Checks the entry's name.
		 */
		public Entry {

			Objects.requireNonNull(name);

		}

	}

	private final String name;
	private List<Entry> entries;

	/**
	 * Creates an enumeration. {@link NonVisualSchema} checks its entries.
	 *
	 * @param name its name, unique among enumerations
	 * @param entries its values
	 */
	public NVQEnumeration(String name , List<Entry> entries) {

		this.name = Objects.requireNonNull(name);
		this.entries = List.copyOf(entries);

	}

	/**
	 * Returns this enumeration's name.
	 *
	 * @return Name of this enumeration.
	 */
	public String name() {

		return name;

	}

	/**
	 * Returns the values of this enumeration, in order.
	 *
	 * @return An unmodifiable list of entries.
	 */
	public List<Entry> entries() {

		return Collections.unmodifiableList(entries);

	}

	/**
	 * Replaces the values of this enumeration. {@link NonVisualSchema#editEnumeration} checks the new values first.
	 *
	 * @param entries new values
	 */
	void entries(List<Entry> entries) {

		this.entries = List.copyOf(entries);

	}

	/**
	 * Returns the name of a value, or {@code null} if this enumeration doesn't name it.
	 *
	 * @param value a value
	 * @return Its name, or {@code null}.
	 */
	public String nameOf(long value) {

		for(Entry x : entries) if(x.value == value) return x.name;
		return null;

	}

	/**
	 * Returns the color a value is drawn with: its entry's color, or a color made from the value if this enumeration doesn't name it.
	 *
	 * @param value a value
	 * @return Its color, as {@code 0xRRGGBB}.
	 */
	public int colorOf(long value) {

		for(Entry x : entries) if(x.value == value) return x.color;
		return NonVisualValues.hashedColor(value);

	}

	/**
	 * Returns whether every value of this enumeration is in {@code [min , max]}.
	 *
	 * @param min smallest allowed value
	 * @param max largest allowed value
	 * @return Whether every value fits.
	 */
	public boolean fits(long min , long max) {

		for(Entry x : entries) if(x.value < min || x.value > max) return false;
		return true;

	}

	@Override public String toString() {

		return name;

	}

}
