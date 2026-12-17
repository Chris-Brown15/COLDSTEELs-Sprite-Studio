package cs.csss.editor.event;

import java.util.Objects;

import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;

/**
 * Event for renaming an artboard. Undoing restores the previous name.
 */
public class RenameArtboardEvent extends CSSSEvent {

	private final CSSSProject project;
	private final Artboard artboard;
	private final String previousName;
	private final String newName;

	/**
	 * Creates a new rename artboard event.
	 *
	 * @param project the project
	 * @param artboard the artboard to rename; for a shallow copy, its source is renamed
	 * @param newName the new name
	 *
	 * @throws NullPointerException if any parameter is <code>null</code>.
	 */
	public RenameArtboardEvent(CSSSProject project , Artboard artboard , String newName) {

		super(false , false);
		this.project = Objects.requireNonNull(project);
		this.artboard = project.isCopy(Objects.requireNonNull(artboard)) ? project.getSource(artboard) : artboard;
		this.newName = Objects.requireNonNull(newName);
		this.previousName = this.artboard.name;

	}

	@Override public void _do() {

		project.renameArtboard(artboard , newName);

	}

	@Override public void undo() {

		project.renameArtboard(artboard , previousName);

	}

}
