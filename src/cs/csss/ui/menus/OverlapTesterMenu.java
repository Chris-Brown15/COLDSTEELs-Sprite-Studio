package cs.csss.ui.menus;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyf;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.util.Iterator;
import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.NVQOverlay;
import cs.csss.editor.NVQPreview;
import cs.csss.engine.Engine;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.ui.utils.ConditionPicker;
import cs.csss.ui.utils.NVQWidgets;
import net.steelsoftworks.nvq.Condition;
import net.steelsoftworks.nvq.Document;
import net.steelsoftworks.nvq.Frame;
import net.steelsoftworks.nvq.Mask;
import net.steelsoftworks.nvq.OverlapResult;
import net.steelsoftworks.nvq.Placement;
import net.steelsoftworks.nvq.Raw;
import net.steelsoftworks.nvq.Rect;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The overlap tester: masks from two artboards, each of a layer type's texels matching a condition, placed against each other the way a
 * game would place two sprites, with what NVQ's {@code overlapDetails} query reports for them (spec §8.6).
 *
 * <p>
 * 	Mask A stays where its artboard is, placed at its origin with a scale of 1. Mask B is placed at an offset from A's origin, with a scale
 * 	and flips of its own. Both are drawn over the canvas, with the overlap region outlined in red. The queries run only when a choice or the
 * 	preview document changes.
 * </p>
 */
public class OverlapTesterMenu extends Dialogue {

	private static final int ROW = 25;

	private static boolean open = false;

	/**
	 * Returns whether an overlap tester is open.
	 *
	 * @return Whether an overlap tester is open.
	 */
	public static boolean isOpen() {

		return open;

	}

	private final SCUserInterface ui;
	private final SCNuklear nuklear;
	private final Editor editor;
	private final CSSSProject project;
	private final StringBuilder label = new StringBuilder(128);

	//the two masks' choices
	private Artboard artboardA , artboardB;
	private NonVisualLayerPrototype typeA , typeB;
	private final ConditionPicker pickerA = new ConditionPicker("A") , pickerB = new ConditionPicker("B");
	//where B is put relative to A's origin, in world units, and its scale
	private float offsetX = 0 , offsetY = 0 , scaleX = 1 , scaleY = 1;
	private boolean flipX = false , flipY = false;

	private final Placement placementA = new Placement() , placementB = new Placement();
	private final OverlapResult result = new OverlapResult();
	private int[] positions = new int[0];

	//what the results were worked out for
	private NVQPreview.Snapshot resultsSnapshot;
	private long resultsKey;
	private String problem;
	private boolean overlap;

	private boolean finished = false;

