package cs.csss.editor.ui;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.NVQOverlay;
import cs.csss.editor.NVQPreview;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.ui.utils.ConditionPicker;
import cs.csss.ui.utils.NVQWidgets;
import net.steelsoftworks.nvq.Condition;
import net.steelsoftworks.nvq.Document;
import net.steelsoftworks.nvq.Frame;
import net.steelsoftworks.nvq.MutableBox;
import net.steelsoftworks.nvq.Placement;
import net.steelsoftworks.nvq.Point;
import net.steelsoftworks.nvq.Raw;

/**
 * The layer type inspector's Find Values section: a condition on the layer type's values, and what NVQ's {@code find}, {@code center} and
 * {@code positions} queries report for it on the current artboard. The matching texels are outlined on the canvas, and when exactly one
 * matches, its center, the anchor point a game would get, is marked.
 *
 * <p>
 * 	Queries run only when the condition, the artboard or the preview document changes; each frame otherwise only lays out text.
 * </p>
 */
final class ConditionHighlight {

	//texels outlined at most, so a huge match doesn't flood the canvas with rectangles
	private static final int MAX_OUTLINED = 1 << 16;

	private final Editor editor;
	private final ConditionPicker picker = new ConditionPicker("Find");
	private final StringBuilder label = new StringBuilder(128);
	private final MutableBox box = new MutableBox();
	private final Point center = new Point();
	private final Placement inFrame = new Placement();
	private int[] positions = new int[0];

	//what the results below were worked out for
	private NVQPreview.Snapshot resultsSnapshot;
	private Artboard resultsArtboard;
	private NonVisualLayerPrototype resultsType;
	private int resultsVersion = -1;

	private long count;
	private boolean anchor;
	private NVQOverlay.Highlight highlight;

	ConditionHighlight(Editor editor) {

		this.editor = editor;

	}

	/**
	 * Lays out the condition and its results for {@code type} on the current artboard, and outlines the matches this frame.
	 */
	void layout(NkContext context , MemoryStack stack , CSSSProject project , NonVisualLayerPrototype type) {

		picker.layout(context , stack , type);

		Artboard artboard = project.currentArtboard();
		if(artboard == null) {

			NVQWidgets.note(context , 20 , "Select an artboard to search it.");
			return;

		}

		NVQPreview.Snapshot snapshot = editor.nvqPreview().current(artboard);
		if(snapshot != null && snapshot.problem() != null) {

			NVQWidgets.problem(context , stack , snapshot.problem());
			return;

		}

		int frame = snapshot == null ? -1 : snapshot.frameOf(artboard);
		int layer = project.nonVisualSchema().layerTypes().indexOf(type);
		Document document = snapshot == null ? null : snapshot.document();
		//a build from before this layer type existed, or before the artboard did, is replaced shortly
		if(frame < 0 || layer < 0 || layer >= document.layerTypeCount() || !document.layerType(layer).name().equals(type.name())) {

			NVQWidgets.note(context , 20 , "Updating the preview...");
			return;

		}

		Condition condition = picker.condition();
		if(condition == null) return;

		if(snapshot != resultsSnapshot || artboard != resultsArtboard || type != resultsType || picker.version() != resultsVersion) {

			resultsSnapshot = snapshot;
			resultsArtboard = artboard;
			resultsType = type;
			resultsVersion = picker.version();
			query(document , frame , layer , condition , artboard);

		}

		NVQWidgets.note(context , 20 , results(label() , artboard));
		if(anchor) NVQWidgets.note(context , 20 , label().append("Anchor (the texel's center): ").append(center.x()).append(" , ").append(center.y()));
		else if(count > 1) NVQWidgets.note(context , 20 , "Several texels match, so there is no single anchor.");
		if(count > MAX_OUTLINED) NVQWidgets.note(context , 20 , label().append("Outlining the first ").append(MAX_OUTLINED).append(" texels."));
		editor.nvqOverlay().showHighlight(highlight);

	}

	/**
	 * Runs the queries and makes what the overlay draws. Allocates only when the outline needs more room than before, and for the
	 * published runs.
	 */
	private void query(Document document , int frame , int layer , Condition condition , Artboard artboard) {

		count = document.find(frame , layer , condition , box);
		anchor = count == 1;
		if(anchor) {

			//placing the frame's origin at its own position with scale 1 gives the center in texels from the frame's bottom left
			Frame f = document.frame(frame);
			inFrame.setRaw(f.originX() , f.originY() , Raw.ONE , Raw.ONE);
			document.center(frame , layer , condition , inFrame , center);

		}

		int outlined = (int) Math.min(count , MAX_OUTLINED);
		if(positions.length < 2 * outlined) positions = new int[2 * outlined];
		document.positions(frame , layer , condition , positions);

		//positions come bottom row first and left to right, so neighbors in a row join into runs
		int[] runs = new int[3 * outlined];
		int runCount = 0;
		for(int k = 0 ; k < outlined ; k++) {

			int i = positions[2 * k] , j = positions[2 * k + 1];
			int last = 3 * (runCount - 1);
			if(runCount > 0 && runs[last + 1] == j && runs[last] + runs[last + 2] == i) runs[last + 2]++;
			else {

				runs[3 * runCount] = i;
				runs[3 * runCount + 1] = j;
				runs[3 * runCount + 2] = 1;
				runCount++;

			}

		}

		highlight = new NVQOverlay.Highlight(artboard , runs , runCount , anchor , (float) center.x() , (float) center.y());

	}

	private StringBuilder results(StringBuilder text , Artboard artboard) {

		if(count == 0) return text.append("No texels match on ").append(artboard.name).append('.');
		text.append(count).append(count == 1 ? " texel matches" : " texels match");
		return text.append(", within columns ").append(box.left()).append(" to ").append(box.left() + box.width() - 1)
			.append(" and rows ").append(box.bottom()).append(" to ").append(box.bottom() + box.height() - 1).append('.');

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

}
