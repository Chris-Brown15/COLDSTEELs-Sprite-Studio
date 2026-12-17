package cs.csss.cli;

import static cs.csss.cli.CliContext.quote;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cs.csss.editor.event.AddTagEvent;
import cs.csss.editor.event.ApplyNonVisualValueEvent;
import cs.csss.editor.event.RemoveTagEvent;
import cs.csss.editor.event.SetOriginEvent;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import cs.csss.project.nvq.FrameData;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.TagTypeDefinition;
import net.steelsoftworks.nvq.LayerKind;
import net.steelsoftworks.nvq.PayloadKind;

/**
 * Commands for nonvisual data: defining enumerations, layer types and tag types, giving every texel with art a value, setting origins and
 * tagging frames. Painting values by hand isn't available, since there is nothing to draw with. Definitions are checked as the app's
 * dialogues check them, and like the app's, they can't be undone.
 */
final class NVQCommands {

	private static final String AREA = "Nonvisual data";

	//NVQ raws have 24 fractional bits
	private static final double RAW_ONE = 1 << 24;

	private NVQCommands() {}

	static void register() {

		CliCommands.add(AREA , "-new-enumeration" , "NAME" , "Defines an enumeration: named values for enumerated layers and named tags.")
			.repeatable("-entry" , "VALUE NAME COLOR" , "A value, its name and the color it is shown in, as #RRGGBB.")
			.run(NVQCommands::newEnumeration);

		CliCommands.add(AREA , "-new-layer-type" , "NAME KIND" , "Defines a nonvisual layer type, which every artboard gets a layer of; KIND is enumerated, flags or scalar.")
			.option("-bits" , "N" , "How many bits a value has. Required.")
			.option("-enumeration" , "NAME" , "An enumerated layer's enumeration.")
			.repeatable("-flag" , "BIT NAME COLOR" , "A named bit of a flags layer, and the color it is shown in, as #RRGGBB.")
			.option("-signed" , "" , "A scalar layer's values may be negative.")
			.option("-range" , "MIN MAX" , "Limits a scalar layer's values.")
			.run(NVQCommands::newLayerType);

		CliCommands.add(AREA , "-new-tag-type" , "NAME KIND" , "Defines a tag type, which frames are tagged with; KIND is none, integer or named.")
			.option("-range" , "MIN MAX" , "Limits an integer payload.")
			.option("-enumeration" , "NAME" , "The enumeration a named payload comes from.")
			.run(NVQCommands::newTagType);

		CliCommands.add(AREA , "-apply-value" , "LAYER_TYPE VALUE" , "Gives a value to every texel that has art, on every artboard, in one layer type's layers.")
			.option("-replace" , "" , "Texels that already hold a value get this one; otherwise they keep theirs, and flags are added to them.")
			.option("-include-hidden" , "" , "Pixels of hidden visual layers count as art.")
			.details(
				"VALUE is a number, an entry's name for an enumerated layer, or bit names joined by + for a flags layer, such as head+body. " +
				"All artboards change in one undo step."
			)
			.run(NVQCommands::applyValue);

		CliCommands.add(AREA , "-set-origin" , "ARTBOARD X Y" , "Sets an artboard's origin, X and Y texels from its top left; fractions are allowed.")
			.run(NVQCommands::setOrigin);

		CliCommands.add(AREA , "-add-tag" , "ARTBOARD TAG_TYPE [PAYLOAD]" , "Tags an artboard's frame; PAYLOAD is a number, or an entry's name for a named tag.")
			.run(NVQCommands::addTag);

		CliCommands.add(AREA , "-remove-tag" , "ARTBOARD INDEX" , "Removes a tag from an artboard's frame, by its index in -info.")
			.run((context , invocation) -> {

				Artboard artboard = context.artboard(invocation.value(0));
				FrameData frame = artboard.frameData();
				if(frame.tags().isEmpty()) throw new CliException(quote(artboard.name) + " has no tags.");
				int index = invocation.integer(1 , "INDEX" , 0 , frame.tags().size() - 1);
				String text = frame.tags().get(index).text();
				context.push(new RemoveTagEvent(frame , index));
				return "removed " + text + " from " + quote(artboard.name);

			});

	}