	/**
	 * Opens an overlap tester with both masks on the current artboard and {@code layerType}.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project
	 * @param layerType the layer type both masks start on
	 */
	public OverlapTesterMenu(Editor editor , SCNuklear nuklear , CSSSProject project , NonVisualLayerPrototype layerType) {

		open = true;
		this.editor = editor;
		this.nuklear = nuklear;
		this.project = project;
		typeA = typeB = layerType;
		artboardA = artboardB = startingArtboard();

		ui = new SCUserInterface(nuklear , "Overlap Tester" , 0.205f , 0.12f , 0.26f , 0.75f);
		ui.flags = UI_TITLED|UI_BORDERED;
		ui.attachedLayout(context -> {

			//the project can be closed, or the layer types deleted, while this is open
			if(editor.project() != project || !project.nonVisualSchema().layerTypes().contains(typeA) || !project.nonVisualSchema().layerTypes().contains(typeB)) {

				close();
				return;

			}

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	private Artboard startingArtboard() {

		Artboard current = project.currentArtboard();
		if(current != null) return project.isCopy(current) ? project.getSource(current) : current;
		Iterator<Artboard> artboards = project.nonShallowCopiedArtboards();
		return artboards.hasNext() ? artboards.next() : null;

	}

	private void layout(NkContext context , MemoryStack stack) {

		if(artboardA == null || artboardA.isFreed()) artboardA = startingArtboard();
		if(artboardB == null || artboardB.isFreed()) artboardB = startingArtboard();
		if(artboardA == null) {

			NVQWidgets.note(context , 40 , "Make an artboard to test.");
			closeButton(context);
			return;

		}

		heading(context , "Mask A, at its artboard's origin");
		artboardA = artboardCombo(context , stack , artboardA);
		typeA = layerTypeCombo(context , stack , typeA);
		pickerA.layout(context , stack , typeA);

		heading(context , "Mask B, placed against A");
		artboardB = artboardCombo(context , stack , artboardB);
		typeB = layerTypeCombo(context , stack , typeB);
		pickerB.layout(context , stack , typeB);

		nk_layout_row_dynamic(context , ROW , 2);
		offsetX = nk_propertyf(context , "#Offset X:" , -100000f , offsetX , 100000f , 0.5f , 0.1f);
		offsetY = nk_propertyf(context , "#Offset Y:" , -100000f , offsetY , 100000f , 0.5f , 0.1f);
		nk_layout_row_dynamic(context , ROW , 2);
		scaleX = nk_propertyf(context , "#Scale X:" , 0.0625f , scaleX , 64f , 0.25f , 0.01f);
		scaleY = nk_propertyf(context , "#Scale Y:" , 0.0625f , scaleY , 64f , 0.25f , 0.01f);
		nk_layout_row_dynamic(context , ROW , 2);
		if(nk_checkbox_text(context , "Flip X" , toByte(stack , flipX))) flipX = !flipX;
		if(nk_checkbox_text(context , "Flip Y" , toByte(stack , flipY))) flipY = !flipY;

		heading(context , "What NVQ reports");
		results(context , stack);
		closeButton(context);

	}

	/**
	 * Queries again if anything changed, then lays out the results.
	 */
	private void results(NkContext context , MemoryStack stack) {

		NVQPreview.Snapshot snapshot = editor.nvqPreview().current(artboardA);
		if(snapshot == null || snapshot.document() == null) {

			NVQWidgets.note(context , 20 , snapshot == null ? "Updating the preview..." : snapshot.problem());
			editor.nvqOverlay().tester(null);
			return;

		}

		Condition conditionA = pickerA.condition() , conditionB = pickerB.condition();
		List<NonVisualLayerPrototype> types = project.nonVisualSchema().layerTypes();
		int frameA = snapshot.frameOf(artboardA) , frameB = snapshot.frameOf(artboardB);
		int layerA = types.indexOf(typeA) , layerB = types.indexOf(typeB);
		Document document = snapshot.document();
		if(frameA < 0 || frameB < 0 || Math.max(layerA , layerB) >= document.layerTypeCount()) {

			NVQWidgets.note(context , 20 , "Updating the preview...");
			return;

		}

		if(conditionA == null || conditionB == null) {

			NVQWidgets.note(context , 20 , "Finish choosing both conditions.");
			editor.nvqOverlay().tester(null);
			return;

		}

		long key = key();
		if(snapshot != resultsSnapshot || key != resultsKey) {

			resultsSnapshot = snapshot;
			resultsKey = key;
			query(document , frameA , layerA , conditionA , frameB , layerB , conditionB);

		}

		if(problem != null) {

			NVQWidgets.problem(context , stack , problem);
			return;

		}

		nk_layout_row_dynamic(context , ROW , 1);
		nk_text(context , overlap ? "They overlap." : "They don't overlap." , TEXT_LEFT|TEXT_CENTERED);
		if(!overlap) return;

		Rect region = result.region();
		double x = Raw.toDouble(placementA.rawX()) , y = Raw.toDouble(placementA.rawY());
		NVQWidgets.note(context , 40 , label().append(result.countA()).append(" texels of A and ").append(result.countB()).append(" of B overlap the other."));
		NVQWidgets.note(context , 40 , label().append("Region, from A's origin: x ").append(region.minX() - x).append(" to ").append(region.maxX() - x)
			.append(", y ").append(region.minY() - y).append(" to ").append(region.maxY() - y));

	}

	/**
	 * Places both masks, asks whether they overlap and where, and publishes what the canvas shows.
	 */
	private void query(Document document , int frameA , int layerA , Condition conditionA , int frameB , int layerB , Condition conditionB) {

		problem = null;
		Frame a = document.frame(frameA);
		try {

			long ax = Raw.fromFloat(artboardA.leftX()) + a.originX() , ay = Raw.fromFloat(artboardA.bottomY()) + a.originY();
			placementA.setRaw(ax , ay , Raw.ONE , Raw.ONE);
			placementB.setRaw(
				ax + Raw.fromFloat(offsetX) ,
				ay + Raw.fromFloat(offsetY) ,
				(flipX ? -1 : 1) * Raw.fromFloat(scaleX) ,
				(flipY ? -1 : 1) * Raw.fromFloat(scaleY)
			);

		} catch(IllegalArgumentException e) {

			problem = "That placement is outside what NVQ allows.";
			editor.nvqOverlay().tester(null);
			return;

		}

		Mask maskA = document.mask(frameA , layerA , conditionA) , maskB = document.mask(frameB , layerB , conditionB);
		overlap = Mask.overlapDetails(maskA , placementA , maskB , placementB , result);

		int[] runsA = runs(document , frameA , layerA , conditionA , maskA.count());
		int runCountA = runCount;
		int[] runsB = runs(document , frameB , layerB , conditionB , maskB.count());
		Frame b = document.frame(frameB);
		double px = Raw.toDouble(placementB.rawX()) , py = Raw.toDouble(placementB.rawY());
		double sx = Raw.toDouble(placementB.rawScaleX()) , sy = Raw.toDouble(placementB.rawScaleY());
		double ox = Raw.toDouble(b.originX()) , oy = Raw.toDouble(b.originY());
		float[] rectsB = new float[4 * runCount];
		for(int k = 0 ; k < runCount ; k++) {

			//spec §7.2 in floating point, which is close enough to draw
			double x0 = px + sx * (runsB[3 * k] - ox) , x1 = px + sx * (runsB[3 * k] + runsB[3 * k + 2] - ox);
			double y0 = py + sy * (runsB[3 * k + 1] - oy) , y1 = py + sy * (runsB[3 * k + 1] + 1 - oy);
			rectsB[4 * k] = (float) Math.min(x0 , x1);
			rectsB[4 * k + 1] = (float) Math.min(y0 , y1);
			rectsB[4 * k + 2] = (float) Math.max(x0 , x1);
			rectsB[4 * k + 3] = (float) Math.max(y0 , y1);

		}

		Rect region = result.region();
		float[] drawnRegion = overlap ? new float[] {(float) region.minX() , (float) region.minY() , (float) region.maxX() , (float) region.maxY()} : null;
		editor.nvqOverlay().tester(new NVQOverlay.Tester(artboardA , runsA , runCountA , rectsB , runCount , drawnRegion));

	}

	//how many runs the last call to runs made
	private int runCount;

	/**
	 * Returns the texels matching a condition as runs, {@code column , row , length} each, setting {@link #runCount}.
	 */
	private int[] runs(Document document , int frame , int layer , Condition condition , long count) {

		int texels = (int) Math.min(count , 1 << 16);
		if(positions.length < 2 * texels) positions = new int[2 * texels];
		document.positions(frame , layer , condition , positions);
		int[] runs = new int[3 * texels];
		runCount = 0;
		for(int k = 0 ; k < texels ; k++) {

			int i = positions[2 * k] , j = positions[2 * k + 1] , last = 3 * (runCount - 1);
			if(runCount > 0 && runs[last + 1] == j && runs[last] + runs[last + 2] == i) runs[last + 2]++;
			else {

				runs[3 * runCount] = i;
				runs[3 * runCount + 1] = j;
				runs[3 * runCount + 2] = 1;
				runCount++;

			}

		}

		return runs;

	}

	/**
	 * Mixes the choices into one number, to tell when to query again.
	 */
	private long key() {

		long key = System.identityHashCode(artboardA);
		key = key * 31 + System.identityHashCode(artboardB);
		key = key * 31 + System.identityHashCode(typeA);
		key = key * 31 + System.identityHashCode(typeB);
		key = key * 31 + pickerA.version();
		key = key * 31 + pickerB.version();
		key = key * 31 + Float.floatToIntBits(offsetX);
		key = key * 31 + Float.floatToIntBits(offsetY);
		key = key * 31 + Float.floatToIntBits(scaleX);
		key = key * 31 + Float.floatToIntBits(scaleY);
		//artboards can be moved while the tester is open, which moves A
		key = key * 31 + Float.floatToIntBits(artboardA.leftX());
		key = key * 31 + Float.floatToIntBits(artboardA.bottomY());
		return key * 4 + (flipX ? 2 : 0) + (flipY ? 1 : 0);

	}

	private Artboard artboardCombo(NkContext context , MemoryStack stack , Artboard chosen) {

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_combo_begin_text(context , chosen.name , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , 300))) {

			nk_layout_row_dynamic(context , ROW , 1);
			for(Iterator<Artboard> artboards = project.nonShallowCopiedArtboards() ; artboards.hasNext() ; ) {

				Artboard x = artboards.next();
				if(nk_combo_item_text(context , x.name , TEXT_LEFT|TEXT_CENTERED)) chosen = x;

			}

			nk_combo_end(context);

		}

		return chosen;

	}

	private NonVisualLayerPrototype layerTypeCombo(NkContext context , MemoryStack stack , NonVisualLayerPrototype chosen) {

		List<NonVisualLayerPrototype> types = project.nonVisualSchema().layerTypes();
		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_combo_begin_text(context , chosen.name() , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , 30 * types.size() + 10))) {

			nk_layout_row_dynamic(context , ROW , 1);
			for(int i = 0 ; i < types.size() ; i++) if(nk_combo_item_text(context , types.get(i).name() , TEXT_LEFT|TEXT_CENTERED)) chosen = types.get(i);
			nk_combo_end(context);

		}

		return chosen;

	}

	private void heading(NkContext context , String text) {

		nk_layout_row_dynamic(context , ROW , 1);
		nk_text(context , text , TEXT_LEFT|TEXT_CENTERED);

	}

	private void closeButton(NkContext context) {

		nk_layout_row_dynamic(context , ROW + 5 , 1);
		if(nk_button_text(context , "Close")) close();

	}

	private void close() {

		if(finished) return;
		finished = true;
		open = false;
		editor.nvqOverlay().tester(null);
		nuklear.removeUserInterface(ui);
		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);
		super.onFinish();

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

}
