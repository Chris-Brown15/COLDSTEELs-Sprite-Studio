package cs.csss.cli;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Turns tokens into commands. A command is its switch, then its values, then its options, each followed by its own values; a block's
 * opener starts a group of the block's options, which lasts until the next opener or a token that isn't one of them.
 * <p>
 * 	A token is a switch when it is a dash followed by a letter and names a command, an option of the command being read, or a general
 * 	switch. Anything else is a value, so negative numbers and names that happen to start with a dash are values. A command's optional
 * 	values never take a token that looks like a switch, so a mistyped switch is reported instead of being taken as a value.
 * </p>
 */
final class CommandParser {

	/**
	 * Receives a general switch found where a command was expected.
	 */
	@FunctionalInterface interface GeneralSwitches {

		/**
		 * Takes in a general switch.
		 *
		 * @param name the switch
		 * @param tokens all the tokens
		 * @param next index of the token after the switch
		 * @param where where the switch was given
		 * @return How many tokens after the switch it used as its values.
		 */
		int accept(String name , List<String> tokens , int next , String where);

	}

	private CommandParser() {}

	/**
	 * Parses commands.
	 *
	 * @param tokens the tokens, such as the program's arguments or the words of a line
	 * @param where gives where the token at an index was given, for messages
	 * @param general receives general switches, or {@code null} if they aren't allowed here
	 * @return The commands, in order.
	 * @throws CliUsageException if the tokens aren't commands written correctly.
	 */
	static List<Invocation> parse(List<String> tokens , IntFunction<String> where , GeneralSwitches general) {

		List<Invocation> parsed = new ArrayList<>();
		CliCommand previous = null;
		int i = 0;
		while(i < tokens.size()) {

			String token = tokens.get(i);
			CliCommand command = CliCommands.find(token);
			if(command == null) {

				if(CliArguments.isGeneralSwitch(token)) {

					if(general == null) throw new CliUsageException(where.apply(i) + ": " + token + " can only be given on the command line.");
					i += 1 + general.accept(token , tokens , i + 1 , where.apply(i));
					continue;

				}

				if(looksLikeSwitch(token)) throw new CliUsageException(where.apply(i) + ": " + token + " isn't a command" + suggestion(token , previous) + " Run -help for the commands.");
				throw new CliUsageException(where.apply(i) + ": expected a command, found \"" + token + "\".");

			}

			previous = command;
			Invocation invocation = new Invocation(command , where.apply(i));
			i++;

			while(invocation.values.size() < command.maxValues() && i < tokens.size()) {

				boolean required = invocation.values.size() < command.minValues();
				if(!takesValue(command , tokens.get(i) , required)) break;
				invocation.values.add(tokens.get(i++));

			}

			if(invocation.values.size() < command.minValues()) {

				throw new CliUsageException(invocation.where() + ": " + command.name() + " needs " + command.valueNames() + ".");

			}

			i = parseOptions(tokens , i , command , invocation , where);
			parsed.add(invocation);

		}

		return parsed;

	}

	/*
	 * Reads the options of a command and of its blocks, starting at from, and returns the index of the first token that isn't one of them.
	 */
	private static int parseOptions(List<String> tokens , int from , CliCommand command , Invocation invocation , IntFunction<String> where) {

		int i = from;
		Switches block = null;
		while(i < tokens.size()) {

			String token = tokens.get(i);
			String optionWhere = where.apply(i);
			CliCommand.Option option;
			Switches target;

			if(command.block() != null && token.equals(command.block().name())) {

				block = new Switches(optionWhere);
				invocation.blocks.add(block);
				i++;
				List<String> values = take(tokens , i , command.block() , command , optionWhere);
				block.values.addAll(values);
				i += values.size();
				continue;

			}

			if(block != null && (option = command.blockOptions().get(token)) != null) target = block;
			else if((option = command.options().get(token)) != null) target = invocation;
			else break;

			i++;
			if(!option.repeatable() && target.has(option.name())) {

				String scope = target == block ? " in one " + command.block().name() : "";
				throw new CliUsageException(optionWhere + ": " + option.name() + " was given twice" + scope + ".");

			}

			List<String> values = take(tokens , i , option , command , optionWhere);
			i += values.size();
			target.add(option.name() , values);

		}

		return i;

	}

