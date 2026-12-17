package cs.csss.editor;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;

import cs.csss.engine.Logging;

/**
 * Errors raised by scripts, waiting to be shown to the user. Scripts run on the main thread and on the render thread, but notifications
 * create UI, which only the main thread may do, so errors are recorded here from any thread and {@link Editor} shows them each update.
 */
public final class ScriptErrors {

	private static final ConcurrentLinkedQueue<String[]> pending = new ConcurrentLinkedQueue<>();

	private ScriptErrors() {}

	/**
	 * Records an error raised by a script. The whole description is logged now; a shortened one is shown later.
	 *
	 * @param scriptName file name of the script
	 * @param error the error it raised
	 */
	public static void report(String scriptName , Throwable error) {

		String description = ScriptApi.describe(error);
		Logging.syserrln("Script " + scriptName + " failed:\n" + description);
		pending.add(new String[] {scriptName , ScriptApi.shorten(description)});

	}

	/**
	 * Records a problem with a script that isn't an exception, such as a missing function or a wrong API version.
	 *
	 * @param scriptName file name of the script
	 * @param message what is wrong
	 */
	public static void report(String scriptName , String message) {

		Logging.syserrln("Script " + scriptName + ": " + message);
		pending.add(new String[] {scriptName , message});

	}

	/**
	 * Gives every recorded error to {@code show} and forgets them. Call from the main thread.
	 *
	 * @param show receives the script's file name and the text to show
	 */
	static void drain(BiConsumer<String , String> show) {

		String[] next;
		while((next = pending.poll()) != null) show.accept(next[0] , next[1]);

	}

}
