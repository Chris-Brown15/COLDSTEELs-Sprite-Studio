package cs.csss.editor.event;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import cs.csss.project.VisualLayer;

/**
 * Event used for when a visual layer's rank is changed. This class make the assumptions that the current layer is a visual layer, since
 * only visual layers have ranks, and that the current layer is not null.
 * 
 * @author Chris Brown
 *
 */
@RenderThreadOnly public class MoveLayerRankEvent extends CSSSEvent {

	private final int
		moveToThis ,
		originalRank;

	private final Artboard artboard;

	//the layer being moved. It may no longer be active when this event is undone or redone, so it is recorded rather than looked up.
	private final VisualLayer layer;

	/**
	 * Creates a move layer rank event.
	 * 
	 * @param artboard — the artboard whose layer is being rearranged
	 * @param moveToThis — new rank to move this active layer to
	 */
	public MoveLayerRankEvent(final Artboard artboard , int moveToThis) {

		super(true , false);
		
		this.artboard = artboard;
		this.moveToThis = moveToThis;
		layer = (VisualLayer) artboard.activeLayer();
		originalRank = artboard.getLayerRank(layer);
		
	}

	private void moveLayerTo(int rank) {

		artboard.moveVisualLayerRank(artboard.getLayerRank(layer) , rank);
		//only positions this layer modifies can composite differently after the move
		artboard.refreshLayer(layer);

	}

	@Override public void _do() {

		moveLayerTo(moveToThis);

	}

	@Override public void undo() {

		moveLayerTo(originalRank);

	}

}
