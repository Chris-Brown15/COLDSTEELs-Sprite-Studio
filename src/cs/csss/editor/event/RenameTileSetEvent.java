package cs.csss.editor.event;

import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;

/**
 * Renames a tile set.
 */
public class RenameTileSetEvent extends CSSSEvent {

	private final CSSSProject project;
	private final TileSet set;
	private final String oldName , newName;

	/**
	 * Creates a rename tile set event.
	 *
	 * @param project the project of {@code set}
	 * @param set a tile set
	 * @param newName its new name
	 */
	public RenameTileSetEvent(CSSSProject project , TileSet set , String newName) {

		super(false , false);
		this.project = project;
		this.set = set;
		oldName = set.name();
		this.newName = newName;

	}

	@Override public void _do() {

		project.renameTileSet(set , newName);

	}

	@Override public void undo() {

		project.renameTileSet(set , oldName);

	}

}
