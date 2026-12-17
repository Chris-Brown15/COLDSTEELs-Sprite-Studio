/**
 * Copyright 2025, All Rights Reserved.
 * ————————————————————————————————————
 * This file and any accompanying files
 * belong to STEEL Softworks, LLC. Do
 * not distribute these files without
 * permission from Chris Brown, owner
 * of STEEL Softworks, at
 * chris@steelsoftworks.net
 * ————————————————————————————————————
 */
package cs.csss.editor;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.python.core.Py;
import org.python.core.PyObject;
import org.python.util.PythonInterpreter;

import cs.csss.editor.brush.CSSSBrush;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.ScriptEvent;
import cs.csss.engine.Logging;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.io.ExportCallback;
import sc.core.SCShutDown;

/**
 * Runs Python scripts through Jython. Scripts call Sprite Studio's Java classes directly; this class loads them, checks their
 * {@linkplain ScriptApi#VERSION API version}, calls the function named after their file, and makes sure their errors are
 * {@linkplain ScriptErrors reported} rather than stopping Sprite Studio.
 * <p>
 * A script is run once when loaded, and its interpreter is kept, so module level state lasts until the file changes. A script is loaded
 * again whenever its file's modification time changes, so edits take effect on the next run. Scripts are kept by absolute path, because a
 * local script and a Steam Workshop script may share a file name.
 * </p>
 * <p>
 * The script types and what their function receives and returns are described by the example scripts in {@code program/scripts}:
 * </p>
 * <ul>
 * 	<li><b>Artboard scripts</b> receive {@code (artboard , editor)}, plus a list of the typed arguments if {@code takesArguments} is
 * 		{@code True}, and return a {@link CSSSEvent}.</li>
 * 	<li><b>Project scripts</b> receive {@code (project , editor)} and return a {@code CSSSEvent}.</li>
 * 	<li><b>Brushes</b> receive {@code (tooltip , stateful)} and return a {@link CSSSBrush} or
 * 		{@link cs.csss.editor.brush.CSSSModifyingBrush CSSSModifyingBrush}.</li>
 * 	<li><b>Exporters</b> define {@code export(filepath , pixelData , width , height , channels)}.</li>
 * </ul>
 */
public class JythonScriptExecutor implements SCShutDown {

	private final HashMap<String , Script> scripts = new HashMap<>();
	private boolean freed = false;

	/**
	 * Creates a script executor.
	 */
	public JythonScriptExecutor() {}

	/**
	 * Runs the artboard script in {@code file} on the current artboard, asking for its arguments first if it takes any. The event it makes
	 * is pushed to {@code editor}.
	 *
	 * @param editor the editor
	 * @param file an artboard script
	 */
	public void runArtboardScript(Editor editor , File file) {

		Script script = load(file , ScriptType.ARTBOARD);
		if(script == null) return;

		Artboard artboard = editor.currentArtboard();
		if(artboard == null) {

			ScriptErrors.report(script.fileName , "No artboard is selected to run it on.");
			return;

		}

		if(script.takesArguments) editor.startScriptArgumentInput(
			script.fileName ,
			Optional.ofNullable(script.argumentText) ,
			typed -> pushEvent(editor , script , artboard , editor , ScriptApi.splitArguments(typed))
		);
		else pushEvent(editor , script , artboard , editor);

	}

	/**
	 * Runs the artboard script in {@code file} on {@code artboard} with the given arguments, for the command line mode, which has no dialog
	 * to ask for them. A script that doesn't take arguments is called without them. The event it makes is pushed to {@code editor}.
	 *
	 * @param editor the editor
	 * @param file an artboard script
	 * @param artboard the artboard to run it on
	 * @param arguments the script's arguments, used if it takes any
	 * @return Whether the script could be loaded; if it couldn't, the reason was reported.
	 */
	public boolean runArtboardScript(Editor editor , File file , Artboard artboard , List<String> arguments) {

		Script script = load(file , ScriptType.ARTBOARD);
		if(script == null) return false;

		if(script.takesArguments) pushEvent(editor , script , artboard , editor , arguments);
		else pushEvent(editor , script , artboard , editor);
		return true;

	}

