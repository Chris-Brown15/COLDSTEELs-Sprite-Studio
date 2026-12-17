package cs.csss.editor.event;

import java.util.List;

import cs.csss.project.LevelMap;
import net.ss.tiles.map.EditBatch;

/**
 * One undoable change to a level: the batches of one brush stroke, or one change from the Level Tiles panel. The batches were applied to
 * the map as they were made, so the first {@link #_do()} does nothing; undo applies their inverses newest first, and redo applies them
 * again in order.
 */
public class TileMapEditEvent extends CSSSEvent {

	private final LevelMap level;
	private final List<EditBatch> batches;
	private boolean applied = true;

	/**
	 * Creates a tile map edit event for batches already applied.
	 *
	 * @param level the level they were applied to
	 * @param batches the batches, in the order they were applied
	 */
	public TileMapEditEvent(LevelMap level , List<EditBatch> batches) {

		super(true , false);
		this.level = level;
		this.batches = List.copyOf(batches);

	}

	@Override public void _do() {

		if(applied) return;
		for(EditBatch batch : batches) level.apply(batch);
		applied = true;

	}

	@Override public void undo() {

		for(int i = batches.size() - 1 ; i >= 0 ; i--) level.apply(batches.get(i).inverse());
		applied = false;

	}

}
