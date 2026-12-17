package cs.csss.cli;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Prints {@code -help}. Without {@code -verbose} it is short: the commands by area, or one command's options. With {@code -verbose} it is
 * the full reference, written so an agent can learn the command line mode at run time: a guide to how commands are written and what they
 * print, then for each command what every value means, how it is undone, what it prints, its rules and examples.
 * <p>
 * 	Value words such as {@code ARTBOARD} or {@code COLOR} mean the same in every command, so their meaning is kept once, in the glossary;
 * 	a command says what a word means only where it differs, such as whether {@code X Y} are pixels or a world position. {@link CliCommands}
 * 	checks every word has a meaning.
 * </p>
 */
final class CliHelp {

	private static final int WIDTH = 120;

	/*
	 * What value words mean wherever a command doesn't say otherwise.
	 */
	private static final Map<String , String> GLOSSARY = new LinkedHashMap<>();

	/*
	 * Each general switch: its usage, a summary for the short help, and more for the full reference.
	 */
	private record General(String usage , String summary , String more) {}

	private static final Map<String , General> GENERAL = new LinkedHashMap<>();

	static {

		GLOSSARY.put("NAME" , "A name. Names are matched exactly, case included. Put a name with spaces in double quotes.");
		GLOSSARY.put("NEW_NAME" , "The new name. It must not already be used by another of the same kind.");
		GLOSSARY.put("ARTBOARD" , "An artboard's name, as -info lists it.");
		GLOSSARY.put("ANIMATION" , "An animation's name, as -info lists it.");
		GLOSSARY.put("LAYER" , "A layer's name, as -info lists it for each artboard. Every artboard has the same layers.");
		GLOSSARY.put("LAYER_TYPE" , "A nonvisual layer type's name, as -info lists it.");
		GLOSSARY.put("TAG_TYPE" , "A tag type's name, as -info lists it.");
		GLOSSARY.put("SET" , "A tile set's name, as -info lists it.");
		GLOSSARY.put("ID" , "A tile's permanent ID in its set, as -info lists it. IDs start at 1 and are never reused.");
		GLOSSARY.put("PATH" , "A file's path, absolute or relative to the folder the command line mode was started in.");
		GLOSSARY.put("FOLDER" , "A folder's path, absolute or relative to the folder the command line mode was started in.");
		GLOSSARY.put("COLOR" ,
			"A color: two hexadecimal digits per channel of the project, with or without #. #RRGGBBAA in an RGBA project, #RRGGBB in RGB, " +
			"#GGAA in gray and alpha, #GG in gray. Where the project has alpha it may be left out, which makes the color opaque."
		);
		GLOSSARY.put("N" , "A whole number. Ranges are given with each option.");
		GLOSSARY.put("INDEX" , "A position in a list, counted from 0, in the order -info lists it.");
		GLOSSARY.put("ON|OFF" , "on or off; true, false, yes and no also work.");
		GLOSSARY.put("all" , "The word all.");
		GLOSSARY.put("X" , "Pixels from the artboard's left edge, from 0.");
		GLOSSARY.put("Y" , "Pixels from the artboard's top edge, from 0, growing downward.");
		GLOSSARY.put("W" , "A width in pixels.");
		GLOSSARY.put("H" , "A height in pixels.");
		GLOSSARY.put("TEXT" , "Text, in double quotes if it has spaces.");
		GLOSSARY.put("COMMAND" , "A command's switch, such as -dump, or a general switch, such as -verbose.");

		GENERAL.put("-keep-going" , new General(
			"-keep-going" ,
			"Runs the remaining commands after one fails." ,
			"Without it, the first command that fails stops the session, and the commands after it don't run. With it, every command runs " +
			"and the exit code still says one failed. Give it on the command line, before or among the commands."
		));
		GENERAL.put("-verbose" , new General(
			"-verbose" ,
			"Reports more about each command, and makes -help the full reference with examples." ,
			"Each command is first echoed as \"verbose: <where>: <command>\", showing how its line was split into values and options. " +
			"Before its ok: line comes \"verbose: <command> took N ms; undo steps U, redo steps R; project ...\" with the number of " +
			"artboards, animations and tile sets and the current artboard. A failed command's error is followed, on standard error, by its " +
			"usage, the causes of the problem, a stack trace if the problem wasn't one the command expected (likely a bug worth reporting), " +
			"and where to read more. -verbose -help prints the full reference, and -verbose -help COMMAND one command's full reference. " +
			"On the command line it applies to every command; in standard input it applies from its line on."
		));
		GENERAL.put("-d" , new General(
			"-d" ,
			"Debug mode: prints Sprite Studio's logs to standard output." ,
			"Without -d, logs aren't printed at all, so standard output holds only results and standard error only problems. With it, " +
			"Sprite Studio's and STEEL Core's logs (lines such as \"Version: ...\", \"[STEEL Core Log] ...\" and \"[DEBUG] ...\") are " +
			"printed to standard output among the results; they never start with ok:, error: or verbose:, so results can still be told " +
			"apart. It is for finding faults in Sprite Studio rather than in commands. Give it on the command line."
		));
		GENERAL.put("-cwd" , new General(
			"-cwd FOLDER" ,
			"The folder relative paths are resolved against." ,
			"SpriteStudioCLI.bat passes the folder it was run from, since it runs Sprite Studio from Sprite Studio's own folder, so there " +
			"is rarely a reason to give it yourself. Give it on the command line."
		));
		GENERAL.put("-ns" , new General("-ns" , "Accepted and ignored: the command line mode never uses Steam." , "Kept so the app's switches work here."));
		GENERAL.put("-mt" , new General("-mt" , "Accepted and ignored, with a warning: the command line mode renders on the main thread." , "Kept so the app's switches work here."));

	}

