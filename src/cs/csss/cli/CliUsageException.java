package cs.csss.cli;

/**
 * A mistake in how a command was written: an unknown switch, a missing value, or a value that isn't what the switch takes. The program
 * exits with {@link CliSession#EXIT_USAGE}.
 */
public class CliUsageException extends CliException {

	private static final long serialVersionUID = 6074290151786532409L;

	/**
	 * Creates an exception with the given message.
	 *
	 * @param message what was written wrong
	 */
	public CliUsageException(String message) {

		super(message);

	}

}