	/*
	 * Returns the values of an option starting at from. An option's values may be anything but a switch of the command being read.
	 */
	private static List<String> take(List<String> tokens , int from , CliCommand.Option option , CliCommand command , String where) {

		if(from + option.arity() > tokens.size()) throw new CliUsageException(where + ": " + option.name() + " needs " + option.valueNames() + ".");

		List<String> values = new ArrayList<>(tokens.subList(from , from + option.arity()));
		for(String x : values) if(isKnownSwitch(command , x)) {

			throw new CliUsageException(where + ": " + option.name() + " needs " + option.valueNames() + ", but " + x + " followed it.");

		}

		return values;

	}

	/*
	 * A command's required values take anything but a known switch; its optional values take nothing that looks like a switch.
	 */
	private static boolean takesValue(CliCommand command , String token , boolean required) {

		//-help names commands and general switches
		if(command.valuesMayBeCommands() && (CliCommands.find(token) != null || CliArguments.isGeneralSwitch(token))) return true;
		return required ? !isKnownSwitch(command , token) : !looksLikeSwitch(token);

	}

	/**
	 * Returns whether {@code token} is written like a switch: a dash followed by a letter.
	 *
	 * @param token a token
	 * @return Whether it looks like a switch.
	 */
	/*
	 * The end of the sentence saying a switch isn't known: "; did you mean" the nearest command, general switch or option of the previous
	 * command, or just "." if none is near. A misspelt option ends the previous command's options, so it reaches here as a command.
	 */
	private static String suggestion(String token , CliCommand previous) {

		if(previous != null && previous.hasSwitch(token.toLowerCase())) return "; switches are lower case: " + token.toLowerCase() + ".";

		String best = null;
		boolean bestIsOption = false;
		int bestDistance = Integer.MAX_VALUE;
		if(previous != null) {

			List<String> switches = new ArrayList<>(previous.options().keySet());
			switches.addAll(previous.blockOptions().keySet());
			if(previous.block() != null) switches.add(previous.block().name());
			for(String x : switches) {

				int distance = distance(token , x);
				if(distance < bestDistance) {

					best = x;
					bestDistance = distance;
					bestIsOption = true;

				}

			}

		}

		List<String> others = new ArrayList<>();
		for(CliCommand x : CliCommands.all()) others.add(x.name());
		others.addAll(CliArguments.generalSwitches());
		for(String x : others) {

			int distance = distance(token , x);
			if(distance < bestDistance) {

				best = x;
				bestDistance = distance;
				bestIsOption = false;

			}

		}

		//a third of the switch may differ, at least one letter
		if(best == null || bestDistance > Math.max(1 , best.length() / 3)) return ".";
		return bestIsOption ? "; did you mean " + best + ", an option of " + previous.name() + "?" : "; did you mean " + best + "?";

	}

	//Levenshtein distance, ignoring case
	static int distance(String a , String b) {

		a = a.toLowerCase();
		b = b.toLowerCase();
		int[] previousRow = new int[b.length() + 1] , row = new int[b.length() + 1];
		for(int j = 0 ; j <= b.length() ; j++) previousRow[j] = j;
		for(int i = 1 ; i <= a.length() ; i++) {

			row[0] = i;
			for(int j = 1 ; j <= b.length() ; j++) {

				int substitute = previousRow[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
				row[j] = Math.min(substitute , Math.min(previousRow[j] , row[j - 1]) + 1);

			}

			int[] swap = previousRow;
			previousRow = row;
			row = swap;

		}

		return previousRow[b.length()];

	}

	static boolean looksLikeSwitch(String token) {

		return token.length() > 1 && token.charAt(0) == '-' && Character.isLetter(token.charAt(1));

	}

	private static boolean isKnownSwitch(CliCommand command , String token) {

		return looksLikeSwitch(token) && (CliCommands.find(token) != null || command.hasSwitch(token) || CliArguments.isGeneralSwitch(token));

	}

}
