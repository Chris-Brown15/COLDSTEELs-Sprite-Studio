package cs.csss.editor.event;

import java.util.List;

import cs.csss.project.TileSet;
import net.ss.tiles.Terrain;
import net.ss.tiles.TileGroup;

/**
 * Changes an authored tile set's groups or terrains, such as renaming a group or editing a terrain. It keeps both lists as they were and as
 * they become, so undo and redo put either back whole. The set's tiles aren't touched.
 */
public class TileSetChangeEvent extends CSSSEvent {

	private final TileSet set;
	private final List<TileGroup> groupsBefore , groupsAfter;
	private final List<Terrain> terrainsBefore , terrainsAfter;

	/**
	 * Creates an event that gives a set new groups and terrains.
	 *
	 * @param set a tile set
	 * @param groups its groups after the change
	 * @param terrains its terrains after the change
	 */
	public TileSetChangeEvent(TileSet set , List<TileGroup> groups , List<Terrain> terrains) {

		super(false , false);
		this.set = set;
		groupsBefore = set.groups();
		terrainsBefore = set.terrains();
		groupsAfter = List.copyOf(groups);
		terrainsAfter = List.copyOf(terrains);

	}

	@Override public void _do() {

		set.groups(groupsAfter);
		set.terrains(terrainsAfter);

	}

	@Override public void undo() {

		set.groups(groupsBefore);
		set.terrains(terrainsBefore);

	}

}
