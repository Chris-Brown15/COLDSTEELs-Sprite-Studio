package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.PaletteSet;
import cs.csss.project.PaletteSet.Entry;

/**
 * Removes a palette other than the primary from a project's palettes. If it was shown, the primary is shown instead. Undoing puts it back
 * where it was.
 */
@RenderThreadOnly public class RemovePaletteEvent extends CSSSEvent {

	private final PaletteSet set;
	private final Entry entry;
	private int index = -1;

	/**
	 * Creates a remove palette event.
	 *
	 * @param set the palette set to remove from
	 * @param entry a palette of {@code set} other than its primary
	 */
	public RemovePaletteEvent(PaletteSet set , Entry entry) {

		super(true , false);
		this.set = set;
		this.entry = entry;

	}

	@Override public void _do() {

		index = set.remove(entry);

	}

	@Override public void undo() {

		if(index != -1) set.add(index , entry);

	}

}
