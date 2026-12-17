package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.TextNote;

/**
 * Event for hiding or showing a text note.
 */
public class HideTextNoteEvent extends CSSSEvent {

	private final TextNote note;
	private final boolean hide;

	/**
	 * Creates a hide text note event.
	 *
	 * @param note the note to hide or show
	 * @param hide {@code true} to hide {@code note}, {@code false} to show it
	 */
	public HideTextNoteEvent(TextNote note , boolean hide) {

		super(true , false);
		this.note = Objects.requireNonNull(note);
		this.hide = hide;

	}

	@Override public void _do() {

		note.hidden(hide);

	}

	@Override public void undo() {

		note.hidden(!hide);

	}

}
