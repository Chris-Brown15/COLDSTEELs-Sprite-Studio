package cs.csss.editor.brush;

import java.util.function.Consumer;

import cs.csss.editor.Editor;
import cs.csss.editor.SelectionBox;
import cs.csss.editor.event.AddSubregionEvent;
import cs.csss.editor.event.CSSSEvent;
import cs.csss.engine.Control;
import cs.csss.project.Artboard;
import cs.csss.project.PaletteArtboard;
import cs.csss.project.PaletteSet;
import cs.csss.project.Subregion;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Brush for marking subregions of the palette in the palette editor. Dragging with {@link Control#ARTBOARD_INTERACT} outlines a rectangle
 * of cells, which becomes a new subregion when the drag ends. Subregions are renamed, resized and removed in the inspector.
 */
public class SubregionBrush extends CSSSBrush {

	//the palette the drag is on, and the cells from the one it began at to the one under the cursor
	private PaletteArtboard canvas;
	private boolean dragging = false , ready = false;
	private final SelectionBox box = new SelectionBox();

	private float worldUnitsPerScreenPixel = 1f;
	private final float[] screenToWorld = new float[2];

	private final int[] cursorPixel = new int[2];
	private final Consumer<SCNanoVGFrame> preview = this::drawPreview;

	/**
	 * Creates the subregion brush.
	 */
	public SubregionBrush() {

		super("Drag a rectangle over the palette to mark a subregion, where one part of the art lives. Only in the palette editor." , true);

	}

	@Override public CSSSEvent use(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		ready = false;
		PaletteSet set = canvas.paletteSet();
		Subregion region = new Subregion(newName(set) , box.leftX() , box.bottomY() , box.width() , box.height());
		box.clear();
		return new AddSubregionEvent(set , region);

	}

	@Override public boolean canUse(Artboard artboard , Editor editor , int xIndex , int yIndex) {

		return ready && canvas != null;

	}

	@Override public void update(Artboard artboard , Editor editor) {

		if(!(artboard instanceof PaletteArtboard asCanvas)) {

			dragging = false;
			return;

		}

		float[] cursor = editor.cursorCoords();
		artboard.worldToPixelIndices(cursor[0] , cursor[1] , cursorPixel);

		Control drag = Control.ARTBOARD_INTERACT;
		if(drag.struck()) {

			if(!editor.cursorInBoundsForBrush() || !artboard.isCursorInBounds(cursor)) return;
			dragging = true;
			ready = false;
			canvas = asCanvas;
			box.begin(asCanvas , cursorPixel[0] , cursorPixel[1]);

		}

		if(!dragging) return;

		float originX = editor.screenToWorld(0 , 0 , screenToWorld)[0];
		worldUnitsPerScreenPixel = Math.abs(editor.screenToWorld(1 , 0 , screenToWorld)[0] - originX);

		box.dragTo(cursorPixel[0] , cursorPixel[1]);
		editor.pushNanoRenderCallback(preview);
		if(!drag.pressed()) {

			dragging = false;
			ready = true;

		}

	}

	private void drawPreview(SCNanoVGFrame frame) {

		box.render(frame , worldUnitsPerScreenPixel);

	}

	//"Region n" for the lowest n no subregion is named
	private static String newName(PaletteSet set) {

		for(int n = set.subregions().size() + 1 ; ; n++) {

			String name = "Region " + n;
			boolean taken = false;
			for(Subregion x : set.subregions()) if(x.name().equals(name)) taken = true;
			if(!taken) return name;

		}

	}

}
