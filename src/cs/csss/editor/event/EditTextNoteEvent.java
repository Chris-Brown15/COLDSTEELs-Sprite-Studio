package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.engine.TextSettings;
import cs.csss.project.TextNote;

/**
 * Event for changing the text of a text note or how it looks.
 */
public class EditTextNoteEvent extends CSSSEvent {

	private final TextNote note;
	private final TextSettings previous , next;

	/**
	 * Creates an edit text note event.
	 *
	 * @param note the note to change
	 * @param next the new settings of {@code note}
	 */
	public EditTextNoteEvent(TextNote note , TextSettings next) {

		super(true , false);
		this.note = Objects.requireNonNull(note);
		this.previous = note.settings();
		this.next = Objects.requireNonNull(next);

	}

	@Override public void _do() {

		note.settings(next);

	}

	@Override public void undo() {

		note.settings(previous);

	}

}
