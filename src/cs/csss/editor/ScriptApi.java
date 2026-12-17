package cs.csss.editor;

import java.util.ArrayList;
import java.util.List;

import org.python.core.PyException;

/**
 * Constants and helpers of the Python scripting API. A script declares the API version it was written for in a module variable named
 * {@link #VERSION_VARIABLE}, and is refused unless it equals {@link #VERSION}. Raise {@link #VERSION} whenever a change breaks scripts
 * written for the previous version.
 */
public final class ScriptApi {

	/**
	 * The version of the scripting API this build of Sprite Studio supports.
	 */
	public static final int VERSION = 1;

	/**
	 * The Steam Workshop tag of scripts written for {@link #VERSION}. Each value it takes must be in the app's Workshop tag list on the
	 * Steamworks partner site.
	 */
	public static final String VERSION_TAG = "API " + VERSION;

	/**
	 * Names of the module variables scripts declare.
	 */
	public static final String
		VERSION_VARIABLE = "scriptApiVersion" ,
		TAKES_ARGUMENTS_VARIABLE = "takesArguments" ,
		ARGUMENT_TEXT_VARIABLE = "argumentDialogueText" ,
		TOOLTIP_VARIABLE = "tooltip" ,
		STATEFUL_VARIABLE = "stateful" ,
		EXPORT_FUNCTION = "export";

	//longest traceback line and most lines shown in an error notification; the whole traceback goes to the log
	private static final int MAX_LINE_LENGTH = 110 , MAX_LINES = 14;

	private ScriptApi() {}

	/**
	 * Returns the name of the function a script must define: its file name without {@code .py}.
	 *
	 * @param fileName file name of a script
	 * @return Name of the script's function.
	 */
	public static String functionName(String fileName) {

		return fileName.endsWith(".py") ? fileName.substring(0 , fileName.length() - 3) : fileName;

	}

	/**
	 * Returns the starting text of a new script of the given type: the API version, the function named after the file and an empty event or
	 * brush, with CRLF line endings like the bundled scripts.
	 *
	 * @param type type of the script
	 * @param functionName name of the script's file without {@code .py}
	 * @return Text of the new script.
	 */
	public static String template(ScriptType type , String functionName) {

		String event = functionName + "Event";
		String text = switch(type) {
			case ARTBOARD -> """
				'''
				What this script does. See __ExampleArtboardScript.py for how artboard scripts work.
				'''
				from cs.csss.editor.event import CSSSEvent

				scriptApiVersion = %1$d

				def %2$s(artboard , editor):
					return %3$s(artboard)

				class %3$s(CSSSEvent):
					def __init__(self , artboard):
						#True: it changes pixels, so it runs on the render thread. False: it can be undone
						super(%3$s , self).__init__(True , False)
						self.artboard = artboard

					def _do(self):
						pass

					def undo(self):
						pass
				""";
			case PROJECT -> """
				'''
				What this script does. See __ExampleProjectScript.py for how project scripts work.
				'''
				from cs.csss.editor.event import CSSSEvent

				scriptApiVersion = %1$d

				def %2$s(project , editor):
					return %3$s(project)

				class %3$s(CSSSEvent):
					def __init__(self , project):
						#True: it changes pixels, so it runs on the render thread. False: it can be undone
						super(%3$s , self).__init__(True , False)
						self.project = project

					def _do(self):
						pass

					def undo(self):
						pass
				""";
			case BRUSH -> """
				'''
				What this brush does. See __SimpleBrush.py for how brush scripts work.
				'''
				from cs.csss.engine import Control
				from cs.csss.editor.brush import CSSSBrush
				from cs.csss.editor.event import CSSSEvent

				scriptApiVersion = %1$d
				tooltip = "What this brush does."
				stateful = False

				def %2$s(tooltip , stateful):
					return %2$sBrush(tooltip , stateful)

				class %2$sBrush(CSSSBrush):
					def canUse(self , artboard , editor , xIndex , yIndex):
						return Control.ARTBOARD_INTERACT.struck()

					def use(self , artboard , editor , xIndex , yIndex):
						return %3$s(artboard , xIndex , yIndex)

				class %3$s(CSSSEvent):
					def __init__(self , artboard , xIndex , yIndex):
						super(%3$s , self).__init__(True , False)
						self.artboard = artboard
						self.xIndex = xIndex
						self.yIndex = yIndex

					def _do(self):
						pass

					def undo(self):
						pass
				""";
			case EXPORTER -> """
				'''
				What this exporter writes. See ExportRaw.py for how exporter scripts work.
				'''
				scriptApiVersion = %1$d

				def export(filepath , pixelData , width , height , channels):
					pass
				""";
		};

		return String.format(text , VERSION , functionName , event).replace("\n" , "\r\n");

	}

	/**
	 * Splits text typed as a script's arguments. Arguments are separated by any run of whitespace, and double quotes group words into one
	 * argument, so {@code a "b c"  d} gives {@code a}, {@code b c} and {@code d}. A quote left open runs to the end of the text.
	 *
	 * @param typed text the user typed
	 * @return The arguments, which may be empty.
	 */
	public static List<String> splitArguments(String typed) {

		ArrayList<String> arguments = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		boolean quoted = false , started = false;

		for(int i = 0 ; i < typed.length() ; i++) {

			char x = typed.charAt(i);

			if(x == '"') {

				quoted = !quoted;
				//a pair of quotes with nothing between them is still an argument
				started = true;

			} else if(!quoted && Character.isWhitespace(x)) {

				if(started) arguments.add(current.toString());
				current.setLength(0);
				started = false;

			} else {

				current.append(x);
				started = true;

			}

		}

		if(started) arguments.add(current.toString());
		return arguments;

	}

	/**
	 * Describes an error raised by a script: the Python traceback for a Python error, otherwise the Java exception and its message.
	 *
	 * @param error an error
	 * @return Description of {@code error}, which may span several lines.
	 */
	public static String describe(Throwable error) {

		if(error instanceof PyException) return error.toString().strip();
		return error.toString();

	}

	/**
	 * Shortens a description from {@link #describe(Throwable)} to fit a notification: its last lines, each cut to a readable length, with
	 * tabs as spaces. The end of a traceback names the error and where it happened, so the end is kept.
	 *
	 * @param description an error description
	 * @return The shortened description.
	 */
	public static String shorten(String description) {

		String[] lines = description.replace("\t" , "    ").replace("\r" , "").split("\n");
		int first = Math.max(0 , lines.length - MAX_LINES);
		StringBuilder shortened = new StringBuilder();
		if(first > 0) shortened.append("...\n");

		for(int i = first ; i < lines.length ; i++) {

			String line = lines[i];
			if(line.length() > MAX_LINE_LENGTH) line = line.substring(0 , MAX_LINE_LENGTH - 3) + "...";
			shortened.append(line);
			if(i < lines.length - 1) shortened.append('\n');

		}

		return shortened.toString();

	}

}
