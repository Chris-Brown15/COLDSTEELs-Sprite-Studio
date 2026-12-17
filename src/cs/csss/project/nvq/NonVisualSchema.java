package cs.csss.project.nvq;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import net.steelsoftworks.nvq.LayerKind;
import net.steelsoftworks.nvq.PayloadKind;

/**
 * The definitions a project's nonvisual data follows: its enumerations, layer types and tag types (NVQ spec §5). Names are unique within
 * each list, and the {@code …Problem} methods check proposed definitions the same way an NVQ writer would, so the editor never holds data
 * that can't be saved or exported. Each returns a message describing the first problem, or {@code null} if there is none.
 */
public class NonVisualSchema {

	//layer types are added on the render thread while the UI reads the lists, so a read never sees a change part way through
	private final List<NVQEnumeration> enumerations = new CopyOnWriteArrayList<>();
	private final List<NonVisualLayerPrototype> layerTypes = new CopyOnWriteArrayList<>();
	private final List<TagTypeDefinition> tagTypes = new CopyOnWriteArrayList<>();
	//counts changes to the definitions, so previews built from them know when to rebuild
	private volatile int version;

	/**
	 * Returns a number that changes whenever a definition is added, removed or edited, including edits made to a layer type directly and
	 * reported with {@link #changed()}.
	 *
	 * @return The schema's version.
	 */
	public int version() {

		return version;

	}

	/**
	 * Records that a definition was edited in a way that changes the NVQ data, such as a layer type's bit names or range. Changes made
	 * through this schema's own methods are recorded already.
	 */
	public void changed() {

		version++;

	}

	/** @return The enumerations, in the order they were added. */
	public List<NVQEnumeration> enumerations() {

		return Collections.unmodifiableList(enumerations);

	}

	/** @return The layer types, in the order they were added. */
	public List<NonVisualLayerPrototype> layerTypes() {

		return Collections.unmodifiableList(layerTypes);

	}

	/** @return The tag types, in the order they were added. */
	public List<TagTypeDefinition> tagTypes() {

		return Collections.unmodifiableList(tagTypes);

	}

	/**
	 * Adds an enumeration, which {@link #enumerationProblem} must have accepted.
	 *
	 * @param enumeration an enumeration
	 */
	public void addEnumeration(NVQEnumeration enumeration) {

		enumerations.add(enumeration);
		changed();

	}

	/**
	 * Adds a layer type, which {@link #layerTypeProblem} must have accepted. The project adds its layers to the artboards.
	 *
	 * @param layerType a layer type
	 */
	public void addLayerType(NonVisualLayerPrototype layerType) {

		layerTypes.add(layerType);
		changed();

	}

	/**
	 * Adds a tag type, which {@link #tagTypeProblem} must have accepted.
	 *
	 * @param tagType a tag type
	 */
	public void addTagType(TagTypeDefinition tagType) {

		tagTypes.add(tagType);
		changed();

	}

	/**
	 * Removes an enumeration, if no layer type or tag type uses it.
	 *
	 * @param enumeration an enumeration
	 * @return Whether it was removed.
	 */
	public boolean removeEnumeration(NVQEnumeration enumeration) {

		if(usersOf(enumeration) != null) return false;
		changed();
		return enumerations.remove(enumeration);

	}

	/**
	 * Removes a layer type from the schema. The project removes its layers from the artboards.
	 *
	 * @param layerType a layer type
	 */
	public void removeLayerType(NonVisualLayerPrototype layerType) {

		layerTypes.remove(layerType);
		changed();

	}

	/**
	 * Removes a tag type from the schema. The project removes its tags from the artboards.
	 *
	 * @param tagType a tag type
	 */
	public void removeTagType(TagTypeDefinition tagType) {

		tagTypes.remove(tagType);
		changed();

	}

	/**
	 * Returns the name of a layer type or tag type that uses {@code enumeration}, or {@code null} if none does.
	 *
	 * @param enumeration an enumeration
	 * @return The name of something using it, or {@code null}.
	 */
	public String usersOf(NVQEnumeration enumeration) {

		for(NonVisualLayerPrototype x : layerTypes) if(x.enumeration() == enumeration) return "layer type " + x.name();
		for(TagTypeDefinition x : tagTypes) if(x.enumeration() == enumeration) return "tag type " + x.name();
		return null;

	}

	/**
	 * Replaces an enumeration's values, which {@link #enumerationProblem} must have accepted. Call each layer type's
	 * {@link NonVisualLayerPrototype#refreshDisplay() refreshDisplay} afterward, since colors may have changed.
	 *
	 * @param enumeration an enumeration of this schema
	 * @param entries its new values
	 */
	public void editEnumeration(NVQEnumeration enumeration , List<NVQEnumeration.Entry> entries) {

		enumeration.entries(entries);
		changed();

	}

	/** @return The enumeration with this name, or {@code null}. */
	public NVQEnumeration enumeration(String name) {

		for(NVQEnumeration x : enumerations) if(x.name().equals(name)) return x;
		return null;

	}

	/** @return The layer type with this name, or {@code null}. */
	public NonVisualLayerPrototype layerType(String name) {

		for(NonVisualLayerPrototype x : layerTypes) if(x.name().equals(name)) return x;
		return null;

	}

	/** @return The tag type with this name, or {@code null}. */
	public TagTypeDefinition tagType(String name) {

		for(TagTypeDefinition x : tagTypes) if(x.name().equals(name)) return x;
		return null;

	}