	private static String newEnumeration(CliContext context , Invocation invocation) {

		NonVisualSchema schema = context.project().nonVisualSchema();
		String name = invocation.value(0);
		List<NVQEnumeration.Entry> entries = new ArrayList<>();
		for(List<String> x : invocation.occurrences("-entry")) entries.add(new NVQEnumeration.Entry(
			Switches.integer(x.get(0) , "-entry's VALUE" , Integer.MIN_VALUE , Integer.MAX_VALUE) ,
			x.get(1) ,
			rgb(x.get(2) , "-entry's COLOR")
		));

		String problem = schema.enumerationProblem(name , entries , null);
		if(problem != null) throw new CliException(problem);
		schema.addEnumeration(new NVQEnumeration(name , entries));
		return "defined " + quote(name) + " with " + entries.size() + " entr" + (entries.size() == 1 ? "y" : "ies");

	}

	private static String newLayerType(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		NonVisualSchema schema = project.nonVisualSchema();
		String name = invocation.value(0);
		LayerKind kind = switch(invocation.value(1).toLowerCase(Locale.ROOT)) {

			case "enumerated" -> LayerKind.ENUMERATED;
			case "flags" -> LayerKind.FLAGS;
			case "scalar" -> LayerKind.SCALAR;
			default -> throw new CliUsageException("KIND must be enumerated, flags or scalar, not \"" + invocation.value(1) + "\".");

		};

		if(!invocation.has("-bits")) throw new CliUsageException("give -bits N, how many bits a value has.");
		int bits = invocation.optionInteger("-bits" , 1 , 64 , 1);
		NVQEnumeration enumeration = invocation.has("-enumeration") ? enumeration(schema , invocation.option("-enumeration")) : null;
		boolean signed = invocation.has("-signed") , hasRange = invocation.has("-range");
		long min = 0 , max = 0;
		if(hasRange) {

			min = parseLong(invocation.optionValues("-range").get(0) , "-range's MIN");
			max = parseLong(invocation.optionValues("-range").get(1) , "-range's MAX");

		}

		List<FlagBit> flagBits = new ArrayList<>();
		for(List<String> x : invocation.occurrences("-flag")) flagBits.add(new FlagBit(
			Switches.integer(x.get(0) , "-flag's BIT" , 0 , 63) ,
			x.get(1) ,
			rgb(x.get(2) , "-flag's COLOR")
		));

		if(kind != LayerKind.ENUMERATED && enumeration != null) throw new CliUsageException("-enumeration is for enumerated layer types.");
		if(kind != LayerKind.FLAGS && !flagBits.isEmpty()) throw new CliUsageException("-flag is for flags layer types.");
		if(kind != LayerKind.SCALAR && (signed || hasRange)) throw new CliUsageException("-signed and -range are for scalar layer types.");

		String problem = schema.layerTypeProblem(name , kind , bits , signed , enumeration , flagBits , hasRange , min , max);
		if(problem != null) throw new CliException(problem);

		long finalMin = min , finalMax = max;
		NonVisualLayerPrototype type = switch(kind) {

			case ENUMERATED -> NonVisualLayerPrototype.enumerated(name , bits , enumeration);
			case FLAGS -> NonVisualLayerPrototype.flags(name , bits , flagBits);
			case SCALAR -> NonVisualLayerPrototype.scalar(name , bits , signed , hasRange , finalMin , finalMax);

		};

		//gives every artboard a layer of the type, as the app's dialogue does
		context.render(() -> project.addLayerType(type));
		return "defined " + quote(name) + ", which every artboard now has a layer of";

	}

