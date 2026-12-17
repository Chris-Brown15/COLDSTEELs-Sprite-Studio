package cs.csss.editor.event;

import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.LevelMap;

/**
 * Makes an empty level on an artboard. Undoing it takes the level off the artboard; redoing puts the same level back.
 */
public class MakeLevelEvent extends CSSSEvent {

	private final CSSSProject project;
	private final Artboard artboard;
	private LevelMap level;

	/**
	 * Creates a make level event.
	 *
	 * @param project the project
	 * @param artboard an artboard with no level, which isn't a shallow copy
	 */
	public MakeLevelEvent(CSSSProject project , Artboard artboard) {

		super(true , false);
		this.project = project;
		this.artboard = artboard;

	}

	@Override public void _do() {

		if(artboard.levelMap() != null) return;
		if(level == null) level = project.makeLevel(artboard);
		else {

			artboard.levelMap(level);
			level.drawAll();

		}

	}

	@Override public void undo() {

		if(level == null || artboard.levelMap() != level) return;
		level.withdrawAll();
		artboard.levelMap(null);

	}

}
