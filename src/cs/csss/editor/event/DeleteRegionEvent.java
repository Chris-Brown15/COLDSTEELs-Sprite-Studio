package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;

/**
 * Deletes a region of pixels from the active layer, or from a set of layers at once. Layers that are locked are left alone, and layers
 * that have since left the artboard are skipped.
 */
@RenderThreadOnly public class DeleteRegionEvent extends CSSSEvent {

	private final Artboard artboard;
	private final int
		xIndex ,
		yIndex ,
		width ,
		height
	;

	//null means the active layer when the event runs
	private final Layer[] layers;
	private final LayerPixel[][][] regions;
	private final boolean[][] mask;

	/**
	 * Creates a delete region event for the active layer.
	 *
	 * @param artboard — artboard to delete from
	 * @param xIndex — left x coordinate of the region to remove from
	 * @param yIndex — bottom y coordinate of the region to remove from
	 * @param width — width of the region to remove from
	 * @param height — height of the region to remove from
	 * @param region — previous region of the artboard, for undoing
	 */
	public DeleteRegionEvent(Artboard artboard , int xIndex , int yIndex , int width , int height , LayerPixel[][] region) {

		this(artboard , null , xIndex , yIndex , width , height , new LayerPixel[][][] {region} , null);

	}

	/**
	 * Creates a delete region event for a set of layers, remembering what each holds in the region for undoing.
	 *
	 * @param artboard — artboard to delete from
	 * @param layers — layers of {@code artboard} to delete from, hidden ones included
	 * @param xIndex — left x coordinate of the region to remove from
	 * @param yIndex — bottom y coordinate of the region to remove from
	 * @param width — width of the region to remove from
	 * @param height — height of the region to remove from
	 * @param mask — which positions of the region to remove, indexed {@code [row][column]}, or {@code null} to remove the whole region
	 */
	public DeleteRegionEvent(Artboard artboard , Layer[] layers , int xIndex , int yIndex , int width , int height , boolean[][] mask) {

		this(artboard , layers.clone() , xIndex , yIndex , width , height , snapshots(layers , xIndex , yIndex , width , height) , mask);

	}

	private DeleteRegionEvent(
		Artboard artboard ,
		Layer[] layers ,
		int xIndex ,
		int yIndex ,
		int width ,
		int height ,
		LayerPixel[][][] regions ,
		boolean[][] mask
	) {

		super(true , false);

		this.artboard = artboard;
		this.layers = layers;
		this.regions = regions;
		this.mask = mask;

		this.xIndex = xIndex;
		this.yIndex = yIndex;
		this.width = width;
		this.height = height;

	}

	private static LayerPixel[][][] snapshots(Layer[] layers , int xIndex , int yIndex , int width , int height) {

		LayerPixel[][][] regions = new LayerPixel[layers.length][][];
		for(int i = 0 ; i < layers.length ; i++) regions[i] = layers[i].get(xIndex , yIndex , width , height);
		return regions;

	}

	private Layer layerAt(int i) {

		if(layers == null) return artboard.activeLayer();
		return EventLayers.live(artboard , layers[i]) ? layers[i] : null;

	}

	@Override public void _do() {

		for(int i = 0 ; i < regions.length ; i++) {

			Layer layer = layerAt(i);
			if(layer == null) continue;

			if(mask == null) artboard.removePixelsFrom(layer , xIndex , yIndex , width , height);
			else removeMasked(layer , xIndex , yIndex , mask);

		}

		artboard.refreshImage(xIndex , yIndex , width , height);

	}

	@Override public void undo() {

		for(int i = 0 ; i < regions.length ; i++) {

			Layer layer = layerAt(i);
			if(layer != null) artboard.putColorsInLayer(layer , xIndex , yIndex , width , height , regions[i]);

		}

		artboard.refreshImage(xIndex , yIndex , width , height);

	}

	/**
	 * Removes the modifications of {@code layer} at the positions of the region that {@code mask} selects. Nothing is removed if the layer is
	 * locked.
	 */
	static void removeMasked(Layer layer , int leftX , int bottomY , boolean[][] mask) {

		if(layer.locked()) return;

		for(int row = 0 ; row < mask.length ; row++) for(int col = 0 ; col < mask[row].length ; col++) {

			if(mask[row][col] && layer.containsModificationTo(leftX + col , bottomY + row)) layer.remove(leftX + col , bottomY + row);

		}

	}

}
