package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.CSSSProject;
import cs.csss.project.TextNote;

/**
 * Event for removing a text note from a project. While done, this event owns the note, which is freed once the event can no longer be
 * undone.
 */
public class RemoveTextNoteEvent extends CSSSMemoryEvent {

	private final CSSSProject project;
	private final TextNote note;

	/**
	 * Creates a remove text note event.
	 *
	 * @param project the project
	 * @param note a note of {@code project}
	 */
	public RemoveTextNoteEvent(CSSSProject project , TextNote note) {

		super(true , false , SHUTDOWN_ON_REMOVE_FROM_UNDO);
		this.project = Objects.requireNonNull(project);
		this.note = Objects.requireNonNull(note);

	}

	@Override public void _do() {

		project.removeTextNote(note);

	}

	@Override public void undo() {

		project.addTextNote(note);

	}

	@Override public void shutDown() {

		//a note back in the project belongs to the project
		if(!project.hasTextNote(note)) note.shutDown();

	}

	@Override public boolean isFreed() {

		return note.isFreed();

	}

}
