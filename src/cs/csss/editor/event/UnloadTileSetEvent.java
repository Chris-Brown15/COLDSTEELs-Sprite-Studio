package cs.csss.editor.event;

import cs.csss.project.CSSSProject;
import cs.csss.project.TileLibrary;

/**
 * Unloads a tile set no level uses from the project's tile library. Undoing it loads the set again from the files it was loaded from.
 */
public class UnloadTileSetEvent extends CSSSEvent {

	private final CSSSProject project;
	private TileLibrary.Entry entry;
	private int index;

	/**
	 * Creates an unload tile set event.
	 *
	 * @param project the project
	 * @param entry a loaded set's entry, which no level uses
	 */
	public UnloadTileSetEvent(CSSSProject project , TileLibrary.Entry entry) {

		super(true , false);
		this.project = project;
		this.entry = entry;

	}

	@Override public void _do() {

		index = project.tileLibrary().entries().indexOf(entry);
		if(index < 0) return;
		project.tileLibrary().unload(entry);

	}

	@Override public void undo() {

		if(index >= 0) entry = project.tileLibrary().restore(project , entry , index);

	}

}
