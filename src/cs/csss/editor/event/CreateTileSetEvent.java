/**
 * Copyright (c) 2026 STEEL Softworks LLC, all rights reserved.
 */
package cs.csss.editor.event;

import cs.csss.project.CSSSProject;
import cs.csss.project.TileSet;

/**
 * Adds a new tile set to a project and makes it current. Redoing it adds the same tile set, so events made after it stay valid.
 */
public class CreateTileSetEvent extends CSSSEvent {

	private final CSSSProject project;
	private final TileSet set;
	private final TileSet previousCurrent;

	/**
	 * Creates a create tile set event.
	 *
	 * @param project the project to add to
	 * @param tileSetName name of the new tile set
	 */
	public CreateTileSetEvent(CSSSProject project , String tileSetName) {

		super(false , false);
		this.project = project;
		set = new TileSet(tileSetName);
		previousCurrent = project.currentTileSet();

	}

	/**
	 * Returns the tile set this event adds.
	 *
	 * @return The tile set.
	 */
	public TileSet set() {

		return set;

	}

	@Override public void _do() {

		project.addTileSet(project.numberTileSets() , set);
		project.currentTileSet(set);

	}

	@Override public void undo() {

		project.removeTileSet(set);
		project.currentTileSet(previousCurrent);

	}

}
