package cs.csss.editor.brush;

import cs.csss.editor.Editor;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.editor.event.NOPEvent;
import cs.csss.project.Artboard;

/**
 * The brush the Level Tiles panel uses: it passes the cursor and the buttons to the STEEL's Tiles brush of the current level, which places,
 * erases, paints terrain or picks as the panel says. The primary button does the panel's mode; the secondary button erases.
 */
public class Tiles_Brush extends CSSSBrush {

	/**
	 * Creates the tiles brush.
	 */
	public Tiles_Brush() {

		super("Paints the current artboard's level with the Level Tiles panel's tiles or terrain. Right click erases." , true);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return new NOPEvent();

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return false;

	}

	@Override public void update(Artboard artboard , Editor editor) {

		editor.updateLevelTilesBrush();

	}

}
