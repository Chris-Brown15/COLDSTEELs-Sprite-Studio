package cs.csss.editor.event;

import java.util.Iterator;

import cs.csss.project.Artboard;
import cs.csss.project.Layer;

/**
 * Helpers for region events that act on an explicit set of layers. Layer-type deletion is not undoable and frees the layers of that type,
 * so an event holding layers must check that each is still part of its artboard before touching it.
 */
final class EventLayers {

	private EventLayers() {}

	/**
	 * Returns whether {@code layer} is still a layer of {@code artboard}.
	 *
	 * @param artboard an artboard
	 * @param layer a layer an event holds
	 * @return {@code true} if {@code layer} is one of the artboard's layers and has not been freed.
	 */
	static boolean live(Artboard artboard , Layer layer) {

		if(layer == null || layer.isFreed()) return false;

		Iterator<Layer> all = artboard.layers();
		while(all.hasNext()) if(all.next() == layer) return true;
		return false;

	}

}
