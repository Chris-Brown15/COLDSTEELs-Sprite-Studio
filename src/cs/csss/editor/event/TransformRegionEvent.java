package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.project.Artboard;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;

/**
 * Moves, scales or rotates a region of the active layer, or of a set of layers at once. The source region is removed, then the already
 * transformed pixels are written at their destination, which may lie partly off the artboard and is clipped. Empty ({@code null})
 * positions of the transformed pixels leave the artboard's pixels beneath them untouched.
 */
@RenderThreadOnly public class TransformRegionEvent extends PasteRegionEvent {

	//null means the active layer when the event runs
	private final Layer[] layers;
	private final LayerPixel[][][] previousSourceContents;
	private final boolean[][] sourceMask;

	private final int
		sourceLeftX ,
		sourceBottomY ,
		sourceWidth ,
		sourceHeight;

	/**
	 * Creates a transform region event for the active layer.
	 *
	 * @param artboard the artboard to modify
	 * @param sourceLeftX left x index of the region to remove
	 * @param sourceBottomY bottom y index of the region to remove
	 * @param sourceWidth width of the region to remove
	 * @param sourceHeight height of the region to remove
	 * @param leftX left x index to write {@code transformed} at, which may be off the artboard
	 * @param bottomY bottom y index to write {@code transformed} at, which may be off the artboard
	 * @param transformed transformed pixels, indexed {@code [row][column]} from the bottom left
	 * @throws IllegalArgumentException if no part of the transformed region lies on {@code artboard}.
	 */
	public TransformRegionEvent(
		Artboard artboard ,
		int sourceLeftX ,
		int sourceBottomY ,
		int sourceWidth ,
		int sourceHeight ,
		int leftX ,
		int bottomY ,
		LookupPixel[][] transformed
	) {

		this(
			artboard , null , sourceLeftX , sourceBottomY , sourceWidth , sourceHeight , null ,
			leftX , bottomY , new LookupPixel[][][] {transformed} , null
		);

	}

	/**
	 * Creates a transform region event for a set of layers.
	 *
	 * @param artboard the artboard to modify
	 * @param layers layers of {@code artboard} to modify, hidden ones included, or {@code null} for the active layer
	 * @param sourceLeftX left x index of the region to remove
	 * @param sourceBottomY bottom y index of the region to remove
	 * @param sourceWidth width of the region to remove
	 * @param sourceHeight height of the region to remove
	 * @param sourceMask which positions of the source region to remove, indexed {@code [row][column]}, or {@code null} for all of them
	 * @param leftX left x index to write the transformed pixels at, which may be off the artboard
	 * @param bottomY bottom y index to write the transformed pixels at, which may be off the artboard
	 * @param transformed transformed pixels, indexed {@code [layer][row][column]} with {@code [layer]} parallel to {@code layers}; see
	 * 					  {@link PasteRegionEvent#PasteRegionEvent(Artboard, Layer[], int, int, LookupPixel[][][], boolean[][])}
	 * @param transformedMask which positions of the transformed pixels to write, or {@code null} for all of them
	 * @throws IllegalArgumentException if no part of the transformed region lies on {@code artboard}.
	 */
	public TransformRegionEvent(
		Artboard artboard ,
		Layer[] layers ,
		int sourceLeftX ,
		int sourceBottomY ,
		int sourceWidth ,
		int sourceHeight ,
		boolean[][] sourceMask ,
		int leftX ,
		int bottomY ,
		LookupPixel[][][] transformed ,
		boolean[][] transformedMask
	) {

		super(artboard , layers , leftX , bottomY , transformed , transformedMask);

		this.layers = layers == null ? null : layers.clone();
		this.sourceMask = sourceMask;
		this.sourceLeftX = sourceLeftX;
		this.sourceBottomY = sourceBottomY;
		this.sourceWidth = sourceWidth;
		this.sourceHeight = sourceHeight;

		previousSourceContents = new LayerPixel[transformed.length][][];
		for(int i = 0 ; i < transformed.length ; i++) {

			Layer layer = layers == null ? artboard.activeLayer() : layers[i];
			previousSourceContents[i] = layer.get(sourceLeftX , sourceBottomY , sourceWidth , sourceHeight);

		}

	}

	private Layer layerAt(int i) {

		if(layers == null) return artboard.activeLayer();
		return EventLayers.live(artboard , layers[i]) ? layers[i] : null;

	}

	@Override public void _do() {

		for(int i = 0 ; i < previousSourceContents.length ; i++) {

			Layer layer = layerAt(i);
			if(layer == null) continue;

			if(sourceMask == null) artboard.removePixelsFrom(layer , sourceLeftX , sourceBottomY , sourceWidth , sourceHeight);
			else DeleteRegionEvent.removeMasked(layer , sourceLeftX , sourceBottomY , sourceMask);

		}

		writeContents();

		artboard.refreshImage(sourceLeftX , sourceBottomY , sourceWidth , sourceHeight);
		refreshWritten();

	}

	@Override public void undo() {

		//both snapshots were taken before _do, so where the regions overlap they agree and the order doesn't matter
		restoreContents();

		for(int i = 0 ; i < previousSourceContents.length ; i++) {

			Layer layer = layerAt(i);
			if(layer != null) {

				artboard.replaceInLayer(layer , sourceLeftX , sourceBottomY , sourceWidth , sourceHeight , previousSourceContents[i]);

			}

		}

		artboard.refreshImage(sourceLeftX , sourceBottomY , sourceWidth , sourceHeight);
		refreshWritten();

	}

}