	private CliHelp() {}

	/**
	 * Returns what a value word means for a command: the command's own meaning, else the glossary's, else {@code null}.
	 *
	 * @param command a command
	 * @param word one of its value words
	 * @return The meaning, or {@code null}.
	 */
	static String meaning(CliCommand command , String word) {

		String meaning = command.values().get(word);
		return meaning != null ? meaning : GLOSSARY.get(word);

	}

	/**
	 * Returns a command's whole usage on one line: its values, then its options in brackets, repeatable ones followed by ..., then its
	 * block.
	 *
	 * @param command a command
	 * @return The usage.
	 */
	static String usageLine(CliCommand command) {

		StringBuilder line = new StringBuilder(command.usage());
		for(CliCommand.Option x : command.options().values()) line.append(" [").append(x.usage()).append(']').append(x.repeatable() ? "..." : "");
		if(command.block() != null) {

			line.append(" [").append(command.block().usage());
			for(CliCommand.Option x : command.blockOptions().values()) line.append(" [").append(x.usage()).append(']').append(x.repeatable() ? "..." : "");
			line.append("]...");

		}

		return line.toString();

	}

	/**
	 * Runs {@code -help}.
	 *
	 * @param context the session
	 * @param invocation the {@code -help} command
	 * @return Nothing more for the {@code ok:} line.
	 */
	static String help(CliContext context , Invocation invocation) {

		boolean verbose = context.verbose();
		String about = invocation.value(0);
		if(about == null) {

			overview(context , verbose);
			return null;

		}

		String name = about.startsWith("-") ? about : "-" + about;
		General general = GENERAL.get(name);
		if(general != null) {

			general(context , general , true);
			return null;

		}

		CliCommand command = CliCommands.find(name);
		if(command == null) throw new CliUsageException(about + " isn't a command or a general switch. Run -help for the commands.");
		if(verbose) full(context , command);
		else brief(context , command);
		return null;

	}

	private static void overview(CliContext context , boolean verbose) {

		context.print("COLDSTEEL's Sprite Studio, command line mode");
		context.print("");
		context.print("  SpriteStudioCLI.bat [general switches] COMMAND ... COMMAND ...");
		context.print("  SpriteStudioCLI.bat [general switches] < commands.txt");
		context.print("");
		paragraph(context , "" ,
			"With no commands, commands are read from standard input, one or more per line, until its end or -quit. Lines that start " +
			"with # are comments. Values with spaces go in double quotes. Relative paths are from the folder the command line mode was " +
			"started in. Each command prints \"ok:\" to standard output when it succeeds; errors and warnings go to standard error, and a " +
			"failed command stops the rest unless -keep-going is given."
		);
		context.print("");
		context.print("Exit codes: 0 everything succeeded, 1 a command failed, 2 a command was written wrong, 3 Sprite Studio couldn't start.");

		if(verbose) guide(context);

		context.print("");
		context.print("General switches:");
		for(Map.Entry<String , General> x : GENERAL.entrySet()) {

			if(verbose) general(context , x.getValue() , false);
			else if(!x.getKey().equals("-ns") && !x.getKey().equals("-mt") && !x.getKey().equals("-cwd")) row(context , x.getValue().usage() , x.getValue().summary());

		}

		for(String area : CliCommands.areas()) {

			context.print("");
			context.print(verbose ? "== " + area + " ==" : area + ":");
			for(CliCommand x : CliCommands.all()) if(x.area().equals(area)) {

				if(verbose) {

					context.print("");
					full(context , x);

				} else row(context , x.usage() , x.summary());

			}

		}

		context.print("");
		if(verbose) context.print("Run -verbose -help COMMAND for one command's reference, or -help without -verbose for the short list.");
		else {

			context.print("Run -help COMMAND for a command's options.");
			context.print("Run -verbose -help COMMAND for everything about a command: what each value means, undo, output and examples.");
			context.print("Run -verbose -help for the full reference: a guide to writing commands, then every command in full.");

		}

	}

