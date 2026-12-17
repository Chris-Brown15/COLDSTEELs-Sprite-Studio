package cs.csss.cli;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

import cs.csss.editor.ScriptApi;

/**
 * Every command of the command line mode, by switch. Each area of Sprite Studio registers its commands from its own class; the help lists
 * them by area in the order they were registered.
 */
public final class CliCommands {

	private static final LinkedHashMap<String , CliCommand> COMMANDS = new LinkedHashMap<>();
	private static final List<String> AREAS = new ArrayList<>();

	static {

		SessionCommands.register();
		ProjectCommands.register();
		ArtboardCommands.register();
		LayerCommands.register();
		InspectCommands.register();
		ScriptCommands.register();
		TextCommands.register();
		AnimationCommands.register();
		LayoutCommands.register();
		BreakApartCommands.register();
		PaletteCommands.register();
		NVQCommands.register();
		TileSetCommands.register();
		ExportCommands.register();
		checkNames();
		CliReference.describe();
		checkReference();

	}

	private CliCommands() {}

	/**
	 * Adds a command. Area classes call this while registering.
	 *
	 * @param area the area of Sprite Studio the command belongs to, which groups it in the help
	 * @param name the command's switch
	 * @param valueNames the names of the values that follow the switch, one word each, optional ones in brackets
	 * @param summary one line saying what the command does
	 * @return The command, to add options and the action to.
	 */
	static CliCommand add(String area , String name , String valueNames , String summary) {

		if(COMMANDS.containsKey(name)) throw new IllegalStateException(name + " is registered twice.");
		CliCommand command = new CliCommand(area , name , valueNames , summary);
		COMMANDS.put(name , command);
		if(!AREAS.contains(area)) AREAS.add(area);
		return command;

	}

	/**
	 * Returns the command with the given switch.
	 *
	 * @param name a switch
	 * @return The command, or {@code null} if no command has that switch.
	 */
	public static CliCommand find(String name) {

		return COMMANDS.get(name);

	}

	/**
	 * Returns every command, in the order they were registered.
	 *
	 * @return The commands.
	 */
	public static Collection<CliCommand> all() {

		return Collections.unmodifiableCollection(COMMANDS.values());

	}

	/**
	 * Returns the areas of the commands, in the order they were registered.
	 *
	 * @return The areas.
	 */
	public static List<String> areas() {

		return Collections.unmodifiableList(AREAS);

	}

	/*
	 * The parser tells commands from options by name, so an option named like a command or a general switch would be read wrongly.
	 */
	/*
	 * Every command's full reference is complete: it says how it is undone and gives an example, each value word has a meaning, the
	 * related commands exist, and each example parses and uses the command. A gap is a mistake in the code, so it stops the program at
	 * once rather than leaving an agent without an answer.
	 */
	private static void checkReference() {

		for(CliCommand x : COMMANDS.values()) {

			if(x.undo() == null) throw new IllegalStateException(x.name() + "'s reference doesn't say how it is undone.");
			if(x.examples().isEmpty()) throw new IllegalStateException(x.name() + "'s reference has no example.");
			for(String y : x.valueWords()) if(CliHelp.meaning(x , y) == null) throw new IllegalStateException(x.name() + "'s value " + y + " has no meaning in the reference or the glossary.");
			for(String y : x.values().keySet()) if(!x.valueWords().contains(y)) throw new IllegalStateException(x.name() + "'s reference explains " + y + ", which it doesn't take.");
			for(String y : x.seeAlso()) if(!COMMANDS.containsKey(y)) throw new IllegalStateException(x.name() + "'s reference names " + y + ", which isn't a command.");

			for(CliCommand.Example y : x.examples()) {

				List<Invocation> parsed;
				try {

					parsed = CommandParser.parse(ScriptApi.splitArguments(y.line()) , _ -> "example" , (name , _ , _ , _) -> {

						throw new CliUsageException(name + " is a general switch.");

					});

				} catch(CliUsageException e) {

					throw new IllegalStateException(x.name() + "'s example \"" + y.line() + "\" doesn't parse: " + e.getMessage() , e);

				}

				if(parsed.stream().noneMatch(z -> z.command() == x)) throw new IllegalStateException(x.name() + "'s example \"" + y.line() + "\" doesn't use it.");

			}

		}

	}

	private static void checkNames() {

		for(CliCommand x : COMMANDS.values()) {

			List<String> switches = new ArrayList<>(x.options().keySet());
			switches.addAll(x.blockOptions().keySet());
			if(x.block() != null) switches.add(x.block().name());
			for(String y : switches) if(COMMANDS.containsKey(y) || CliArguments.isGeneralSwitch(y)) {

				throw new IllegalStateException(x.name() + "'s option " + y + " is also a command or a general switch.");

			}

			if(x.action() == null) throw new IllegalStateException(x.name() + " has no action.");

		}

	}

}
