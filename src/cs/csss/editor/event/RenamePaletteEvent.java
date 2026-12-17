package cs.csss.editor.event;

import cs.csss.project.PaletteSet;
import cs.csss.project.PaletteSet.Entry;

/**
 * Renames a palette of a project. Undoing restores its old name.
 */
public class RenamePaletteEvent extends CSSSEvent {

	private final PaletteSet set;
	private final Entry entry;
	private final String oldName , newName;

	/**
	 * Creates a rename palette event.
	 *
	 * @param set the palette set {@code entry} belongs to
	 * @param entry a palette
	 * @param name its new name
	 */
	public RenamePaletteEvent(PaletteSet set , Entry entry , String name) {

		super(false , false);
		this.set = set;
		this.entry = entry;
		oldName = entry.name();
		newName = name;

	}

	@Override public void _do() {

		set.rename(entry , newName);

	}

	@Override public void undo() {

		set.rename(entry , oldName);

	}

}