	/**
	 * Returns whether the artboard script in {@code file} takes arguments.
	 *
	 * @param file an artboard script
	 * @return Whether it takes arguments, which is {@code false} if it can't be loaded, in which case the reason was reported.
	 */
	public boolean takesArguments(File file) {

		Script script = load(file , ScriptType.ARTBOARD);
		return script != null && script.takesArguments;

	}

	/**
	 * Runs the project script in {@code file} on the current project and pushes the event it makes to {@code editor}.
	 *
	 * @param editor the editor
	 * @param file a project script
	 */
	public void runProjectScript(Editor editor , File file) {

		Script script = load(file , ScriptType.PROJECT);
		if(script == null) return;

		CSSSProject project = editor.project();
		if(project == null) return;

		pushEvent(editor , script , project , editor);

	}

	/**
	 * Makes the brush defined by the brush script in {@code file}.
	 *
	 * @param file a brush script
	 * @return The brush, or {@code null} if the script couldn't make one, in which case the reason was reported.
	 */
	public CSSSBrush brush(File file) {

		Script script = load(file , ScriptType.BRUSH);
		if(script == null) return null;

		PyObject result = call(script , script.functionName , script.tooltip , script.stateful);
		return convert(script , result , CSSSBrush.class , "a CSSSBrush or CSSSModifyingBrush");

	}

	/**
	 * Returns an export callback that calls the {@code export} function of the exporter script in {@code file}. The script is loaded now,
	 * so a wrong API version is reported before exporting, and again on each export if the file changed since.
	 *
	 * @param file an exporter script
	 * @return The callback, or {@code null} if the script can't be used, in which case the reason was reported.
	 */
	public ExportCallback exporter(File file) {

		if(load(file , ScriptType.EXPORTER) == null) return null;

		return (location , data , width , height , channels) -> {

			Script script = load(file , ScriptType.EXPORTER);
			//exporters run at the same time on the same buffer, so the script reads a view of it whose position it can move freely
			if(script != null) call(script , ScriptApi.EXPORT_FUNCTION , location , data.duplicate() , width , height , channels);

		};

	}

	/**
	 * Returns whether {@code file} is a usable script of {@code type}: it can be read and run, declares this Sprite Studio's API version,
	 * and defines the function its type needs. If it isn't, the reason is reported as it would be when the script runs. The script is loaded
	 * as a run would load it, so its module-level code runs.
	 *
	 * @param file a script
	 * @param type the type the script is meant to be
	 * @return Whether the script is usable.
	 */
	public boolean validate(File file , ScriptType type) {

		return load(file , type) != null;

	}

	@Override public synchronized void shutDown() {

		if(freed) return;
		freed = true;
		scripts.values().forEach(Script::close);
		scripts.clear();

	}

	@Override public synchronized boolean isFreed() {

		return freed;

	}

	/*
	 * Calls the script's function with the given arguments, then pushes the event it returns, wrapped so its errors are reported.
	 */
	private void pushEvent(Editor editor , Script script , Object... arguments) {

		PyObject result = call(script , script.functionName , arguments);
		//None means the script found nothing to do, such as when nothing it needs is selected
		if(result == Py.None) return;
		CSSSEvent event = convert(script , result , CSSSEvent.class , "an event, an instance of a CSSSEvent subclass, or None");
		if(event != null) editor.eventPush(new ScriptEvent(script.fileName , event));

	}

	/*
	 * Returns the script in file, loading it if it isn't loaded or its file changed since. Returns null and reports why if the file can't
	 * be read or run, or declares the wrong API version. Synchronized because exporters may load from the render thread.
	 */
	private synchronized Script load(File file , ScriptType type) {

		Objects.requireNonNull(file);
		if(freed) return null;

		String key = file.getAbsolutePath();
		long modified = file.lastModified();
		Script loaded = scripts.get(key);
		if(loaded != null && loaded.lastModified == modified && loaded.type == type) return loaded;

		if(loaded != null) {

			scripts.remove(key);
			loaded.close();

		}

		String fileName = file.getName();
		PythonInterpreter interpreter = new PythonInterpreter();

		try(InputStream source = new FileInputStream(file)) {

			Logging.sysDebugln("Loading script " + key);
			//the file name makes tracebacks name the script
			interpreter.execfile(source , fileName);

		} catch(IOException | RuntimeException e) {

			interpreter.close();
			if(e instanceof IOException) ScriptErrors.report(fileName , "The script couldn't be read: " + e.getMessage());
			else ScriptErrors.report(fileName , e);
			return null;

		}

		Script script = checkAndDescribe(interpreter , file , type , modified);
		if(script == null) {

			interpreter.close();
			return null;

		}

		scripts.put(key , script);
		return script;

	}

