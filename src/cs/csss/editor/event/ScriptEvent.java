package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.editor.ScriptErrors;

/**
 * Wraps an event made by a script, so that an error the script raises is shown to the user instead of stopping Sprite Studio, and so that
 * a script event holding memory is shut down like any other {@link CSSSMemoryEvent}. It takes its render and transient flags from the
 * wrapped event. If the wrapped event is a {@code CSSSMemoryEvent}, it is shut down when that event says it should be; otherwise there is
 * nothing to shut down.
 */
public class ScriptEvent extends CSSSMemoryEvent {

	private static byte shutDownCasesOf(CSSSEvent event) {

		if(event instanceof CSSSMemoryEvent memory) return memory.shutDownCases;
		return SHUTDOWN_ON_REMOVE_FROM_UNDO|SHUTDOWN_ON_REMOVE_FROM_REDO;

	}

	private final String scriptName;
	private final CSSSEvent event;
	//set when _do raised, so the matching undo doesn't try to take back what wasn't done
	private volatile boolean failed = false , freed = false;

	/**
	 * Wraps {@code event}, made by the script {@code scriptName}.
	 *
	 * @param scriptName file name of the script, shown with its errors
	 * @param event the event the script made
	 * @throws NullPointerException if either parameter is {@code null}.
	 */
	public ScriptEvent(String scriptName , CSSSEvent event) {

		super(Objects.requireNonNull(event).isRenderEvent , event.isTransientEvent , shutDownCasesOf(event));
		this.scriptName = Objects.requireNonNull(scriptName);
		this.event = event;

	}

	@Override public void _do() {

		try {

			event._do();
			failed = false;

		} catch(Exception e) {

			failed = true;
			ScriptErrors.report(scriptName , e);

		}

	}

	@Override public void undo() {

		if(failed) return;

		try {

			event.undo();

		} catch(Exception e) {

			ScriptErrors.report(scriptName , e);

		}

	}

	@Override public void shutDown() {

		if(freed) return;
		freed = true;
		if(!(event instanceof CSSSMemoryEvent memory)) return;

		try {

			memory.shutDown();

		} catch(Exception e) {

			ScriptErrors.report(scriptName , e);

		}

	}

	@Override public boolean isFreed() {

		return freed;

	}

}
