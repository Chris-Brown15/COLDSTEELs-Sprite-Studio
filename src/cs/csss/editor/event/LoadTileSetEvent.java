package cs.csss.editor.event;

import java.util.function.Consumer;

import cs.csss.engine.Logging;
import cs.csss.project.CSSSProject;
import cs.csss.project.TileLibrary;

/**
 * Loads a tile set into the project's tile library. Undoing it unloads the set, which nothing can use by then, since the edits that used it
 * were undone first.
 */
public class LoadTileSetEvent extends CSSSEvent {

	private final CSSSProject project;
	private final TileLibrary.Source source;
	private final Consumer<TileLibrary.Entry> onFirstLoad;
	private TileLibrary.Entry entry;
	private boolean loadedOnce = false;

	/**
	 * Creates a load tile set event.
	 *
	 * @param project the project
	 * @param source what to load, whose set ID isn't loaded
	 * @param onFirstLoad told the entry the first time the set loads, such as to report problems, or {@code null}
	 */
	public LoadTileSetEvent(CSSSProject project , TileLibrary.Source source , Consumer<TileLibrary.Entry> onFirstLoad) {

		super(true , false);
		this.project = project;
		this.source = source;
		this.onFirstLoad = onFirstLoad;

	}

	@Override public void _do() {

		try {

			entry = project.tileLibrary().load(project , source);
			if(!loadedOnce && onFirstLoad != null) onFirstLoad.accept(entry);
			loadedOnce = true;

		} catch(RuntimeException e) {

			//checked before the event is made; only a set loaded meanwhile could get here
			Logging.syserrln("The tile set couldn't be loaded: " + e.getMessage());
			entry = null;

		}

	}

	@Override public void undo() {

		if(entry != null) project.tileLibrary().unload(entry);
		entry = null;

	}

}
