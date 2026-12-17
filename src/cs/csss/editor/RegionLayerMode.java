package cs.csss.editor;

import java.util.ArrayList;
import java.util.Iterator;

import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.PaletteArtboard;

/**
 * Which layers of an artboard the {@link cs.csss.editor.brush.Select_AreaBrush Select Area brush}'s operations (copy, cut, delete, move,
 * scale and rotate) act on. Painting is not affected by this; it always goes to the active layer.
 */
public enum RegionLayerMode {

	/**
	 * Only the active layer.
	 */
	ACTIVE_ONLY("Active Layer Only") ,

	/**
	 * Every layer that isn't locked, visual and nonvisual alike. Hidden layers are included and stay hidden.
	 */
	ALL_UNLOCKED("All Unlocked Layers");

	private final String label;

	private RegionLayerMode(String label) {

		this.label = label;

	}

	/**
	 * Returns the name shown for this mode.
	 *
	 * @return Name of this mode.
	 */
	public String label() {

		return label;

	}

	/**
	 * Returns the layers of {@code artboard} this mode applies to. The palette editor's canvas has a single layer, so it is always just
	 * that layer.
	 * <p>
	 * 	{@link #ACTIVE_ONLY} always returns the active layer, even if it is locked, since reading it is fine and the operations decide
	 * 	whether they may write. {@link #ALL_UNLOCKED} returns the visual layers from the highest rank down, then the nonvisual layers,
	 * 	skipping locked layers. It may be empty.
	 * </p>
	 *
	 * @param artboard an artboard
	 * @return New array of the layers to operate on.
	 */
	public Layer[] layersOf(Artboard artboard) {

		if(this == ACTIVE_ONLY || artboard instanceof PaletteArtboard) return new Layer[] {artboard.activeLayer()};

		ArrayList<Layer> layers = new ArrayList<>();
		Iterator<Layer> all = artboard.layers();
		while(all.hasNext()) {

			Layer next = all.next();
			if(!next.locked()) layers.add(next);

		}

		return layers.toArray(Layer[]::new);

	}

}
