package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.TextNote;

/**
 * Event for moving a text note.
 */
public class MoveTextNoteEvent extends CSSSEvent {

	private final TextNote note;
	private final int
		previousLeftX ,
		previousBottomY ,
		nextLeftX ,
		nextBottomY;

	/**
	 * Creates a move text note event.
	 *
	 * @param note the note to move
	 * @param previousLeftX world x coordinate of the left side of {@code note} before the move
	 * @param previousBottomY world y coordinate of the bottom of {@code note} before the move
	 * @param nextLeftX world x coordinate of the left side of {@code note} after the move
	 * @param nextBottomY world y coordinate of the bottom of {@code note} after the move
	 */
	public MoveTextNoteEvent(TextNote note , int previousLeftX , int previousBottomY , int nextLeftX , int nextBottomY) {

		super(true , false);
		this.note = Objects.requireNonNull(note);
		this.previousLeftX = previousLeftX;
		this.previousBottomY = previousBottomY;
		this.nextLeftX = nextLeftX;
		this.nextBottomY = nextBottomY;

	}

	@Override public void _do() {

		note.moveTo(nextLeftX , nextBottomY);

	}

	@Override public void undo() {

		note.moveTo(previousLeftX , previousBottomY);

	}

}
