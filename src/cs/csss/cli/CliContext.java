package cs.csss.cli;

import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;

/**
 * The state of a command line session and the helpers its commands share: the project, paths, artboards by name, events, render code and
 * output.
 */
public final class CliContext {

	private final Engine engine;
	private final Editor editor;
	private final PrintStream results;
	private final Path callerFolder;
	//the file the current project was loaded from or last saved to, which -save writes when given no path
	private Path projectFile = null;
	private Invocation current = null;
	private boolean quit = false , verbose = false;

	CliContext(Engine engine , Editor editor , PrintStream results , Path callerFolder) {

		this.engine = engine;
		this.editor = editor;
		this.results = results;
		this.callerFolder = callerFolder;

	}

	/**
	 * Returns whether {@code -verbose} was given: commands report more, and {@code -help} gives the full reference.
	 *
	 * @return Whether the session is verbose.
	 */
	public boolean verbose() {

		return verbose;

	}

	void verbose(boolean verbose) {

		this.verbose = verbose;

	}

	/**
	 * Prints a line of verbose output to standard output, before the command's {@code ok:} line, if the session is verbose.
	 *
	 * @param line a line, printed after {@code verbose: }
	 */
	public void verboseLine(String line) {

		if(verbose) print("verbose: " + line);

	}

	void begin(Invocation invocation) {

		current = invocation;

	}

	void end() {

		current = null;

	}

	/**
	 * Returns the engine, or {@code null} while commands that need no engine are answered before Sprite Studio starts.
	 *
	 * @return The engine.
	 */
	public Engine engine() {

		return engine;

	}

	/**
	 * Returns the editor, which has no panels in the command line mode, or {@code null} before Sprite Studio starts.
	 *
	 * @return The editor.
	 */
	public Editor editor() {

		return editor;

	}

	/**
	 * Returns the open project.
	 *
	 * @return The project.
	 * @throws CliException if no project is open.
	 */
	public CSSSProject project() {

		CSSSProject project = engine != null ? engine.currentProject() : null;
		if(project == null) throw new CliException("no project is open. Use -new-project or -load first.");
		return project;

	}

	/**
	 * Returns whether a project is open.
	 *
	 * @return Whether a project is open.
	 */
	public boolean hasProject() {

		return engine != null && engine.currentProject() != null;

	}

	/**
	 * Returns the file the current project was loaded from or last saved to.
	 *
	 * @return The file, or {@code null} if the project was made by {@code -new-project} and not saved yet.
	 */
	public Path projectFile() {

		return projectFile;

	}

	/**
	 * Sets the file the current project was loaded from or saved to.
	 *
	 * @param file the file, or {@code null}
	 */
	public void projectFile(Path file) {

		projectFile = file;

	}

	/**
	 * Resolves a path given in a command against the folder the command line mode was started from.
	 *
	 * @param text a path, absolute or relative
	 * @return The absolute path.
	 * @throws CliUsageException if {@code text} isn't a valid path.
	 */
	public Path path(String text) {

		try {

			return callerFolder.resolve(text).toAbsolutePath().normalize();

		} catch(InvalidPathException e) {

			throw new CliUsageException("\"" + text + "\" isn't a valid path.");

		}

	}

	/**
	 * Returns the artboard named {@code name}. A shallow copy shares its source's name, so the source is returned.
	 *
	 * @param name an artboard's name
	 * @return The artboard.
	 * @throws CliException if no artboard has that name.
	 */
	public Artboard artboard(String name) {

		CSSSProject project = project();
		Artboard copy = null;
		for(Iterator<Artboard> x = project.allArtboards() ; x.hasNext() ; ) {

			Artboard artboard = x.next();
			if(!artboard.name.equals(name)) continue;
			if(!project.isCopy(artboard)) return artboard;
			copy = artboard;

		}

		if(copy != null) return project.getSource(copy);

		List<String> names = new ArrayList<>();
		for(Iterator<Artboard> x = project.allArtboards() ; x.hasNext() ; ) {

			Artboard artboard = x.next();
			if(!project.isCopy(artboard)) names.add(artboard.name);

		}

		throw notFound("no artboard is named " + quote(name) , name , names);

	}

	/**
	 * Returns the artboards a command applies to: those named by its {@code -artboard} options, every artboard if it was given
	 * {@code -artboards all}, or else the current artboard.
	 *
	 * @param switches the command's switches
	 * @return The artboards, in the order named or, for all, in the project's order.
	 * @throws CliException if none was named and no artboard is current, or a name isn't an artboard's.
	 */
	public List<Artboard> targets(Switches switches) {

		CSSSProject project = project();
		List<String> named = switches.each("-artboard");
		String all = switches.option("-artboards");
		if(all != null && !named.isEmpty()) throw new CliUsageException("give either -artboard or -artboards all, not both.");

		List<Artboard> targets = new ArrayList<>();
		if(all != null) {

			if(!all.equalsIgnoreCase("all")) throw new CliUsageException("-artboards takes all, not \"" + all + "\"; name artboards with -artboard.");
			//shallow copies share their source's layers, so each is visited once, as its source
			project.forEachNonShallowCopiedArtboard(targets::add);
			return targets;

		}

		if(!named.isEmpty()) {

			for(String x : named) targets.add(artboard(x));
			return targets;

		}

		Artboard current = project.currentArtboard();
		if(current == null) throw new CliException("no artboard is current. Name one with -artboard, or use -artboards all.");
		targets.add(project.isCopy(current) ? project.getSource(current) : current);
		return targets;

	}

