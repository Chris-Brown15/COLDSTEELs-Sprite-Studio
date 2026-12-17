package cs.csss.editor.event;

import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;

/**
 * Removes a tile set from a project. Its artboards, and tiles placed from it, aren't affected.
 */
public class DeleteTileSetEvent extends CSSSEvent {

	private final CSSSProject project;
	private final TileSet set;
	private final TileSet previousCurrent;
	private int index;

	/**
	 * Creates a delete tile set event.
	 *
	 * @param project the project to remove from
	 * @param set a tile set of {@code project}
	 */
	public DeleteTileSetEvent(CSSSProject project , TileSet set) {

		super(false , false);
		this.project = project;
		this.set = set;
		previousCurrent = project.currentTileSet();

	}

	@Override public void _do() {

		index = project.removeTileSet(set);

	}

	@Override public void undo() {

		project.addTileSet(index , set);
		project.currentTileSet(previousCurrent);

	}

}
