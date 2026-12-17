package cs.csss.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A command of the command line mode: its switch, the values that follow it, its option switches, and what it does. Commands are made with
 * {@link CliCommands#add(String, String, String, String) CliCommands.add} and these methods, which return the command so they chain.
 * <p>
 * 	Value names are written as they appear in the help, one word per value: {@code "W H"} is two values and {@code "[PATH]"} an optional
 * 	one. A command may also have a block, an option that may be given many times and starts a group of its own options, as Break Apart's
 * 	{@code -group} does. Option and block names must not be command names.
 * </p>
 * <p>
 * 	The rest is for {@code -verbose -help}, the full reference agents read: what each value word means where the glossary in
 * 	{@link CliHelp} doesn't say, whether and how the command can be undone, what it prints, notes, examples and related commands. Every
 * 	command must say how it is undone and give an example; {@link CliCommands} checks this, and that the examples parse.
 * </p>
 */
public final class CliCommand {

	/**
	 * What a command does.
	 */
	@FunctionalInterface public interface Action {

		/**
		 * Does the command.
		 *
		 * @param context the session's state and helpers
		 * @param invocation the values and options the command was given
		 * @return What was done, printed after {@code ok:}, or {@code null} for nothing more.
		 * @throws CliException if the command can't be done.
		 */
		String run(CliContext context , Invocation invocation);

	}

	/**
	 * An example of a command for the full help: a line as it would be typed, and what it does.
	 *
	 * @param line the command, with its values and options
	 * @param explanation what it does
	 */
	public record Example(String line , String explanation) {}

	/**
	 * An option switch of a command or of its block.
	 *
	 * @param name the switch, such as {@code -name}
	 * @param valueNames the names of its values, one word each, or {@code ""} for none
	 * @param arity how many values follow it
	 * @param repeatable whether it may be given more than once
	 * @param description what it does, for the help
	 */
	public record Option(String name , String valueNames , int arity , boolean repeatable , String description) {

		/**
		 * Returns the option as the help shows it.
		 *
		 * @return The usage of the option.
		 */
		public String usage() {

			return valueNames.isEmpty() ? name : name + " " + valueNames;

		}

	}

	private final String area , name , valueNames , summary;
	private final int minValues , maxValues;
	private final LinkedHashMap<String , Option> options = new LinkedHashMap<>() , blockOptions = new LinkedHashMap<>();
	private Option block = null;
	private boolean needsProject = true , needsEngine = true , valuesMayBeCommands = false;
	private String details = null , undo = null , prints = null;
	private Action action = null;
	private final LinkedHashMap<String , String> values = new LinkedHashMap<>();
	private final List<String> notes = new ArrayList<>() , seeAlso = new ArrayList<>();
	private final List<Example> examples = new ArrayList<>();

	CliCommand(String area , String name , String valueNames , String summary) {

		this.area = Objects.requireNonNull(area);
		this.name = Objects.requireNonNull(name);
		this.valueNames = Objects.requireNonNull(valueNames);
		this.summary = Objects.requireNonNull(summary);

		int required = 0 , all = 0;
		for(String x : words(valueNames)) {

			all++;
			if(!x.startsWith("[")) required++;

		}

		minValues = required;
		maxValues = all;

	}

	/**
	 * Adds an option that may be given once.
	 *
	 * @param option the switch
	 * @param valueNames the names of its values, or {@code ""} for a flag
	 * @param description what it does
	 * @return This command.
	 */
	public CliCommand option(String option , String valueNames , String description) {

		options.put(option , new Option(option , valueNames , words(valueNames).length , false , description));
		return this;

	}

	/**
	 * Adds an option that may be given any number of times.
	 *
	 * @param option the switch
	 * @param valueNames the names of its values
	 * @param description what it does
	 * @return This command.
	 */
	public CliCommand repeatable(String option , String valueNames , String description) {

		options.put(option , new Option(option , valueNames , words(valueNames).length , true , description));
		return this;

	}

	/**
	 * Gives this command a block: an option that may be given many times, each starting a group of the block's own options.
	 *
	 * @param opener the switch that starts a block
	 * @param valueNames the names of the values that follow the opener, or {@code ""}
	 * @param description what a block is
	 * @return This command.
	 */
	public CliCommand block(String opener , String valueNames , String description) {

		block = new Option(opener , valueNames , words(valueNames).length , true , description);
		return this;

	}

	/**
	 * Adds an option to this command's block that may be given once per block.
	 *
	 * @param option the switch
	 * @param valueNames the names of its values, or {@code ""} for a flag
	 * @param description what it does
	 * @return This command.
	 */
	public CliCommand blockOption(String option , String valueNames , String description) {

		blockOptions.put(option , new Option(option , valueNames , words(valueNames).length , false , description));
		return this;

	}

	/**
	 * Adds an option to this command's block that may be given any number of times per block.
	 *
	 * @param option the switch
	 * @param valueNames the names of its values
	 * @param description what it does
	 * @return This command.
	 */
	public CliCommand blockRepeatable(String option , String valueNames , String description) {

		blockOptions.put(option , new Option(option , valueNames , words(valueNames).length , true , description));
		return this;

	}

	/**
	 * Marks this command as one that works without an open project.
	 *
	 * @return This command.
	 */
	public CliCommand noProject() {

		needsProject = false;
		return this;

	}

	/**
	 * Marks this command as one that needs neither a project nor OpenGL, so it is answered before Sprite Studio starts when only such
	 * commands are given.
	 *
	 * @return This command.
	 */
	public CliCommand noEngine() {

		needsProject = false;
		needsEngine = false;
		return this;

	}

	/**
	 * Lets this command's values be command names, as {@code -help -load} needs.
	 *
	 * @return This command.
	 */
	public CliCommand takesCommandsAsValues() {

		valuesMayBeCommands = true;
		return this;

	}

	/**
	 * Adds text the help shows under the command's summary, for what doesn't fit in one line.
	 *
	 * @param details more about the command
	 * @return This command.
	 */
	public CliCommand details(String details) {

		this.details = details;
		return this;

	}

	/**
	 * Says what a value word means for this command, in the full help, where the glossary's meaning doesn't fit, such as whether X Y are
	 * pixels from an artboard's top left or a world position. The word may be one of the command's values or of an option's.
	 *
	 * @param word a value word, such as {@code "X"} or {@code "HOW"}
	 * @param meaning what it means here
	 * @return This command.
	 */
	public CliCommand value(String word , String meaning) {

		values.put(word , meaning);
		return this;

	}

	/**
	 * Says, for the full help, whether and how the command's change can be undone.
	 *
	 * @param undo how it is undone
	 * @return This command.
	 */
	public CliCommand undo(String undo) {

		this.undo = undo;
		return this;

	}

	/**
	 * Says, for the full help, what the command prints before its {@code ok:} line, for commands that print more than that line.
	 *
	 * @param prints what it prints
	 * @return This command.
	 */
	public CliCommand prints(String prints) {

		this.prints = prints;
		return this;

	}

	/**
	 * Adds a paragraph to the full help: a rule, a limit or a way the command fails.
	 *
	 * @param note the paragraph
	 * @return This command.
	 */
	public CliCommand note(String note) {

		notes.add(note);
		return this;

	}

	/**
	 * Adds an example to the full help.
	 *
	 * @param line the command as it would be typed
	 * @param explanation what it does
	 * @return This command.
	 */
	public CliCommand example(String line , String explanation) {

		examples.add(new Example(line , explanation));
		return this;

	}

	/**
	 * Names related commands for the full help.
	 *
	 * @param commands their switches
	 * @return This command.
	 */
	public CliCommand seeAlso(String... commands) {

		seeAlso.addAll(List.of(commands));
		return this;

	}

	/**
	 * Sets what this command does.
	 *
	 * @param action the command's code
	 * @return This command.
	 */
	public CliCommand run(Action action) {

		this.action = Objects.requireNonNull(action);
		return this;

	}

	/**
	 * Returns the area of Sprite Studio this command belongs to, which groups it in the help.
	 *
	 * @return The area.
	 */
	public String area() {

		return area;

	}

	/**
	 * Returns this command's switch, such as {@code -load}.
	 *
	 * @return The switch.
	 */
	public String name() {

		return name;

	}

	/**
	 * Returns the names of the values that follow the switch, as the help shows them.
	 *
	 * @return The value names, or {@code ""}.
	 */
	public String valueNames() {

		return valueNames;

	}

	/**
	 * Returns the command as the help shows it: the switch and the names of its values.
	 *
	 * @return The usage.
	 */
	public String usage() {

		return valueNames.isEmpty() ? name : name + " " + valueNames;

	}

	/**
	 * Returns the one line the help shows for this command.
	 *
	 * @return The summary.
	 */
	public String summary() {

		return summary;

	}

	/**
	 * Returns more about this command, or {@code null}.
	 *
	 * @return The details, or {@code null}.
	 */
	public String details() {

		return details;

	}

	/**
	 * Returns what this command's value words mean where the glossary doesn't say.
	 *
	 * @return Value words and their meanings.
	 */
	public Map<String , String> values() {

		return Collections.unmodifiableMap(values);

	}

	/**
	 * Returns how this command is undone, or {@code null} if it wasn't said.
	 *
	 * @return How it is undone.
	 */
	public String undo() {

		return undo;

	}

	/**
	 * Returns what this command prints before its {@code ok:} line, or {@code null} if it prints only that line.
	 *
	 * @return What it prints.
	 */
	public String prints() {

		return prints;

	}

	/**
	 * Returns the full help's notes.
	 *
	 * @return The notes.
	 */
	public List<String> notes() {

		return Collections.unmodifiableList(notes);

	}

	/**
	 * Returns the full help's examples.
	 *
	 * @return The examples.
	 */
	public List<Example> examples() {

		return Collections.unmodifiableList(examples);

	}

	/**
	 * Returns related commands.
	 *
	 * @return Their switches.
	 */
	public List<String> seeAlso() {

		return Collections.unmodifiableList(seeAlso);

	}

	/**
	 * Returns every value word of this command and its options and block, in the order the help shows them, without brackets.
	 *
	 * @return The value words.
	 */
	public List<String> valueWords() {

		List<String> words = new ArrayList<>();
		addWords(words , valueNames);
		for(Option x : options.values()) addWords(words , x.valueNames());
		if(block != null) addWords(words , block.valueNames());
		for(Option x : blockOptions.values()) addWords(words , x.valueNames());
		return words;

	}

	private static void addWords(List<String> words , String valueNames) {

		for(String x : words(valueNames)) {

			String word = x.replace("[" , "").replace("]" , "");
			if(!words.contains(word)) words.add(word);

		}

	}

	/**
	 * Returns how many values must follow the switch.
	 *
	 * @return The least number of values.
	 */
	public int minValues() {

		return minValues;

	}

	/**
	 * Returns how many values may follow the switch.
	 *
	 * @return The greatest number of values.
	 */
	public int maxValues() {

		return maxValues;

	}

	/**
	 * Returns this command's options, by switch, in the order they were added.
	 *
	 * @return The options.
	 */
	public Map<String , Option> options() {

		return Collections.unmodifiableMap(options);

	}

	/**
	 * Returns the option that starts this command's blocks, or {@code null} if it has none.
	 *
	 * @return The block's opener, or {@code null}.
	 */
	public Option block() {

		return block;

	}

	/**
	 * Returns the options of this command's blocks, by switch, in the order they were added.
	 *
	 * @return The block options.
	 */
	public Map<String , Option> blockOptions() {

		return Collections.unmodifiableMap(blockOptions);

	}

	/**
	 * Returns whether this command fails when no project is open.
	 *
	 * @return Whether it needs a project.
	 */
	public boolean needsProject() {

		return needsProject;

	}

	/**
	 * Returns whether this command needs Sprite Studio started, with OpenGL.
	 *
	 * @return Whether it needs the engine.
	 */
	public boolean needsEngine() {

		return needsEngine;

	}

	/**
	 * Returns whether this command's values may be command names.
	 *
	 * @return Whether its values may be commands.
	 */
	public boolean valuesMayBeCommands() {

		return valuesMayBeCommands;

	}

	/**
	 * Returns what this command does.
	 *
	 * @return The action.
	 */
	public Action action() {

		return action;

	}

	/**
	 * Returns whether {@code token} is one of this command's option switches or its block's.
	 *
	 * @param token a token of a command
	 * @return Whether it is an option of this command.
	 */
	public boolean hasSwitch(String token) {

		return options.containsKey(token) || blockOptions.containsKey(token) || (block != null && block.name().equals(token));

	}

	private static String[] words(String valueNames) {

		String trimmed = valueNames.strip();
		return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");

	}

}