	/**
	 * Returns the errors scripts reported since the last call, as one message, or {@code null} if there were none. Their whole tracebacks
	 * were already logged to standard error, so only each one's last line is kept.
	 *
	 * @return The errors, or {@code null}.
	 */
	public String takeScriptErrors() {

		if(editor == null) return null;

		StringBuilder errors = new StringBuilder();
		editor.drainScriptErrors((script , message) -> {

			if(!errors.isEmpty()) errors.append(" ");
			errors.append("script ").append(script).append(" failed: ").append(lastLine(message));

		});

		return errors.isEmpty() ? null : errors.toString();

	}

	private static String lastLine(String text) {

		String[] lines = text.strip().split("\\R");
		for(int i = lines.length - 1 ; i >= 0 ; i--) if(!lines[i].isBlank()) return lines[i].strip();
		return text.strip();

	}

	/**
	 * Pushes an event as the editor's UI does, onto the undo stack, and does it now, so the command sees its result.
	 *
	 * @param event an event
	 */
	public void push(CSSSEvent event) {

		editor.eventPush(event);
		editor.handleEvents();

	}

	/**
	 * Runs code on the render thread and waits for it. In the command line mode that is the main thread, so the code runs at once.
	 *
	 * @param code code that uses OpenGL or the project's artboards
	 */
	public void render(Runnable code) {

		render(() -> {

			code.run();
			return null;

		});

	}

	/**
	 * Makes something on the render thread and waits for it. In the command line mode that is the main thread, so the code runs at once.
	 *
	 * @param <T> the type of what is made
	 * @param code code that uses OpenGL or the project's artboards
	 * @return What the code returned.
	 */
	public <T> T render(Supplier<T> code) {

		try {

			return engine.renderer().make(code).get();

		} catch(ExecutionException e) {

			if(e.getCause() instanceof RuntimeException asRuntime) throw asRuntime;
			throw new CliException(String.valueOf(e.getCause()) , e.getCause());

		} catch(InterruptedException e) {

			Thread.currentThread().interrupt();
			throw new CliException("interrupted." , e);

		}

	}

	/**
	 * Prints a line of a command's output to standard output, before its {@code ok:} line.
	 *
	 * @param line a line
	 */
	public void print(String line) {

		results.println(line);
		results.flush();

	}

	/**
	 * Prints a warning about the current command to standard error. The command still succeeds.
	 *
	 * @param message the warning
	 */
	public void warn(String message) {

		Invocation invocation = current;
		String prefix = invocation != null ? invocation.where() + ": " + invocation.name() + ": " : "";
		System.err.println("warning: " + prefix + message);

	}

	/**
	 * Ends the session after the current command.
	 */
	public void quit() {

		quit = true;

	}

	boolean quitting() {

		return quit;

	}

	/**
	 * Makes the error for a name that matches nothing, ending {@code message} with the name it most likely meant. A name given without
	 * its extension, as an imported image's artboard is named after its file, extension included, is matched first; then one that
	 * differs only in case; then the nearest within a third of its length. With no near name, the names are listed if there are few.
	 *
	 * @param message the start of the error, such as {@code no artboard is named "hero"}, without a period
	 * @param name the name given
	 * @param names the names there are
	 * @return The error.
	 */
	public static CliException notFound(String message , String name , Collection<String> names) {

		String best = null;
		for(String x : names) if(x.startsWith(name + ".") && x.indexOf('.' , name.length() + 1) < 0) {

			best = x;
			break;

		}

		if(best == null) for(String x : names) if(x.equalsIgnoreCase(name)) {

			best = x;
			break;

		}

		if(best == null) {

			int bestDistance = Integer.MAX_VALUE;
			for(String x : names) {

				int distance = CommandParser.distance(name , x);
				if(distance < bestDistance) {

					best = x;
					bestDistance = distance;

				}

			}

			if(best != null && bestDistance > Math.max(1 , best.length() / 3)) best = null;

		}

		if(best != null) return new CliException(message + "; did you mean " + quote(best) + "?");
		if(names.isEmpty()) return new CliException(message + "; there are none.");
		if(names.size() > 10) return new CliException(message + ". -info lists them.");
		if(names.size() == 1) return new CliException(message + ". The only one is " + quote(names.iterator().next()) + ".");

		StringJoiner listed = new StringJoiner(", ");
		for(String x : names) listed.add(quote(x));
		return new CliException(message + ". There are " + listed + ".");

	}

	/**
	 * Returns {@code text} in double quotes, as names are written in messages.
	 *
	 * @param text a name
	 * @return The quoted name.
	 */
	public static String quote(String text) {

		return "\"" + text + "\"";

	}

}
