package cs.csss.cli;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The arguments the command line mode was started with: the general switches, which may appear anywhere a command could, and the
 * commands given on the command line. The general switches are:
 * <ul>
 * 	<li>{@code -cwd FOLDER}: the folder relative paths in commands are resolved against. {@code SpriteStudioCLI.bat} passes the folder it
 * 		was run from, since it runs Sprite Studio from Sprite Studio's own folder.</li>
 * 	<li>{@code -keep-going}: run the remaining commands after one fails.</li>
 * 	<li>{@code -verbose}: commands report more, and {@code -help} gives the full reference. It may also be given in standard input, where
 * 		it applies from its line on.</li>
 * 	<li>{@code -d}: debug mode: Sprite Studio's and STEEL Core's logs are printed to standard output, which otherwise aren't printed.</li>
 * 	<li>{@code -ns} and {@code -mt}: accepted and ignored, since the command line mode never uses Steam or the threaded renderer.</li>
 * </ul>
 */
public final class CliArguments {

	private static final Set<String> GENERAL_SWITCHES = Set.of("-cwd" , "-keep-going" , "-verbose" , "-d" , "-ns" , "-mt");

	/**
	 * Returns whether {@code token} is a general switch.
	 *
	 * @param token a token
	 * @return Whether it is a general switch.
	 */
	public static boolean isGeneralSwitch(String token) {

		return GENERAL_SWITCHES.contains(token);

	}

	/**
	 * Returns the general switches.
	 *
	 * @return Their names.
	 */
	public static Set<String> generalSwitches() {

		return GENERAL_SWITCHES;

	}

	/**
	 * Parses the arguments that followed {@code -cli}.
	 *
	 * @param arguments the arguments after {@code -cli}
	 * @return The parsed arguments.
	 * @throws CliUsageException if they aren't written correctly.
	 */
	public static CliArguments parse(String[] arguments) {

		CliArguments parsed = new CliArguments();
		List<String> tokens = List.of(arguments);
		//SpriteStudioCLI.bat passes -cwd first, so positions are counted from the user's own arguments
		int firstOfUser = tokens.size() >= 2 && tokens.get(0).equals("-cwd") ? 2 : 0;
		parsed.invocations = CommandParser.parse(tokens , i -> "argument " + (i - firstOfUser + 1) , parsed::acceptGeneral);
		return parsed;

	}

	private Path callerFolder = Path.of("").toAbsolutePath();
	private boolean debug = false , keepGoing = false , verbose = false;
	private final List<String> warnings = new ArrayList<>();
	private List<Invocation> invocations = List.of();

	private CliArguments() {}

	private int acceptGeneral(String name , List<String> tokens , int next , String where) {

		switch(name) {

			case "-cwd" -> {

				if(next >= tokens.size()) throw new CliUsageException(where + ": -cwd needs a FOLDER.");
				try {

					callerFolder = Path.of(tokens.get(next)).toAbsolutePath().normalize();

				} catch(InvalidPathException e) {

					throw new CliUsageException(where + ": -cwd's folder isn't a valid path: " + tokens.get(next));

				}

				return 1;

			}

			case "-keep-going" -> keepGoing = true;
			case "-verbose" -> verbose = true;
			case "-d" -> debug = true;
			case "-mt" -> warnings.add("-mt is ignored: the command line mode always renders on the main thread.");
			//Steam is never used in the command line mode, so -ns changes nothing
			default -> {}

		}

		return 0;

	}

	/**
	 * Returns the folder relative paths in commands are resolved against.
	 *
	 * @return The caller's folder.
	 */
	public Path callerFolder() {

		return callerFolder;

	}

	/**
	 * Returns whether {@code -d} was given.
	 *
	 * @return Whether debug mode is on.
	 */
	public boolean debug() {

		return debug;

	}

	/**
	 * Returns whether {@code -verbose} was given on the command line.
	 *
	 * @return Whether the session starts verbose.
	 */
	public boolean verbose() {

		return verbose;

	}

	/**
	 * Returns whether {@code -keep-going} was given.
	 *
	 * @return Whether to keep going after a command fails.
	 */
	public boolean keepGoing() {

		return keepGoing;

	}

	/**
	 * Returns warnings about the arguments, such as an ignored switch.
	 *
	 * @return The warnings.
	 */
	public List<String> warnings() {

		return Collections.unmodifiableList(warnings);

	}

	/**
	 * Returns the commands given on the command line, in order. When there are none, commands are read from standard input.
	 *
	 * @return The commands.
	 */
	public List<Invocation> invocations() {

		return invocations;

	}

}
