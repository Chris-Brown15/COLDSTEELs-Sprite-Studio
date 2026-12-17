package cs.csss.project;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.nvq.NonVisualValues;

/**
 * Layer holding nonvisual values of one {@link NonVisualLayerPrototype layer type}. Its pixels are lookups into the layer type's data
 * palette, whose cells hold the values, so it is edited the way visual layers are. An empty texel holds no value.
 */
public class NonVisualLayer extends Layer {

	private final NonVisualLayerPrototype prototype;

	NonVisualLayer(Artboard artboard , NonVisualLayerPrototype prototype) {

		super(prototype.name() , prototype.data , artboard.width() , artboard.height());
		this.prototype = prototype;

	}

	@RenderThreadOnly @Override public void hide(Artboard artboard) {

		withdrawObjects(artboard);

		//the compositor shows the background for a hidden active nonvisual layer
		hiding = true;
		artboard.refreshLayer(this);

	}

	@RenderThreadOnly @Override public void show(Artboard artboard) {

		hiding = false;
		artboard.refreshLayer(this);

		showObjects(artboard);

	}

	@Override public int pixelSizeBytes() {

		return 4;

	}

	@Override public boolean hiding() {

		return hiding;

	}

	@Override public boolean showing() {

		return !hiding;

	}

	@Override public void hiding(boolean hiding) {

		this.hiding = hiding;

	}

	@Override public <T extends Layer> void copy(T otherLayer) {

		layerDataStore.copy(otherLayer.layerDataStore);

	}

	/**
	 * Returns the layer type of this layer.
	 *
	 * @return The layer type.
	 */
	public NonVisualLayerPrototype prototype() {

		return prototype;

	}

	/**
	 * Returns the value of a texel, or {@code null} if it is empty.
	 *
	 * @param x x index of a texel
	 * @param y y index of a texel
	 * @return The value, or {@code null}.
	 */
	public Long valueAt(int x , int y) {

		LayerPixel pixel = get(x , y);
		if(pixel == null) return null;
		return NonVisualValues.decode(palette.get(pixel.lookupX , pixel.lookupY) , prototype.signed());

	}

	/**
	 * Returns whether this layer is an instance of the given prototype.
	 *
	 * @param prototype a layer type
	 * @return {@code true} if this layer is an instance of the given prototype.
	 */
	public boolean isInstanceOfPrototype(NonVisualLayerPrototype prototype) {

		return this.prototype == prototype;

	}

}
