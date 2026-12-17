package cs.csss.ui.menus;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyd;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.event.ApplyNonVisualValueEvent;
import cs.csss.engine.Engine;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.ui.utils.NVQWidgets;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Gives a nonvisual value to every texel that has art, on every artboard, as one undoable {@link ApplyNonVisualValueEvent}. It is a quick
 * start for data that follows the art, like hurtboxes, which are then trimmed by hand.
 *
 * <p>
 * 	The value is picked as the layer type's kind suits: an enumeration entry, any number of named bits, or a number. A number field picks
 * 	values without names.
 * </p>
 */
public class ApplyNonVisualValueMenu extends Dialogue {

	private static final int ROW = 25;

	private static boolean open = false;

	/**
	 * Returns whether this menu is open.
	 *
	 * @return Whether this menu is open.
	 */
	public static boolean isOpen() {

		return open;

	}

	private final SCUserInterface ui;
	private final SCNuklear nuklear;
	private final Editor editor;
	private final CSSSProject project;
	private final StringBuilder label = new StringBuilder(128);

	private NonVisualLayerPrototype type;
	private long value;
	private boolean replaceExisting = false , includeHiddenLayers = false;

	private boolean finished = false;

	/**
	 * Opens the menu, starting on the first layer type.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project
	 */
	public ApplyNonVisualValueMenu(Editor editor , SCNuklear nuklear , CSSSProject project) {

		open = true;
		this.editor = editor;
		this.nuklear = nuklear;
		this.project = project;

		ui = new SCUserInterface(nuklear , "Apply Value To Art" , 0.205f , 0.12f , 0.26f , 0.6f);
		ui.flags = UI_TITLED|UI_BORDERED;
		ui.attachedLayout(context -> {

			if(editor.project() != project) {

				close();
				return;

			}

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	private void layout(NkContext context , MemoryStack stack) {

		List<NonVisualLayerPrototype> types = project.nonVisualSchema().layerTypes();
		if(types.isEmpty()) {

			NVQWidgets.note(context , 40 , "There are no layer types yet. Add one with Project > Add Layer Type.");
			buttons(context , false);
			return;

		}

		//the layer type can be deleted while this is open
		if(type == null || !types.contains(type)) choose(types.get(0));

		NVQWidgets.note(context , 60 , "Gives every texel that has art, on every artboard, a value in the chosen layer type's layers. Trim the result by hand afterward.");

		nk_layout_row_dynamic(context , ROW , 1);
		nk_text(context , "Layer type:" , TEXT_LEFT|TEXT_CENTERED);
		layerTypeCombo(context , stack , types);

		nk_layout_row_dynamic(context , ROW , 1);
		nk_text(context , label().append("Values of ").append(type.UIString()) , TEXT_LEFT|TEXT_CENTERED);
		switch(type.kind()) {

			case ENUMERATED -> entryCombo(context , stack);
			case FLAGS -> bitChecks(context , stack);
			case SCALAR -> {}

		}

		nk_layout_row_dynamic(context , ROW + 5 , 1);
		double picked = Math.rint(nk_propertyd(context , "#Value:" , type.min() , value , type.max() , 1 , 0.25f));
		if((long) picked != value && type.accepts((long) picked)) value = (long) picked;

		nk_layout_row_dynamic(context , ROW , 1);
		nk_text(context , type.appendValueText(label().append("Applying: ") , value) , TEXT_LEFT|TEXT_CENTERED);

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_checkbox_text(context , "Replace values already there" , toByte(stack , replaceExisting))) replaceExisting = !replaceExisting;
		NVQWidgets.note(context , 40 , switch(type.kind()) {
			case FLAGS -> replaceExisting ? "Texels with flags get exactly these." : "Texels with flags get these added to theirs.";
			default -> replaceExisting ? "Texels with a value get this one instead." : "Texels with a value keep it.";
		});

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_checkbox_text(context , "Count hidden visual layers as art" , toByte(stack , includeHiddenLayers))) {

			includeHiddenLayers = !includeHiddenLayers;

		}

		buttons(context , type.accepts(value));

	}

	private void layerTypeCombo(NkContext context , MemoryStack stack , List<NonVisualLayerPrototype> types) {

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_combo_begin_text(context , type.name() , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , 30 * types.size() + 10))) {

			nk_layout_row_dynamic(context , ROW , 1);
			for(NonVisualLayerPrototype x : types) if(nk_combo_item_text(context , x.UIString() , TEXT_LEFT|TEXT_CENTERED)) choose(x);
			nk_combo_end(context);

		}

	}

	private void entryCombo(NkContext context , MemoryStack stack) {

		List<NVQEnumeration.Entry> entries = type.enumeration().entries();
		if(entries.isEmpty()) return;

		String chosenName = type.enumeration().nameOf(value);
		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_combo_begin_text(context , chosenName != null ? chosenName : "(unnamed)" , NkVec2.malloc(stack).set(ui.positioner.width() - 30 , Math.min(300 , 30 * entries.size() + 10)))) {

			nk_layout_row_dynamic(context , ROW , 1);
			for(NVQEnumeration.Entry x : entries) {

				if(nk_combo_item_text(context , label().append(x.name()).append(" (").append(x.value()).append(')') , TEXT_LEFT|TEXT_CENTERED) && type.accepts(x.value())) {

					value = x.value();

				}

			}

			nk_combo_end(context);

		}

	}

	private void bitChecks(NkContext context , MemoryStack stack) {

		for(FlagBit bit : type.bits()) {

			boolean set = (value >>> bit.bit() & 1) != 0;
			nk_layout_row_dynamic(context , ROW , 1);
			if(nk_checkbox_text(context , label().append(bit.name()).append(" (bit ").append(bit.bit()).append(')') , toByte(stack , set))) {

				long toggled = value ^ (1L << bit.bit());
				//flags texels need at least one flag, so the last one can't be cleared
				if(type.accepts(toggled)) value = toggled;

			}

		}

	}

	/**
	 * Chooses a layer type, starting on a value it accepts: its first named value or bit, or the value nearest 0.
	 */
	private void choose(NonVisualLayerPrototype chosen) {

		type = chosen;
		value = switch(chosen.kind()) {
			case ENUMERATED -> chosen.enumeration().entries().stream().mapToLong(NVQEnumeration.Entry::value).filter(chosen::accepts).findFirst().orElse(0);
			case FLAGS -> chosen.bits().isEmpty() ? 1 : 1L << chosen.bits().get(0).bit();
			case SCALAR -> Math.clamp(0 , chosen.min() , chosen.max());
		};

	}

	private void buttons(NkContext context , boolean canApply) {

		nk_layout_row_dynamic(context , ROW + 5 , 2);
		if(nk_button_text(context , "Apply") && canApply) {

			editor.eventPush(new ApplyNonVisualValueEvent(project , type , value , replaceExisting , includeHiddenLayers));
			close();

		}

		if(nk_button_text(context , "Cancel")) close();

	}

	private void close() {

		if(finished) return;
		finished = true;
		open = false;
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