	/*
	 * The guide at the top of the full reference.
	 */
	private static void guide(CliContext context) {

		section(context , "Writing commands");
		paragraph(context , "  " ,
			"A command is its switch, then its values in order, then its options, each an option switch followed by its values. Options " +
			"may come in any order. Optional values are in brackets in the usage. A command ends where the next command's switch starts, " +
			"so several commands can share a line. A word that starts with - and a letter is a switch if a command, an option of the " +
			"command, or a general switch has that name; anything else, negative numbers included, is a value. A misspelt option ends " +
			"the command and is reported as an unknown command, with the nearest switch suggested. Options marked \"may be given more " +
			"than once\" collect each time they are given. A block, such as -break-apart's -group, starts a group of its own options; " +
			"give it once per group."
		);
		paragraph(context , "  " ,
			"Command-line commands are all checked before any runs. In standard input, each line is checked when it is read and run " +
			"before the next is read."
		);

		section(context , "Positions, sizes and colors");
		paragraph(context , "  " ,
			"Pixel positions on an artboard are measured from its top left, x growing right and y growing down, as in image editors; " +
			"-dump's ruler and row numbers and -find-sprites' boxes use the same positions. Regions are X Y W H: the top left, then the " +
			"width and height. World positions (where artboards and text notes sit, -move-artboard, -note) have y growing upward. Palette " +
			"cells are counted from the palette's bottom left; cells 0 0 and 1 0 hold the checkered background. Each value's meaning is " +
			"given with each command."
		);
		paragraph(context , "  " ,
			"Colors are two hexadecimal digits per channel of the project, with or without #: #RRGGBBAA in an RGBA project, #RRGGBB in " +
			"RGB, #GGAA in gray and alpha, #GG in gray. Where the project has alpha it may be left out, which makes the color opaque. " +
			"-dump always prints colors as #RRGGBBAA."
		);

		section(context , "Names and paths");
		paragraph(context , "  " ,
			"Artboards, layers, animations, palettes, tile sets and the rest are named by their names, matched exactly. -info lists them. " +
			"An imported image's artboard is named after its file with the extension, such as hero.png, as in the app, unless -import-image " +
			"is given -name. A name that matches nothing gets the nearest name suggested in the error. " +
			"Indices count from 0. Relative paths are from the folder the command line mode was started in."
		);

		section(context , "What is printed");
		paragraph(context , "  " ,
			"Standard output: lines a command prints (such as -info, -dump or -help), then \"ok: <command>: <what it did>\" when it " +
			"succeeds, one ok line per command. Standard error: \"error: <where>: <command>: <problem>\" when it fails, where <where> is " +
			"\"argument N\" on the command line or \"line N\" in standard input; \"warning: ...\" for something that didn't stop it; " +
			"and scripts' output and tracebacks. With -verbose, lines starting \"verbose:\" go to standard output for a command that " +
			"succeeds and to standard error after an error. Sprite Studio's own logs are printed only with -d, to standard output."
		);

		section(context , "Errors and exit codes");
		paragraph(context , "  " ,
			"Exit code 0 means every command succeeded, 1 that a command failed, 2 that a command was written wrong (an unknown switch, " +
			"or a missing or bad value), and 3 that Sprite Studio couldn't start (no OpenGL, or its files weren't found). The first " +
			"failure stops the rest unless -keep-going is given. A command that fails checks what it was given before changing anything, " +
			"so it leaves the project as it was, except where its reference says it can stop partway, such as a script run on several " +
			"artboards. -verbose's undo steps show what was done."
		);

		section(context , "Undo");
		paragraph(context , "  " ,
			"Commands make the same changes the app's menus make, so -undo and -redo work as Ctrl+Z and Ctrl+Y do. What the app can't " +
			"undo can't be undone here either; each command's reference says which. -verbose prints the undo and redo steps after " +
			"each command."
		);

		section(context , "Working well");
		paragraph(context , "  - " , "Start with -info to see what a project holds, and -help or -verbose -help COMMAND before using a command.");
		paragraph(context , "  - " , "Load copies of projects, or -save to a new path: -save with no path replaces the file that was loaded.");
		paragraph(context , "  - " ,
			"To understand an image exactly, use -find-sprites for where its sprites are and -dump for the pixels of a small region; " +
			"looking at an exported picture gives the layout but not exact positions."
		);
		paragraph(context , "  - " , "Check the exit code, and read standard error when it isn't 0.");
		paragraph(context , "  - " , "In a live session through standard input, give one command per line so each ok or error line matches a line sent.");

	}

