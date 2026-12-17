package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;

/**
 * Removes a subregion from the palettes of a project. The colors inside it stay, and become ordinary cells. Undoing puts it back where it
 * was in the list.
 */
@RenderThreadOnly public class RemoveSubregionEvent extends CSSSEvent {

	private final PaletteSet set;
	private final Subregion subregion;
	private int index = -1;

	/**
	 * Creates a remove subregion event.
	 *
	 * @param set the palette set to remove from
	 * @param subregion a subregion of {@code set}
	 */
	public RemoveSubregionEvent(PaletteSet set , Subregion subregion) {

		super(true , false);
		this.set = set;
		this.subregion = subregion;

	}

	@Override public void _do() {

		index = set.removeSubregion(subregion);

	}

	@Override public void undo() {

		if(index != -1) set.addSubregion(index , subregion);

	}

}
