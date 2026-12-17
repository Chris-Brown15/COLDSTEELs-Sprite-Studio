package cs.csss.editor;

import java.util.ArrayList;

import cs.csss.engine.LookupPixel;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.Layer;
import cs.csss.project.NonVisualLayer;
import cs.csss.project.VisualLayer;

/**
 * Works out which grids of pixels the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush} draws for lifted contents that come
 * from several layers. Each is drawn as its own {@link SelectionAreaRenders render}, so the layers show through one another as they do on
 * the artboard.
 */
public final class RegionPreview {

	/**
	 * One grid to draw and the palette its lookups are into.
	 *
	 * @param grid lookups indexed {@code [row][column]} from the bottom left, {@code null} where there is no pixel
	 * @param palette the palette of the layer the grid came from
	 */
	public record Quad(LookupPixel[][] grid , ArtboardPalette palette) {}

	private RegionPreview() {}

	/**
	 * Returns the grids to draw for the given contents, from the lowest to the highest.
	 * <p>
	 * 	An artboard always shows its visual layers on top of one another, so the result starts with the grids of the visual layers, lowest
	 * 	rank first. An artboard whose active layer is nonvisual shows that layer's values over them, so its grid comes last. Layers that are
	 * 	hidden are not shown on the artboard, so they are left out, and so are nonvisual layers that aren't active.
	 * </p>
	 *
	 * @param layers the layers the contents are from, with the highest ranked visual layer first
	 * @param grids the contents of each layer, indexed {@code [layer][row][column]}; a layer with {@code null} contents is left out
	 * @param active the active layer of the artboard
	 * @return New array of the grids to draw, bottom first; may be empty.
	 */
	public static Quad[] stack(Layer[] layers , LookupPixel[][][] grids , Layer active) {

		ArrayList<Quad> shown = new ArrayList<>();

		for(int i = layers.length - 1 ; i >= 0 ; i--) {

			if(layers[i] instanceof VisualLayer && !layers[i].hiding() && grids[i] != null) shown.add(new Quad(grids[i] , layers[i].palette()));

		}

		if(active instanceof NonVisualLayer && !active.hiding()) for(int i = 0 ; i < layers.length ; i++) {

			if(layers[i] == active && grids[i] != null) shown.add(new Quad(grids[i] , layers[i].palette()));

		}

		return shown.toArray(Quad[]::new);

	}

}