	private static void general(CliContext context , General general , boolean alone) {

		if(alone) {

			context.print(general.usage());
			paragraph(context , "  " , general.summary());
			paragraph(context , "  " , general.more());
			context.print("  A general switch: it may be given anywhere on the command line, and isn't a command.");

		} else {

			row(context , general.usage() , general.summary());
			paragraph(context , "      " , general.more());

		}

	}

	private static void brief(CliContext context , CliCommand command) {

		context.print(command.usage());
		paragraph(context , "  " , command.summary());
		if(command.details() != null) paragraph(context , "  " , command.details());

		if(!command.options().isEmpty()) {

			context.print("Options:");
			for(CliCommand.Option x : command.options().values()) row(context , x.usage() , describe(x));

		}

		if(command.block() != null) {

			context.print("Blocks, each started by " + command.block().usage() + ":");
			row(context , command.block().usage() , command.block().description());
			for(CliCommand.Option x : command.blockOptions().values()) row(context , "  " + x.usage() , describe(x));

		}

		context.print("Run -verbose -help " + command.name() + " for what each value means, undo, output and examples.");

	}

	private static void full(CliContext context , CliCommand command) {

		context.print(command.usage());
		//not wrapped, so it can be read or copied whole
		context.print("  Usage: " + usageLine(command));
		paragraph(context , "  " , command.summary());
		if(command.details() != null) paragraph(context , "  " , command.details());

		List<String> words = command.valueWords();
		if(!words.isEmpty()) {

			context.print("  Values:");
			for(String x : words) {

				String meaning = meaning(command , x);
				row(context , "  " + x , meaning != null ? meaning : "");

			}

		}

		if(!command.options().isEmpty()) {

			context.print("  Options:");
			for(CliCommand.Option x : command.options().values()) row(context , "  " + x.usage() , describe(x));

		}

		if(command.block() != null) {

			context.print("  Blocks, each started by " + command.block().usage() + ", with these options after it:");
			row(context , "  " + command.block().usage() , command.block().description());
			for(CliCommand.Option x : command.blockOptions().values()) row(context , "    " + x.usage() , describe(x));

		}

		paragraph(context , "  Needs: " ,
			!command.needsEngine() ? "Nothing; it works before Sprite Studio starts." :
			!command.needsProject() ? "Sprite Studio started; no project is needed." :
			"An open project: make one with -new-project or open one with -load first."
		);

		paragraph(context , "  Undo: " , command.undo() != null ? command.undo() : "Not stated.");
		paragraph(context , "  Prints: " , command.prints() != null ? command.prints() + " Then its ok: line." : "Only its ok: line, which says what it did.");

		if(!command.notes().isEmpty()) {

			context.print("  Notes:");
			for(String x : command.notes()) paragraph(context , "    - " , x);

		}

		if(!command.examples().isEmpty()) {

			context.print("  Examples:");
			for(CliCommand.Example x : command.examples()) {

				//not wrapped, so it can be copied whole
				context.print("    " + x.line());
				paragraph(context , "        " , x.explanation());

			}

		}

		if(!command.seeAlso().isEmpty()) paragraph(context , "  See also: " , String.join(", " , command.seeAlso()));

	}

	private static String describe(CliCommand.Option option) {

		return option.repeatable() ? option.description() + " May be given more than once." : option.description();

	}

	/*
	 * A usage and its description in two columns, the description wrapped under itself. A usage too long for its column gets a line of its
	 * own.
	 */
	private static void row(CliContext context , String usage , String description) {

		String lead = String.format("  %-34s " , usage);
		if(lead.length() > 37) {

			context.print("  " + usage);
			lead = " ".repeat(37);

		}

		paragraph(context , lead , description);

	}

	private static void section(CliContext context , String title) {

		context.print("");
		context.print(title + ":");

	}

	/*
	 * Prints text wrapped to the width, the first line after the lead and the rest indented as far as the lead is long.
	 */
	private static void paragraph(CliContext context , String lead , String text) {

		String indent = " ".repeat(lead.length());
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder(lead);
		for(String word : text.split(" ")) {

			if(word.isEmpty()) continue;
			boolean atStart = line.length() == (lines.isEmpty() ? lead.length() : indent.length());
			if(!atStart && line.length() + 1 + word.length() > WIDTH) {

				lines.add(line.toString());
				line = new StringBuilder(indent);
				atStart = true;

			}

			if(!atStart) line.append(' ');
			line.append(word);

		}

		lines.add(line.toString());
		for(String x : lines) context.print(x);

	}

}
