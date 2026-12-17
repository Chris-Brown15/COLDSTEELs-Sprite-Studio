package cs.csss.editor.event;

import cs.csss.project.EnvironmentTile;
import cs.csss.project.TileSet;

/**
 * Removes a tile from a tile set, and its entries from the set's groups and terrains. The artboard stays in the project.
 */
public class RemoveTileEvent extends CSSSEvent {

	private final TileSet set;
	private final EnvironmentTile tile;
	private final TileSet.Snapshot before;

	/**
	 * Creates a remove tile event.
	 *
	 * @param set a tile set
	 * @param tile a tile of {@code set}
	 */
	public RemoveTileEvent(TileSet set , EnvironmentTile tile) {

		super(false , false);
		this.set = set;
		this.tile = tile;
		before = set.snapshot();

	}

	@Override public void _do() {

		set.removeTile(tile);
		set.withoutTile(tile.id());

	}

	@Override public void undo() {

		set.restore(before);

	}

}