	private static String newTagType(CliContext context , Invocation invocation) {

		NonVisualSchema schema = context.project().nonVisualSchema();
		String name = invocation.value(0);
		PayloadKind kind = switch(invocation.value(1).toLowerCase(Locale.ROOT)) {

			case "none" -> PayloadKind.NONE;
			case "integer" -> PayloadKind.INTEGER;
			case "named" -> PayloadKind.NAMED;
			default -> throw new CliUsageException("KIND must be none, integer or named, not \"" + invocation.value(1) + "\".");

		};

		boolean hasRange = invocation.has("-range");
		int min = 0 , max = 0;
		if(hasRange) {

			min = Switches.integer(invocation.optionValues("-range").get(0) , "-range's MIN" , Integer.MIN_VALUE , Integer.MAX_VALUE);
			max = Switches.integer(invocation.optionValues("-range").get(1) , "-range's MAX" , Integer.MIN_VALUE , Integer.MAX_VALUE);

		}

		NVQEnumeration enumeration = invocation.has("-enumeration") ? enumeration(schema , invocation.option("-enumeration")) : null;
		if(kind != PayloadKind.INTEGER && hasRange) throw new CliUsageException("-range is for integer tag types.");
		if(kind != PayloadKind.NAMED && enumeration != null) throw new CliUsageException("-enumeration is for named tag types.");

		String problem = schema.tagTypeProblem(name , kind , hasRange , min , max , enumeration);
		if(problem != null) throw new CliException(problem);
		schema.addTagType(new TagTypeDefinition(name , kind , hasRange , min , max , enumeration));
		return "defined " + quote(name);

	}

	private static String applyValue(CliContext context , Invocation invocation) {

		CSSSProject project = context.project();
		NonVisualLayerPrototype type = layerType(project.nonVisualSchema() , invocation.value(0));
		long value = layerValue(type , invocation.value(1));
		ApplyNonVisualValueEvent event = new ApplyNonVisualValueEvent(project , type , value , invocation.has("-replace") , invocation.has("-include-hidden"));
		context.push(event);
		return "gave " + event.texelsChanged() + " texels of " + quote(type.name()) + " the value " + type.valueText(value);

	}

	private static String setOrigin(CliContext context , Invocation invocation) {

		Artboard artboard = context.artboard(invocation.value(0));
		double x = parseDouble(invocation.value(1) , "X") , y = parseDouble(invocation.value(2) , "Y");
		if(x < 0 || x > artboard.width() || y < 0 || y > artboard.height()) {

			throw new CliUsageException("the origin must be on " + quote(artboard.name) + ": X from 0 to " + artboard.width() + ", Y from 0 to " + artboard.height() + ".");

		}

		//origins are kept from the artboard's bottom left
		long rawX = Math.round(x * RAW_ONE) , rawY = Math.round((artboard.height() - y) * RAW_ONE);
		context.push(new SetOriginEvent(artboard.frameData() , rawX , rawY));
		return quote(artboard.name) + "'s origin is " + invocation.value(1) + " " + invocation.value(2);

	}

	private static String addTag(CliContext context , Invocation invocation) {

		Artboard artboard = context.artboard(invocation.value(0));
		TagTypeDefinition type = tagType(context.project().nonVisualSchema() , invocation.value(1));
		String given = invocation.value(2);
		int payload = 0;
		switch(type.payloadKind()) {

			case NONE -> {

				if(given != null) throw new CliUsageException(quote(type.name()) + " tags carry no payload.");

			}

			case INTEGER -> payload = Switches.integer(given , "PAYLOAD" , Integer.MIN_VALUE , Integer.MAX_VALUE);
			case NAMED -> payload = (int) named(type.enumeration() , given , "PAYLOAD");

		}

		if(!type.accepts(payload)) throw new CliException(quote(type.name()) + " doesn't accept the payload " + given + ".");
		FrameData.Tag tag = new FrameData.Tag(type , payload);
		context.push(new AddTagEvent(artboard.frameData() , tag));
		return "tagged " + quote(artboard.name) + " " + tag.text();

	}

