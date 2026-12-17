package cs.csss.editor.event;

import cs.csss.project.Artboard;
import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;

/**
 * Adds an artboard to a tile set as its last tile.
 */
public class AddTileEvent extends CSSSEvent {

	private final TileSet set;
	private final EnvironmentTile tile;
	private final EnvironmentTile previousSelected;

	/**
	 * Creates an add tile event.
	 *
	 * @param set a tile set
	 * @param artboard an artboard the set accepts, which isn't a shallow copy
	 */
	public AddTileEvent(TileSet set , Artboard artboard) {

		super(false , false);
		this.set = set;
		tile = new EnvironmentTile(artboard);
		previousSelected = set.selectedTile();

	}

	/** @return the artboard added */
	public Artboard artboard() {

		return tile.board();

	}

	/** @return the tile's ID, given when it was first added */
	public int tileId() {

		return tile.id();

	}

	@Override public void _do() {

		set.addTile(tile);

	}

	@Override public void undo() {

		set.removeTile(tile);
		set.selectedTile(previousSelected);

	}

}
