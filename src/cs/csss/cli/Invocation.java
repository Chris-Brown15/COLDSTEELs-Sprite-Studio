package cs.csss.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One command as it was given: the command, its values and options, and its blocks, each block's opener values and options in a
 * {@link Switches} of its own.
 */
public final class Invocation extends Switches {

	private final CliCommand command;
	final List<Switches> blocks = new ArrayList<>();

	Invocation(CliCommand command , String where) {

		super(where);
		this.command = command;

	}

	/**
	 * Returns the command given.
	 *
	 * @return The command.
	 */
	public CliCommand command() {

		return command;

	}

	/**
	 * Returns the command's switch, such as {@code -load}.
	 *
	 * @return The switch.
	 */
	public String name() {

		return command.name();

	}

	/**
	 * Returns the command as it was understood: its switch, values, options and blocks, which {@code -verbose} prints so a caller can see
	 * how a line was split.
	 *
	 * @return The command as text.
	 */
	public String echo() {

		StringBuilder text = new StringBuilder(command.name());
		echo(text);
		for(Switches x : blocks) {

			text.append(' ').append(command.block().name());
			x.echo(text);

		}

		return text.toString();

	}

	/**
	 * Returns the blocks given, in order, such as Break Apart's groups.
	 *
	 * @return The blocks.
	 */
	public List<Switches> blocks() {

		return Collections.unmodifiableList(blocks);

	}

}
