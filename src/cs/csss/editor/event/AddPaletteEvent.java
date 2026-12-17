package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.PaletteSet;
import cs.csss.project.PaletteSet.Entry;

/**
 * Adds a copy of the shown palette to a project's palettes, to be recolored as a variant. Undoing removes it.
 */
@RenderThreadOnly public class AddPaletteEvent extends CSSSEvent {

	private final PaletteSet set;
	private final String name;
	private Entry entry;
	private int index = -1;

	/**
	 * Creates an add palette event.
	 *
	 * @param set the palette set to add to
	 * @param name name of the new palette
	 */
	public AddPaletteEvent(PaletteSet set , String name) {

		super(true , false);
		this.set = set;
		this.name = name;

	}

	@Override public void _do() {

		//made once, so redoing brings back the same palette with any edits made to it
		if(entry == null) entry = set.copyOfShown(name);
		if(index == -1) index = set.entries().size();
		set.add(index , entry);

	}

	@Override public void undo() {

		set.remove(entry);

	}

}
