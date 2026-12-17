package cs.csss.ui.menus;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_static;
import static org.lwjgl.nuklear.Nuklear.nk_propertyd;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.engine.Engine;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.NonVisualValues;
import cs.csss.ui.utils.NVQWidgets;
import cs.csss.ui.utils.TextField;
import net.steelsoftworks.nvq.LayerKind;
import sc.core.ui.SCNuklear;

/**
 * Menu for making a layer type (NVQ spec §5.2): its name, kind and bit width, then by kind its enumeration, its named bits, or its
 * signedness and range. The same menu edits the named bits of an existing flags layer type, since a layer type's kind and width can't
 * change once it exists.
 */
public class LayerTypeMenu extends Dialogue {

	private static final int ROW_HEIGHT = 25 , NAME_CAPACITY = 128;
	private static final LayerKind[] KINDS = LayerKind.values();

	private final Editor editor;
	private final CSSSProject project;
	//the flags layer type whose bits are edited, or null when making a new layer type
	private final NonVisualLayerPrototype editing;

	private final TextField name = new TextField("" , NAME_CAPACITY);
	private LayerKind kind = LayerKind.FLAGS;
	private int bitWidth = 8;
	private NVQEnumeration enumeration;
	private boolean signed = true , hasRange = false;
	private double min = 0 , max = 100;

	private final List<BitRow> bits = new ArrayList<>();
	private boolean finished = false;

	//a named bit being edited
	private static final class BitRow {

		int bit , color;
		final TextField name;

		BitRow(int bit , String name , int color) {

			this.bit = bit;
			this.name = new TextField(name , NAME_CAPACITY);
			this.color = color;

		}

	}

	/**
	 * Opens a menu making a new layer type.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project to add the layer type to
	 */
	public LayerTypeMenu(Editor editor , SCNuklear nuklear , CSSSProject project) {

		this(editor , nuklear , project , null);

	}

	/**
	 * Opens a menu editing the named bits of a flags layer type.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project the layer type belongs to
	 * @param flags a flags layer type, or {@code null} to make a new layer type
	 */
	public LayerTypeMenu(Editor editor , SCNuklear nuklear , CSSSProject project , NonVisualLayerPrototype flags) {

		super(nuklear , flags == null ? "New Layer Type" : "Bits of " + flags.name());

		this.editor = editor;
		this.project = project;
		this.editing = flags;
		if(flags != null) {

			kind = LayerKind.FLAGS;
			bitWidth = flags.bitWidth();
			for(FlagBit x : flags.bits()) bits.add(new BitRow(x.bit() , x.name() , x.color()));

		} else bits.add(new BitRow(0 , "" , NonVisualValues.hashedColor(0)));

		ui.attachedLayout(context -> {

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	private void layout(NkContext context , MemoryStack stack) {

		NonVisualSchema schema = project.nonVisualSchema();
		float width = ui.positioner.width() - 30;

		if(editing == null) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			nk_text(context , "Name:" , TEXT_LEFT|TEXT_CENTERED);
			nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
			name.layout(context);

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_combo_begin_text(context , "Kind: " + kindName(kind) , NkVec2.malloc(stack).set(width , 110))) {

				for(LayerKind x : KINDS) {

					nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
					if(nk_combo_item_text(context , kindName(x) , TEXT_LEFT|TEXT_CENTERED)) kind = x;

				}

				nk_combo_end(context);

			}

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			bitWidth = nk_propertyi(context , "#Bit Width:" , 1 , bitWidth , NonVisualLayerPrototype.MAX_BIT_WIDTH , 1 , 0.2f);

		}

		switch(kind) {

			case ENUMERATED -> layoutEnumerated(context , stack , schema , width);
			case FLAGS -> layoutFlags(context , stack , width);
			case SCALAR -> layoutScalar(context , stack);

		}

		List<FlagBit> flagBits = flagBits();
		String problem = editing != null ?
			NonVisualSchema.bitsProblem(bitWidth , flagBits) :
			schema.layerTypeProblem(name.text() , kind , bitWidth , signed , enumeration , flagBits , hasRange , (long) min , (long) max);

		if(problem != null) NVQWidgets.problem(context , stack , problem);
		else NVQWidgets.note(context , 40 , editing != null ? "Values already painted keep their bits; only names and colors change." : summary());

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
		//nothing happens on a press while the settings can't be used; the line above says why
		if(nk_button_text(context , editing != null ? "Save" : "Create") && problem == null) {

			finish(flagBits);
			close();

		} else if(nk_button_text(context , "Cancel")) close();

	}

	private void layoutEnumerated(NkContext context , MemoryStack stack , NonVisualSchema schema , float width) {

		List<NVQEnumeration> enumerations = schema.enumerations();
		if(enumerations.isEmpty()) {

			NVQWidgets.note(context , 40 , "Make an enumeration first, in the Enumerations section of the tree.");
			return;

		}

		if(enumeration == null || !enumerations.contains(enumeration)) enumeration = enumerations.get(0);
		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_combo_begin_text(context , "Values from: " + enumeration.name() , NkVec2.malloc(stack).set(width , 160))) {

			for(NVQEnumeration x : enumerations) {

				nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
				if(nk_combo_item_text(context , x.name() , TEXT_LEFT|TEXT_CENTERED)) enumeration = x;

			}

			nk_combo_end(context);

		}

	}

