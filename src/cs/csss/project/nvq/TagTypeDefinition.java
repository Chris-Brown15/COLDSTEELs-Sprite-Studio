package cs.csss.project.nvq;

import java.util.Objects;

import net.steelsoftworks.nvq.PayloadKind;

/**
 * A kind of tag that artboards can carry, and what its payload holds (NVQ spec §5.3).
 */
public class TagTypeDefinition {

	private final String name;
	private final PayloadKind payloadKind;
	private final boolean hasRange;
	private final int min , max;
	private final NVQEnumeration enumeration;

	/**
	 * Creates a tag type. {@link NonVisualSchema} checks it.
	 *
	 * @param name its name, unique among tag types
	 * @param payloadKind what its payload holds
	 * @param hasRange whether an {@code INTEGER} payload is limited to {@code [min , max]}
	 * @param min smallest payload, if limited
	 * @param max largest payload, if limited
	 * @param enumeration the enumeration a {@code NAMED} payload comes from, otherwise {@code null}
	 */
	public TagTypeDefinition(String name , PayloadKind payloadKind , boolean hasRange , int min , int max , NVQEnumeration enumeration) {

		this.name = Objects.requireNonNull(name);
		this.payloadKind = Objects.requireNonNull(payloadKind);
		this.hasRange = payloadKind == PayloadKind.INTEGER && hasRange;
		this.min = this.hasRange ? min : 0;
		this.max = this.hasRange ? max : 0;
		this.enumeration = payloadKind == PayloadKind.NAMED ? Objects.requireNonNull(enumeration) : null;

	}

	/**
	 * Returns whether a tag of this type may carry {@code payload}.
	 *
	 * @param payload a payload
	 * @return Whether it is allowed.
	 */
	public boolean accepts(long payload) {

		return switch(payloadKind) {
			case NONE -> payload == 0;
			case INTEGER -> hasRange ? payload >= min && payload <= max : payload >= Integer.MIN_VALUE && payload <= Integer.MAX_VALUE;
			case NAMED -> payload >= Integer.MIN_VALUE && payload <= Integer.MAX_VALUE;
		};

	}

	/**
	 * Returns how a payload of this type reads, such as {@code muzzle} or {@code 3}.
	 *
	 * @param payload a payload
	 * @return The payload as text; empty for a type with no payload.
	 */
	public String payloadText(int payload) {

		if(payloadKind == PayloadKind.NONE) return "";
		if(payloadKind == PayloadKind.NAMED) {

			String valueName = enumeration.nameOf(payload);
			if(valueName != null) return valueName;

		}

		return Integer.toString(payload);

	}

	/** @return The tag type's name. */
	public String name() {

		return name;

	}

	/** @return What its payload holds. */
	public PayloadKind payloadKind() {

		return payloadKind;

	}

	/** @return Whether an {@code INTEGER} payload is limited to a range. */
	public boolean hasRange() {

		return hasRange;

	}

	/** @return Smallest payload, if limited. */
	public int min() {

		return min;

	}

	/** @return Largest payload, if limited. */
	public int max() {

		return max;

	}

	/** @return The enumeration a {@code NAMED} payload comes from, otherwise {@code null}. */
	public NVQEnumeration enumeration() {

		return enumeration;

	}

	@Override public String toString() {

		return name;

	}

}
