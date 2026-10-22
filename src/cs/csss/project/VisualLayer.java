package cs.csss.project;

import cs.csss.annotation.RenderThreadOnly;

/**
 * Visual layers are layers that contain visual data (pixels). This class implements {@link cs.csss.project.Layer Layer}, which has more 
 * information.
 * 
 * @author Chris Brown
 */
public class VisualLayer extends Layer {

	private int channels;
	
	VisualLayer(Artboard artboard, ArtboardPalette palette , VisualLayerPrototype prototype) {

		super(prototype.name() , palette , artboard.width() , artboard.height());		
		channels = palette.channelsPerPixel();		
		
	}
	
	@Override public boolean isModifying(final int xIndex , final int yIndex) {
		
		return !hiding && super.isModifying(xIndex, yIndex);
		
	}
	
	/**
	 * Toggles whether this layer is hiding or not directly. This does not automatically change the artboard to reflect the hiding of this
	 * layer.
	 */
	public void toggleHiding() {
		
		hiding = !hiding;
		
	}

	/**
	 * Sets whether this layer is hiding or not directly. If {@code hiding == false}, the artboard owning this layer will not update 
	 * automatically.
	 * 
	 * @param hiding whether this layer should hide
	 */
	public void hiding(boolean hiding) {
		
		this.hiding = hiding;
		
	}
	
	@RenderThreadOnly @Override public void show(Artboard artboard) {

		//the compositor skips hidden layers, so the flag must change before refreshing
		hiding = false;
		artboard.refreshLayer(this);
		resetLines(artboard);

	}

	@RenderThreadOnly @Override public void hide(Artboard artboard) {

		//lines are drawn into the layer while it is visible, so take them out first
		forEachLine(line -> line.putModsInArtboard(artboard , this));

		hiding = true;
		artboard.refreshLayer(this);

	}

	/**
	 * Redraws this layer's lines into {@code artboard}.
	 *
	 * @param artboard the artboard owning this layer
	 */
	@RenderThreadOnly void resetLines(Artboard artboard) {

		forEachLine(line -> line.reset(artboard , this));

	}
	
	@Override public int pixelSizeBytes() {
		
		return channels;
		
	}
	
	@Override public boolean hiding() {
		
		return hiding;
		
	}

	@Override public boolean showing() {
		
		return !hiding;
		
	}
	
	/**
	 * Returns whether this layer is an instance of the given prototype.
	 * 
	 * @param prototype visual layer prototype 
	 * @return {@code true} if this layer is an instance of the given prototype.
	 */
	public boolean isInstanceOfPrototype(VisualLayerPrototype prototype) {
		
		return this.name.equals(prototype.name());
		
	}

	@Override public <T extends Layer> void copy(T otherLayer) {

		layerDataStore.copy(otherLayer.layerDataStore);
		
	}

}