	private void layoutFlags(NkContext context , MemoryStack stack , float width) {

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		nk_text(context , "Named bits:" , TEXT_LEFT|TEXT_CENTERED);

		for(int i = 0 ; i < bits.size() ; i++) {

			BitRow row = bits.get(i);
			nk_layout_row_template_begin(context , ROW_HEIGHT + 5);
			nk_layout_row_template_push_static(context , 125);
			nk_layout_row_template_push_dynamic(context);
			nk_layout_row_template_push_static(context , 40);
			nk_layout_row_template_push_static(context , 25);
			nk_layout_row_template_end(context);

			//names starting with # are hidden and give each row's number its own state
			row.bit = nk_propertyi(context , "#Bit " + i , 0 , row.bit , NonVisualLayerPrototype.MAX_BIT_WIDTH - 1 , 1 , 0.2f);
			row.name.layout(context);
			row.color = NVQWidgets.color(context , stack , row.color , width);
			if(nk_button_text(context , "X")) {

				BitRow removed = bits.remove(i);
				//deferred because Nuklear may still be using the field's buffers this frame
				Engine.THE_TEMPORAL.onTrue(() -> true , removed.name::free);
				break;

			}

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		if(nk_button_text(context , "Add Bit")) {

			int next = 0;
			for(BitRow x : bits) next = Math.max(next , x.bit + 1);
			bits.add(new BitRow(Math.min(next , NonVisualLayerPrototype.MAX_BIT_WIDTH - 1) , "" , NonVisualValues.hashedColor(next)));

		}

	}

	private void layoutScalar(NkContext context , MemoryStack stack) {

		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		if(nk_checkbox_text(context , "Signed" , toByte(stack , signed))) signed = !signed;
		if(nk_checkbox_text(context , "Limit Range" , toByte(stack , hasRange))) hasRange = !hasRange;

		if(!hasRange) return;
		double lowest = signed ? -Math.pow(2 , bitWidth - 1) : 0 , highest = signed ? Math.pow(2 , bitWidth - 1) - 1 : Math.pow(2 , bitWidth) - 1;
		nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
		min = Math.rint(nk_propertyd(context , "#Min:" , lowest , Math.clamp(min , lowest , highest) , highest , 1 , 1f));
		max = Math.rint(nk_propertyd(context , "#Max:" , lowest , Math.clamp(max , lowest , highest) , highest , 1 , 1f));

	}

	private List<FlagBit> flagBits() {

		List<FlagBit> list = new ArrayList<>(bits.size());
		for(BitRow x : bits) list.add(new FlagBit(x.bit , x.name.text() , x.color));
		return list;

	}

	private String summary() {

		return switch(kind) {
			case ENUMERATED -> "Each texel holds one value of the enumeration, or nothing.";
			case FLAGS -> "Each texel holds a set of flags, or nothing. Up to " + bitWidth + " flags.";
			case SCALAR -> "Each texel holds a number, or nothing. 0 is a value, not nothing.";
		};

	}

	private static String kindName(LayerKind kind) {

		return switch(kind) {
			case ENUMERATED -> "Enumerated";
			case FLAGS -> "Flags";
			case SCALAR -> "Scalar";
		};

	}

	private void finish(List<FlagBit> flagBits) {

		if(editing != null) {

			editing.bits(flagBits);
			project.nonVisualSchema().changed();
			editor.rendererPost(editing::refreshDisplay);
			return;

		}

		NonVisualLayerPrototype type = switch(kind) {
			case ENUMERATED -> NonVisualLayerPrototype.enumerated(name.text() , bitWidth , enumeration);
			case FLAGS -> NonVisualLayerPrototype.flags(name.text() , bitWidth , flagBits);
			case SCALAR -> NonVisualLayerPrototype.scalar(name.text() , bitWidth , signed , hasRange , (long) min , (long) max);
		};

		editor.rendererPost(() -> project.addLayerType(type));

	}

	private void close() {

		if(finished) return;
		finished = true;
		closeDialogue();

		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , () -> {

			name.free();
			bits.forEach(x -> x.name.free());

		});

	}

	/**
	 * Returns whether this menu has closed.
	 *
	 * @return Whether this menu is finished.
	 */
	public boolean isFinished() {

		return finished;

	}

}
