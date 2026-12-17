package cs.csss.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import cs.csss.editor.Editor;
import cs.csss.editor.ScriptApi;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import sc.core.SCGLFWWindow;

/**
 * Runs the command line mode's commands: those given on the command line, or, when there are none, those read from standard input, one
 * or more per line, until its end or {@code -quit}. Lines that are blank or start with {@code #} are skipped. Standard input is read as
 * UTF-8.
 * <p>
 * 	Each command is done on the main thread, which is the render thread in this mode, then the events it pushed are handled, deferred work
 * 	runs, and the errors scripts reported are collected. A command that succeeds prints {@code ok: <command>} and what it did to standard
 * 	output; one that fails prints {@code error: <where>: <command>: <reason>} to standard error, and the remaining commands are skipped
 * 	unless {@code -keep-going} was given.
 * </p>
 * <p>
 * 	With {@code -verbose}, each command is first echoed as it was understood, and before its {@code ok:} line come how long it took, the
 * 	undo and redo steps, and a summary of the project. A failed command's error is followed by its usage, the causes of the problem, a
 * 	stack trace for an unexpected one, and where to read more.
 * </p>
 * <p>
 * 	Exit codes: {@link #EXIT_OK} when every command succeeded, {@link #EXIT_FAILED} when one failed, {@link #EXIT_USAGE} when one was
 * 	written wrong, and {@link #EXIT_START} when Sprite Studio couldn't start.
 * </p>
 */
public final class CliSession {

	/**
	 * Every command succeeded.
	 */
	public static final int EXIT_OK = 0;

	/**
	 * A command couldn't be done.
	 */
	public static final int EXIT_FAILED = 1;

	/**
	 * A command was written wrong: an unknown switch, or a missing or wrong value.
	 */
	public static final int EXIT_USAGE = 2;

	/**
	 * Sprite Studio couldn't start, such as when OpenGL is missing or its files weren't found.
	 */
	public static final int EXIT_START = 3;

	/**
	 * Runs the commands given on the command line if none of them needs Sprite Studio started, as for {@code -help}.
	 *
	 * @param arguments the parsed arguments
	 * @param results the real standard output
	 * @return The exit code, or -1 if Sprite Studio must start first.
	 */
	public static int runWithoutEngine(CliArguments arguments , PrintStream results) {

		List<Invocation> invocations = arguments.invocations();
		if(invocations.isEmpty()) return -1;
		for(Invocation x : invocations) if(x.command().needsEngine()) return -1;

		return new CliSession(null , null , arguments , results).runCommandLine();

	}

	/**
	 * Runs the session.
	 *
	 * @param engine the engine, started without its window
	 * @param editor the editor, without panels
	 * @param arguments the parsed arguments
	 * @param results the real standard output
	 * @return The exit code.
	 */
	public static int run(Engine engine , Editor editor , CliArguments arguments , PrintStream results) {

		CliSession session = new CliSession(engine , editor , arguments , results);
		//notifications, such as a load problem, are warnings of the command that caused them
		Engine.cliNotices(session.context::warn);

		try {

			return arguments.invocations().isEmpty() ? session.runInput() : session.runCommandLine();

		} finally {

			Engine.cliNotices(null);

		}

	}

	private final CliContext context;
	private final CliArguments arguments;
	private boolean failed = false , usageFailed = false;

	private CliSession(Engine engine , Editor editor , CliArguments arguments , PrintStream results) {

		this.arguments = arguments;
		context = new CliContext(engine , editor , results , arguments.callerFolder());
		context.verbose(arguments.verbose());
		for(String x : arguments.warnings()) System.err.println("warning: " + x);

	}

	private int runCommandLine() {

		for(Invocation x : arguments.invocations()) {

			if(!execute(x) && !arguments.keepGoing()) break;
			if(context.quitting()) break;

		}

		return exitCode();

	}

	private int runInput() {

		BufferedReader reader = new BufferedReader(new InputStreamReader(System.in , StandardCharsets.UTF_8));
		int lineNumber = 0;

		try {

			String line;
			Lines: while(!context.quitting() && (line = reader.readLine()) != null) {

				lineNumber++;
				//a file saved by Notepad may start with a byte order mark
				if(lineNumber == 1 && line.startsWith("﻿")) line = line.substring(1);
				String trimmed = line.strip();
				if(trimmed.isEmpty() || trimmed.startsWith("#")) continue;

				String where = "line " + lineNumber;
				List<Invocation> invocations;
				try {

					invocations = CommandParser.parse(ScriptApi.splitArguments(trimmed) , _ -> where , this::acceptGeneral);

				} catch(CliUsageException e) {

					usageFailed = true;
					System.err.println("error: " + e.getMessage());
					if(!arguments.keepGoing()) break;
					continue;

				}

				for(Invocation x : invocations) {

					if(!execute(x) && !arguments.keepGoing()) break Lines;
					if(context.quitting()) break Lines;

				}

			}

		} catch(IOException e) {

			System.err.println("error: the commands couldn't be read: " + e.getMessage());
			failed = true;

		}

		return exitCode();

	}

