package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;

/**
 * Adds a subregion to the palettes of a project. Undoing removes it.
 */
@RenderThreadOnly public class AddSubregionEvent extends CSSSEvent {

	private final PaletteSet set;
	private final Subregion subregion;
	private int index = -1;

	/**
	 * Creates an add subregion event.
	 *
	 * @param set the palette set to add to
	 * @param subregion the new subregion
	 */
	public AddSubregionEvent(PaletteSet set , Subregion subregion) {

		super(true , false);
		this.set = set;
		this.subregion = subregion;

	}

	@Override public void _do() {

		if(index == -1) index = set.subregions().size();
		set.addSubregion(index , subregion);

	}

	@Override public void undo() {

		set.removeSubregion(subregion);

	}

}
