package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.CSSSProject;
import cs.csss.project.TextNote;

/**
 * Event for adding a text note to a project. While undone, this event owns the note, which is freed once the event can no longer be
 * redone.
 */
public class AddTextNoteEvent extends CSSSMemoryEvent {

	private final CSSSProject project;
	private final TextNote note;

	/**
	 * Creates an add text note event.
	 *
	 * @param project the project
	 * @param note a note that is not in {@code project}
	 */
	public AddTextNoteEvent(CSSSProject project , TextNote note) {

		super(true , false , SHUTDOWN_ON_REMOVE_FROM_REDO);
		this.project = Objects.requireNonNull(project);
		this.note = Objects.requireNonNull(note);

	}

	@Override public void _do() {

		project.addTextNote(note);

	}

	@Override public void undo() {

		project.removeTextNote(note);

	}

	@Override public void shutDown() {

		//a note back in the project belongs to the project
		if(!project.hasTextNote(note)) note.shutDown();

	}

	@Override public boolean isFreed() {

		return note.isFreed();

	}

	/**
	 * Returns the note this event adds.
	 *
	 * @return The note this event adds.
	 */
	public TextNote note() {

		return note;

	}

}
