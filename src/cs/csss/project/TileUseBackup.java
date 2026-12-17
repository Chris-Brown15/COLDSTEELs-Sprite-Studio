package cs.csss.project;

import java.util.ArrayList;

/**
 * The tile sets an artboard was a tile of, recorded before it is removed from its project, so undoing the removal can put them back as
 * they were, groups and terrains included.
 */
public final class TileUseBackup {

	record SetBackup(TileSet set , TileSet.Snapshot snapshot) {}

	final ArrayList<SetBackup> sets = new ArrayList<>();

	TileUseBackup() {}

}
