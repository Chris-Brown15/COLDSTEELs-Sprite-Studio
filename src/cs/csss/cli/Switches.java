package cs.csss.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The values and options given to a command, or to one block of a command such as a Break Apart group. Its accessors turn text into numbers
 * and the like, and throw a {@link CliUsageException} naming what was wrong when a value doesn't fit.
 */
public class Switches {

	private final String where;
	final List<String> values = new ArrayList<>();
	//each option given, by switch, with the values of every time it was given
	private final Map<String , List<List<String>>> options = new LinkedHashMap<>();

	Switches(String where) {

		this.where = where;

	}

	/**
	 * Writes the values and options as they were understood, each value in double quotes if it is empty or has a space, for
	 * {@code -verbose}'s echo of a command. Options given more than once are written together, in the order first given.
	 *
	 * @param text where to write them, each after a space
	 */
	void echo(StringBuilder text) {

		for(String x : values) text.append(' ').append(echoValue(x));
		for(Map.Entry<String , List<List<String>>> x : options.entrySet()) for(List<String> occurrence : x.getValue()) {

			text.append(' ').append(x.getKey());
			for(String value : occurrence) text.append(' ').append(echoValue(value));

		}

	}

	private static String echoValue(String value) {

		return value.isEmpty() || value.chars().anyMatch(Character::isWhitespace) ? "\"" + value + "\"" : value;

	}

	void add(String option , List<String> optionValues) {

		options.computeIfAbsent(option , _ -> new ArrayList<>()).add(List.copyOf(optionValues));

	}

	/**
	 * Returns where these switches were given, such as {@code line 12} or {@code argument 3}, for messages.
	 *
	 * @return Where they were given.
	 */
	public String where() {

		return where;

	}

	/**
	 * Returns how many values followed the command's switch, or the block's opener.
	 *
	 * @return The number of values.
	 */
	public int numberValues() {

		return values.size();

	}

	/**
	 * Returns a value that followed the command's switch, or the block's opener.
	 *
	 * @param index index of a value
	 * @return The value, or {@code null} if fewer were given.
	 */
	public String value(int index) {

		return index < values.size() ? values.get(index) : null;

	}

	/**
	 * Returns a value as a whole number in the given range.
	 *
	 * @param index index of a value
	 * @param what what the value is, for the message, such as {@code WIDTH}
	 * @param min the least number allowed
	 * @param max the greatest number allowed
	 * @return The number.
	 * @throws CliUsageException if the value is missing, isn't a whole number, or is out of range.
	 */
	public int integer(int index , String what , int min , int max) {

		return integer(value(index) , what , min , max);

	}

	/**
	 * Returns whether an option was given.
	 *
	 * @param option an option's switch
	 * @return Whether it was given.
	 */
	public boolean has(String option) {

		return options.containsKey(option);

	}

	/**
	 * Returns the first value of an option, for options that take one value.
	 *
	 * @param option an option's switch
	 * @return Its value, or {@code null} if it wasn't given.
	 */
	public String option(String option) {

		List<String> first = optionValues(option);
		return first == null || first.isEmpty() ? null : first.get(0);

	}

	/**
	 * Returns the first value of an option, or {@code otherwise} if it wasn't given.
	 *
	 * @param option an option's switch
	 * @param otherwise the value to use if it wasn't given
	 * @return Its value, or {@code otherwise}.
	 */
	public String option(String option , String otherwise) {

		String value = option(option);
		return value != null ? value : otherwise;

	}

	/**
	 * Returns an option's value as a whole number in the given range, or {@code otherwise} if it wasn't given.
	 *
	 * @param option an option's switch
	 * @param min the least number allowed
	 * @param max the greatest number allowed
	 * @param otherwise the number to use if it wasn't given
	 * @return The number.
	 * @throws CliUsageException if the value isn't a whole number in the range.
	 */
	public int optionInteger(String option , int min , int max , int otherwise) {

		String value = option(option);
		return value == null ? otherwise : integer(value , option , min , max);

	}

	/**
	 * Returns the values of the first time an option was given.
	 *
	 * @param option an option's switch
	 * @return Its values, or {@code null} if it wasn't given.
	 */
	public List<String> optionValues(String option) {

		List<List<String>> all = options.get(option);
		return all == null ? null : all.get(0);

	}

	/**
	 * Returns the values of every time an option was given, in order.
	 *
	 * @param option an option's switch
	 * @return Each time's values, empty if it wasn't given.
	 */
	public List<List<String>> occurrences(String option) {

		List<List<String>> all = options.get(option);
		return all == null ? List.of() : Collections.unmodifiableList(all);

	}

