package cs.csss.cli;

/**
 * A command of the command line mode that couldn't be done. Its message follows {@code error:} on standard error, so it says what went
 * wrong in the user's terms, and the program exits with {@link CliSession#EXIT_FAILED}.
 */
public class CliException extends RuntimeException {

	private static final long serialVersionUID = -1645293722718412037L;

	/**
	 * Creates an exception with the given message.
	 *
	 * @param message what went wrong
	 */
	public CliException(String message) {

		super(message);

	}

	/**
	 * Creates an exception with the given message and cause.
	 *
	 * @param message what went wrong
	 * @param cause the exception that caused it
	 */
	public CliException(String message , Throwable cause) {

		super(message , cause);

	}

}
