package cs.csss.editor.brush;

import cs.csss.editor.BreakApartBrushTarget;
import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.NOPEvent;
import cs.csss.engine.Control;
import cs.csss.project.Artboard;

/**
 * Brush used while a group of the break apart menu has Select By Brush ticked, and the only brush that can be used then. It passes clicks to
 * the menu, which adds or removes selectors of the brushing group on its grid. Nothing it does is undoable: the menu's settings aren't part of
 * the project until Break Apart is pressed. Clicks are handled in {@link #update}, since they don't edit the artboard.
 */
public class Select_SelectorBrush extends CSSSBrush {

	/**
	 * Creates a select selector brush.
	 */
	public Select_SelectorBrush() {

		super("Click a cell of the brushed group's grid to add a selector, or click one of its selectors to remove it. Drag to add or remove many." , true);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return new NOPEvent();

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return false;

	}

	@Override public void update(Artboard artboard , Editor editor) {

		BreakApartBrushTarget target = editor.breakApartBrushTarget();
		if(target == null) return;

		boolean overCanvas = editor.cursorInBoundsForBrush();
		float[] cursor = editor.cursorCoords();
		target.hover(cursor[0] , cursor[1] , overCanvas);
		if(!overCanvas) return;

		if(Control.ARTBOARD_INTERACT.struck()) target.press(cursor[0] , cursor[1]);
		else if(Control.ARTBOARD_INTERACT.pressed()) target.drag(cursor[0] , cursor[1]);

	}

}