	/**
	 * Returns the first value of every time an option was given, for repeatable options that take one value.
	 *
	 * @param option an option's switch
	 * @return The values, empty if it wasn't given.
	 */
	public List<String> each(String option) {

		List<String> each = new ArrayList<>();
		for(List<String> x : occurrences(option)) each.add(x.get(0));
		return each;

	}

	/**
	 * Parses a whole number in the given range.
	 *
	 * @param text the text of a value
	 * @param what what the value is, for the message
	 * @param min the least number allowed
	 * @param max the greatest number allowed
	 * @return The number.
	 * @throws CliUsageException if {@code text} is missing, isn't a whole number, or is out of range.
	 */
	public static int integer(String text , String what , int min , int max) {

		if(text == null) throw new CliUsageException(what + " is missing.");

		int value;
		try {

			value = Integer.parseInt(text.strip());

		} catch(NumberFormatException e) {

			throw new CliUsageException(what + " must be a whole number, not \"" + text + "\".");

		}

		if(value < min || value > max) throw new CliUsageException(what + " must be from " + min + " to " + max + ", not " + value + ".");
		return value;

	}

	/**
	 * Parses a color written as two hexadecimal digits per channel of the project, in channel order, after an optional {@code #}:
	 * {@code #RRGGBBAA} in an RGBA project, {@code #RRGGBB} in an RGB one, {@code #GGAA} in a gray and alpha one and {@code #GG} in a gray
	 * one. Where the project has alpha, it may be left out, which makes the color opaque.
	 *
	 * @param text the text of a value
	 * @param what what the value is, for the message
	 * @param channels channels per pixel of the project, 1 to 4
	 * @return The channel values, four of them, with those the project doesn't have set to 0.
	 * @throws CliUsageException if {@code text} isn't such a color.
	 */
	public static byte[] color(String text , String what , int channels) {

		if(text == null) throw new CliUsageException(what + " is missing.");
		String digits = text.strip();
		if(digits.startsWith("#")) digits = digits.substring(1);

		boolean hasAlpha = channels % 2 == 0;
		int given = digits.length() / 2;
		boolean fits = digits.length() % 2 == 0 && (given == channels || (hasAlpha && given == channels - 1));
		if(fits) for(int i = 0 ; i < digits.length() ; i++) if(Character.digit(digits.charAt(i) , 16) < 0) fits = false;
		if(!fits) {

			String form = switch(channels) {

				case 1 -> "#GG";
				case 2 -> "#GGAA or #GG";
				case 3 -> "#RRGGBB";
				default -> "#RRGGBBAA or #RRGGBB";

			};

			throw new CliUsageException(what + " must be " + form + " in a project with " + channels + " channels per pixel, not \"" + text + "\".");

		}

		byte[] color = new byte[4];
		for(int i = 0 ; i < given ; i++) color[i] = (byte) Integer.parseInt(digits.substring(i * 2 , i * 2 + 2) , 16);
		//without its alpha the color is opaque
		if(given < channels) color[channels - 1] = (byte) 0xff;
		return color;

	}

	/**
	 * Writes the first {@code channels} channel values as {@code #} and two hexadecimal digits each, as {@link #color(String, String, int)}
	 * reads them.
	 *
	 * @param r first channel
	 * @param g second channel
	 * @param b third channel
	 * @param a fourth channel
	 * @param channels how many channels to write
	 * @return The color as text.
	 */
	public static String colorText(int r , int g , int b , int a , int channels) {

		int[] values = {r , g , b , a};
		StringBuilder text = new StringBuilder("#");
		for(int i = 0 ; i < channels ; i++) text.append(String.format("%02X" , values[i] & 0xff));
		return text.toString();

	}

	/**
	 * Parses {@code on} or {@code off}; {@code true}, {@code false}, {@code yes} and {@code no} are accepted too.
	 *
	 * @param text the text of a value
	 * @param what what the value is, for the message
	 * @return Whether it is on.
	 * @throws CliUsageException if {@code text} is none of those words.
	 */
	public static boolean onOff(String text , String what) {

		if(text == null) throw new CliUsageException(what + " is missing.");
		return switch(text.strip().toLowerCase(Locale.ROOT)) {

			case "on" , "true" , "yes" -> true;
			case "off" , "false" , "no" -> false;
			default -> throw new CliUsageException(what + " must be on or off, not \"" + text + "\".");

		};

	}

}