	/*
	 * Checks the API version a loaded script declares and reads its module variables. Returns null and reports why if the version is
	 * missing or different, or the function its type needs isn't defined.
	 */
	private Script checkAndDescribe(PythonInterpreter interpreter , File file , ScriptType type , long modified) {

		String fileName = file.getName();
		Integer version = variable(interpreter , ScriptApi.VERSION_VARIABLE , null , Integer.class);
		if(version == null) {

			ScriptErrors.report(fileName , String.format(
				"It doesn't declare %s. Scripts for this Sprite Studio declare %s = %d." ,
				ScriptApi.VERSION_VARIABLE ,
				ScriptApi.VERSION_VARIABLE ,
				ScriptApi.VERSION
			));

			return null;

		}

		if(version != ScriptApi.VERSION) {

			ScriptErrors.report(fileName , String.format(
				"It was written for scripting API version %d; this Sprite Studio supports version %d." ,
				version ,
				ScriptApi.VERSION
			));

			return null;

		}

		String functionName = type == ScriptType.EXPORTER ? ScriptApi.EXPORT_FUNCTION : ScriptApi.functionName(fileName);
		if(interpreter.get(functionName) == null) {

			ScriptErrors.report(fileName , "It defines no function named " + functionName + ".");
			return null;

		}

		return new Script(
			fileName ,
			functionName ,
			type ,
			modified ,
			interpreter ,
			variable(interpreter , ScriptApi.TAKES_ARGUMENTS_VARIABLE , false , Boolean.class) ,
			variable(interpreter , ScriptApi.ARGUMENT_TEXT_VARIABLE , null , String.class) ,
			variable(interpreter , ScriptApi.TOOLTIP_VARIABLE , "" , String.class) ,
			variable(interpreter , ScriptApi.STATEFUL_VARIABLE , false , Boolean.class)
		);

	}

	/*
	 * Calls the named function of the script, returning its result, or null if it raised, in which case the error was reported.
	 */
	private PyObject call(Script script , String functionName , Object... arguments) {

		try {

			PyObject function = script.interpreter.get(functionName);
			PyObject[] pythonArguments = new PyObject[arguments.length];
			for(int i = 0 ; i < arguments.length ; i++) pythonArguments[i] = Py.java2py(arguments[i]);
			return function.__call__(pythonArguments);

		} catch(RuntimeException e) {

			ScriptErrors.report(script.fileName , e);
			return null;

		}

	}

	/*
	 * Converts what a script's function returned to the Java type Sprite Studio needs, or reports what it should have returned and returns
	 * null. A null result means the call raised, which was already reported.
	 */
	private <T> T convert(Script script , PyObject result , Class<T> type , String expected) {

		if(result == null) return null;

		Object converted = result == Py.None ? null : result.__tojava__(type);
		if(type.isInstance(converted)) return type.cast(converted);

		ScriptErrors.report(script.fileName , String.format(
			"%s must return %s but returned %s." ,
			script.functionName ,
			expected ,
			result == Py.None ? "None" : result.getType().getName()
		));

		return null;

	}

	/*
	 * Returns the module variable of the given name converted to type, or _default if it is missing or can't be converted.
	 */
	private static <T> T variable(PythonInterpreter interpreter , String name , T _default , Class<T> type) {

		PyObject value = interpreter.get(name);
		if(value == null) return _default;
		Object converted = value.__tojava__(type);
		return type.isInstance(converted) ? type.cast(converted) : _default;

	}

	/*
	 * A loaded script: its interpreter, in which the module has run, and the module variables read when it loaded.
	 */
	private record Script(
		String fileName ,
		String functionName ,
		ScriptType type ,
		long lastModified ,
		PythonInterpreter interpreter ,
		boolean takesArguments ,
		String argumentText ,
		String tooltip ,
		boolean stateful
	) {

		void close() {

			interpreter.close();

		}

	}

}