	/**
	 * Checks a proposed enumeration, new or edited.
	 *
	 * @param name its name
	 * @param entries its values
	 * @param editing the enumeration being edited, or {@code null} for a new one
	 * @return The first problem, or {@code null}.
	 */
	public String enumerationProblem(String name , List<NVQEnumeration.Entry> entries , NVQEnumeration editing) {

		String problem = nameProblem(name);
		if(problem != null) return problem;
		NVQEnumeration existing = enumeration(name);
		if(existing != null && existing != editing) return "Another enumeration is named " + name + ".";

		Set<Integer> values = new HashSet<>();
		Set<String> names = new HashSet<>();
		for(NVQEnumeration.Entry x : entries) {

			problem = nameProblem(x.name());
			if(problem != null) return "Value " + x.value() + ": " + problem;
			if(!values.add(x.value())) return "Value " + x.value() + " is listed twice.";
			if(!names.add(x.name())) return "Two values are named " + x.name() + ".";

		}

		if(editing != null) for(NonVisualLayerPrototype x : layerTypes) if(x.enumeration() == editing) {

			for(NVQEnumeration.Entry entry : entries) if(entry.value() < 0 || entry.value() > x.highest()) {

				return "Layer type " + x.name() + " is " + x.bitWidth() + " bits wide, so it can't hold value " + entry.value() + ".";

			}

		}

		return null;

	}

	/**
	 * Checks a proposed layer type.
	 *
	 * @param name its name
	 * @param kind its kind
	 * @param bitWidth its bit width
	 * @param signed whether a scalar layer type is signed
	 * @param enumeration the enumeration of an enumerated layer type
	 * @param bits the named bits of a flags layer type
	 * @param hasRange whether a scalar layer type declares a range
	 * @param min smallest value, if it does
	 * @param max largest value, if it does
	 * @return The first problem, or {@code null}.
	 */
	public String layerTypeProblem(
		String name ,
		LayerKind kind ,
		int bitWidth ,
		boolean signed ,
		NVQEnumeration enumeration ,
		List<FlagBit> bits ,
		boolean hasRange ,
		long min ,
		long max
	) {

		String problem = nameProblem(name);
		if(problem != null) return problem;
		if(layerType(name) != null) return "Another layer type is named " + name + ".";
		if(bitWidth < 1 || bitWidth > NonVisualLayerPrototype.MAX_BIT_WIDTH) return "The bit width must be 1 to 32.";

		switch(kind) {

			case ENUMERATED:
				if(enumeration == null) return "Choose an enumeration.";
				if(!enumeration.fits(0 , (1L << bitWidth) - 1)) return "Enumeration " + enumeration.name() + " has values " + bitWidth + " bits can't hold.";
				break;
			case FLAGS:
				problem = bitsProblem(bitWidth , bits);
				if(problem != null) return problem;
				break;
			case SCALAR:
				long lowest = signed ? -(1L << (bitWidth - 1)) : 0 , highest = signed ? (1L << (bitWidth - 1)) - 1 : (1L << bitWidth) - 1;
				if(hasRange && (min < lowest || max > highest)) return "The range must fit in " + bitWidth + (signed ? " signed" : " unsigned") + " bits.";
				if(hasRange && min > max) return "The range's minimum is above its maximum.";
				break;

		}

		return null;

	}

	/**
	 * Checks the named bits of a flags layer type.
	 *
	 * @param bitWidth the layer type's bit width
	 * @param bits proposed named bits
	 * @return The first problem, or {@code null}.
	 */
	public static String bitsProblem(int bitWidth , List<FlagBit> bits) {

		Set<Integer> seenBits = new HashSet<>();
		Set<String> seenNames = new HashSet<>();
		for(FlagBit x : bits) {

			if(x.bit() < 0 || x.bit() >= bitWidth) return "Bit " + x.bit() + " is past the bit width.";
			String problem = nameProblem(x.name());
			if(problem != null) return "Bit " + x.bit() + ": " + problem;
			if(!seenBits.add(x.bit())) return "Bit " + x.bit() + " is named twice.";
			if(!seenNames.add(x.name())) return "Two bits are named " + x.name() + ".";

		}

		return null;

	}

	/**
	 * Checks a proposed tag type.
	 *
	 * @param name its name
	 * @param kind what its payload holds
	 * @param hasRange whether an integer payload is limited
	 * @param min smallest payload, if limited
	 * @param max largest payload, if limited
	 * @param enumeration the enumeration of a named payload
	 * @return The first problem, or {@code null}.
	 */
	public String tagTypeProblem(String name , PayloadKind kind , boolean hasRange , int min , int max , NVQEnumeration enumeration) {

		String problem = nameProblem(name);
		if(problem != null) return problem;
		if(tagType(name) != null) return "Another tag type is named " + name + ".";
		if(kind == PayloadKind.INTEGER && hasRange && min > max) return "The range's minimum is above its maximum.";
		if(kind == PayloadKind.NAMED && enumeration == null) return "Choose an enumeration.";
		return null;

	}

	/**
	 * Checks a name: it must not be empty, and must be valid Unicode under the format's length limit.
	 *
	 * @param name a proposed name
	 * @return The problem, or {@code null}.
	 */
	public static String nameProblem(String name) {

		if(name == null || name.isBlank()) return "A name is required.";
		for(int i = 0 ; i < name.length() ; i++) {

			char c = name.charAt(i);
			if(Character.isHighSurrogate(c) && (i + 1 == name.length() || !Character.isLowSurrogate(name.charAt(++i)))) return "The name isn't valid text.";
			if(Character.isLowSurrogate(c)) return "The name isn't valid text.";

		}

		if(name.length() > 1000) return "The name is too long.";
		return null;

	}

}