	/*
	 * A value for a layer type: a number, an entry's name for an enumerated type, or bit names and numbers joined by + for a flags type.
	 */
	private static long layerValue(NonVisualLayerPrototype type , String text) {

		long value = switch(type.kind()) {

			case ENUMERATED -> named(type.enumeration() , text , "VALUE");
			case SCALAR -> parseLong(text , "VALUE");
			case FLAGS -> {

				long bits = 0;
				for(String part : text.split("\\+")) {

					String name = part.strip();
					FlagBit named = null;
					for(FlagBit x : type.bits()) if(x.name().equals(name)) named = x;
					bits |= named != null ? 1L << named.bit() : parseLong(name , "VALUE");

				}

				yield bits;

			}

		};

		if(!type.accepts(value)) throw new CliException(quote(type.name()) + " doesn't accept " + text + "; its values are from " + type.lowest() + " to " + type.highest() + ".");
		return value;

	}

	private static long named(NVQEnumeration enumeration , String text , String what) {

		if(text == null) throw new CliUsageException(what + " is missing.");
		for(NVQEnumeration.Entry x : enumeration.entries()) if(x.name().equals(text)) return x.value();
		try {

			return Long.parseLong(text.strip());

		} catch(NumberFormatException e) {

			throw new CliUsageException(what + " must be an entry of " + quote(enumeration.name()) + " or a number, not \"" + text + "\".");

		}

	}

	/**
	 * Returns the layer type named {@code name}.
	 *
	 * @param schema the project's nonvisual schema
	 * @param name a layer type's name
	 * @return The layer type.
	 * @throws CliException if no layer type has that name.
	 */
	static NonVisualLayerPrototype layerType(NonVisualSchema schema , String name) {

		for(NonVisualLayerPrototype x : schema.layerTypes()) if(x.name().equals(name)) return x;
		throw CliContext.notFound("no nonvisual layer type is named " + quote(name) , name , schema.layerTypes().stream().map(NonVisualLayerPrototype::name).toList());

	}

	private static TagTypeDefinition tagType(NonVisualSchema schema , String name) {

		for(TagTypeDefinition x : schema.tagTypes()) if(x.name().equals(name)) return x;
		throw CliContext.notFound("no tag type is named " + quote(name) , name , schema.tagTypes().stream().map(TagTypeDefinition::name).toList());

	}

	private static NVQEnumeration enumeration(NonVisualSchema schema , String name) {

		for(NVQEnumeration x : schema.enumerations()) if(x.name().equals(name)) return x;
		throw CliContext.notFound("no enumeration is named " + quote(name) , name , schema.enumerations().stream().map(NVQEnumeration::name).toList());

	}

	/**
	 * Parses a color written as {@code #RRGGBB}, as the nonvisual definitions keep it.
	 *
	 * @param text the text of a value
	 * @param what what the value is, for the message
	 * @return The color as {@code 0xRRGGBB}.
	 */
	static int rgb(String text , String what) {

		byte[] color = Switches.color(text , what , 3);
		return (color[0] & 0xff) << 16 | (color[1] & 0xff) << 8 | color[2] & 0xff;

	}

	private static long parseLong(String text , String what) {

		try {

			return Long.parseLong(text.strip());

		} catch(NumberFormatException e) {

			throw new CliUsageException(what + " must be a whole number, not \"" + text + "\".");

		}

	}

	private static double parseDouble(String text , String what) {

		try {

			double value = Double.parseDouble(text.strip());
			if(!Double.isFinite(value)) throw new NumberFormatException();
			return value;

		} catch(NumberFormatException e) {

			throw new CliUsageException(what + " must be a number, not \"" + text + "\".");

		}

	}

}
