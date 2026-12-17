package cs.csss.editor;

import org.joml.Matrix4f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.event.AddTextNoteEvent;
import cs.csss.editor.event.MoveTextNoteEvent;
import cs.csss.engine.Control;
import cs.csss.project.CSSSProject;
import cs.csss.project.TextNote;
import cs.csss.ui.menus.Dialogue;

/**
 * Moves a text note with the cursor until a left click places it, either a new note, which is then added to the project, or one of the
 * project's notes being moved. Escape cancels. While placing, brushes are not used, so the click only places the note.
 */
public class TextNotePlacer {

	private TextNote placing;
	private CSSSProject project;
	private boolean isNew;
	private int startLeftX , startBottomY;

	private volatile boolean active = false;

	/**
	 * Starts placing a new note, which this placer owns until it is placed or cancelled.
	 *
	 * @param project the project to add the note to
	 * @param note a note that is not in {@code project}
	 */
	@RenderThreadOnly public void startNew(CSSSProject project , TextNote note) {

		cancel();
		start(project , note , true);

	}

	/**
	 * Starts moving a note of the project.
	 *
	 * @param project the project
	 * @param note a note of {@code project}
	 */
	@RenderThreadOnly public void startMove(CSSSProject project , TextNote note) {

		cancel();
		start(project , note , false);

	}

	private void start(CSSSProject project , TextNote note , boolean isNew) {

		this.project = project;
		this.placing = note;
		this.isNew = isNew;
		startLeftX = note.leftX();
		startBottomY = note.bottomY();
		active = true;

	}

	/**
	 * Returns whether a note is being placed.
	 *
	 * @return {@code true} if a note is following the cursor.
	 */
	public boolean active() {

		return active;

	}

	/**
	 * Moves the note to the cursor, and places it on a left click or cancels it on escape.
	 *
	 * @param editor the editor
	 */
	@RenderThreadOnly public void update(Editor editor) {

		if(!active) return;

		//a different project was loaded, or the moved note was removed, for example by an undo
		if(editor.project() != project || (!isNew && !project.hasTextNote(placing))) {

			cancel();
			return;

		}

		if(Dialogue.numberOpenDialogues() == 0 && Control.SELECTION_CANCEL.struck()) {

			cancel();
			return;

		}

		//centered on the cursor, snapped to whole pixels
		float[] cursor = editor.cursorCoords();
		int leftX = (int)Math.floor(cursor[0] - placing.width() / 2f);
		int bottomY = (int)Math.floor(cursor[1] - placing.height() / 2f);
		placing.moveTo(leftX , bottomY);

		if(!editor.cursorInBoundsForBrush() || !Control.ARTBOARD_INTERACT.struck()) return;

		if(isNew) editor.eventPush(new AddTextNoteEvent(project , placing));
		else editor.eventPush(new MoveTextNoteEvent(placing , startLeftX , startBottomY , leftX , bottomY));

		end();

	}

	/**
	 * Stops placing, freeing a new note or putting a moved note back where it was.
	 */
	@RenderThreadOnly public void cancel() {

		if(!active) return;

		if(isNew) placing.shutDown();
		else placing.moveTo(startLeftX , startBottomY);

		end();

	}

	private void end() {

		active = false;
		placing = null;
		project = null;

	}

	/**
	 * Draws a new note being placed. A moved note is drawn by its project.
	 *
	 * @param projection projection matrix of the camera
	 * @param view view matrix of the camera
	 */
	@RenderThreadOnly public void render(Matrix4f projection , Matrix4f view) {

		if(active && isNew) placing.render(projection , view);

	}

}