	/*
	 * General switches in standard input: only -verbose, which applies from its line on. The rest must be given on the command line.
	 */
	private int acceptGeneral(String name , List<String> tokens , int next , String where) {

		if(!name.equals("-verbose")) throw new CliUsageException(where + ": " + name + " can only be given on the command line.");
		context.verbose(true);
		return 0;

	}

	private int exitCode() {

		return usageFailed ? EXIT_USAGE : failed ? EXIT_FAILED : EXIT_OK;

	}

	/*
	 * Does one command and prints its result. Returns whether it succeeded.
	 */
	private boolean execute(Invocation invocation) {

		context.begin(invocation);
		String message = null , problem = null;
		boolean usage = false;
		RuntimeException cause = null;
		boolean verbose = context.verbose();
		if(verbose) context.verboseLine(invocation.where() + ": " + invocation.echo());
		long start = System.nanoTime();

		try {

			if(invocation.command().needsProject()) context.project();
			message = invocation.command().action().run(context , invocation);

		} catch(CliUsageException e) {

			usage = true;
			problem = e.getMessage();
			cause = e;

		} catch(CliException e) {

			problem = e.getMessage();
			cause = e;

		} catch(RuntimeException e) {

			problem = describe(e);
			cause = e;
			if(Engine.isDebug()) e.printStackTrace();

		}

		//the events the command pushed and the work it deferred are finished before its result is known
		try {

			settle();

		} catch(RuntimeException e) {

			if(problem == null) problem = describe(e);
			if(Engine.isDebug()) e.printStackTrace();

		}

		String scriptProblem = context.takeScriptErrors();
		if(problem == null) problem = scriptProblem;
		context.end();

		if(problem == null) {

			//a command such as -verbose -help may have turned verbose on or off for the rest, so this one keeps the setting it started with
			if(verbose) context.print("verbose: " + report(invocation , start));
			context.print("ok: " + invocation.name() + (message == null || message.isBlank() ? "" : ": " + message));
			return true;

		}

		if(usage) usageFailed = true;
		else failed = true;
		System.err.println("error: " + invocation.where() + ": " + invocation.name() + ": " + problem);
		if(verbose) explain(invocation , cause , start);
		return false;

	}

	/*
	 * -verbose's line before ok: the time taken, the undo and redo steps, and the project.
	 */
	private String report(Invocation invocation , long start) {

		StringBuilder text = new StringBuilder(invocation.name()).append(" took ").append(milliseconds(start)).append(" ms");
		if(context.editor() != null) text.append("; undo steps ").append(context.editor().undoSteps()).append(", redo steps ").append(context.editor().redoSteps());
		if(context.engine() != null) {

			if(!context.hasProject()) text.append("; no project is open");
			else {

				CSSSProject project = context.project();
				Artboard current = project.currentArtboard();
				text.append("; project ").append(CliContext.quote(project.name()));
				text.append(": ").append(count(project.getNumberNonCopiedArtboards() , "artboard"));
				text.append(", ").append(count(project.numberAnimations() , "animation"));
				text.append(", ").append(count(project.getTileSets().size() , "tile set"));
				text.append(current != null ? ", current artboard " + CliContext.quote(current.name) : ", no current artboard");

			}

		}

		return text.toString();

	}

	/*
	 * -verbose's lines after an error, on standard error: the usage, the chain of causes, a stack trace if the problem wasn't one the
	 * command reports itself, and where to read more.
	 */
	private void explain(Invocation invocation , RuntimeException cause , long start) {

		CliCommand command = invocation.command();
		System.err.println("verbose: " + command.name() + " failed after " + milliseconds(start) + " ms");
		System.err.println("verbose: usage: " + CliHelp.usageLine(command));
		for(Throwable x = cause != null ? cause.getCause() : null ; x != null ; x = x.getCause()) {

			System.err.println("verbose: caused by " + x.getClass().getName() + (x.getMessage() != null ? ": " + x.getMessage() : ""));

		}

		//a problem the command didn't foresee is likely a bug, so its stack trace is worth reporting
		if(cause != null && !(cause instanceof CliException)) {

			System.err.println("verbose: stack trace:");
			cause.printStackTrace(System.err);

		}

		System.err.println("verbose: run -verbose -help " + command.name() + " for its values, options, undo, output and examples.");

	}

	private static long milliseconds(long start) {

		return (System.nanoTime() - start) / 1_000_000;

	}

	private static String count(int number , String what) {

		return number + " " + what + (number == 1 ? "" : "s");

	}

	/*
	 * Handles the events pushed, runs the work deferred to the next update, and lets the hidden window take its messages, as the main loop
	 * would.
	 */
	private void settle() {

		if(context.editor() == null) return;
		context.editor().handleEvents();
		Engine.THE_TEMPORAL.updateAllEvents();
		SCGLFWWindow.pollEvents();

	}

	private static String describe(RuntimeException e) {

		String message = e.getMessage();
		return message == null || message.isBlank() ? e.getClass().getSimpleName() : e.getClass().getSimpleName() + ": " + message;

	}

}
