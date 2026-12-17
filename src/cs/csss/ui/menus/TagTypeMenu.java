package cs.csss.ui.menus;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.engine.Engine;
import cs.csss.project.CSSSProject;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.TagTypeDefinition;
import cs.csss.ui.utils.NVQWidgets;
import cs.csss.ui.utils.TextField;
import net.steelsoftworks.nvq.PayloadKind;
import sc.core.ui.SCNuklear;

/**
 * Menu for making a tag type (NVQ spec §5.3): a name and what its payload holds.
 */
public class TagTypeMenu extends Dialogue {

	private static final int ROW_HEIGHT = 25 , NAME_CAPACITY = 128;
	private static final PayloadKind[] KINDS = PayloadKind.values();

	private final CSSSProject project;

	private final TextField name = new TextField("" , NAME_CAPACITY);
	private PayloadKind kind = PayloadKind.NONE;
	private boolean hasRange = false;
	private int min = 0 , max = 10;
	private NVQEnumeration enumeration;
	private boolean finished = false;

	/**
	 * Opens a menu making a new tag type.
	 *
	 * @param nuklear the Nuklear factory
	 * @param project the project to add the tag type to
	 */
	public TagTypeMenu(SCNuklear nuklear , CSSSProject project) {

		super(nuklear , "New Tag Type");

		this.project = project;

		ui.attachedLayout(context -> {

			try(MemoryStack stack = MemoryStack.stackPush()) {

				layout(context , stack);

			}

		});

	}

	private void layout(NkContext context , MemoryStack stack) {

		NonVisualSchema schema = project.nonVisualSchema();
		float width = ui.positioner.width() - 30;

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		nk_text(context , "Name:" , TEXT_LEFT|TEXT_CENTERED);
		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		name.layout(context);

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		if(nk_combo_begin_text(context , "Payload: " + kindName(kind) , NkVec2.malloc(stack).set(width , 110))) {

			for(PayloadKind x : KINDS) {

				nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
				if(nk_combo_item_text(context , kindName(x) , TEXT_LEFT|TEXT_CENTERED)) kind = x;

			}

			nk_combo_end(context);

		}

		if(kind == PayloadKind.INTEGER) {

			nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
			if(nk_checkbox_text(context , "Limit Range" , toByte(stack , hasRange))) hasRange = !hasRange;
			if(hasRange) {

				nk_layout_row_dynamic(context , ROW_HEIGHT , 2);
				min = nk_propertyi(context , "#Min:" , Integer.MIN_VALUE , min , Integer.MAX_VALUE , 1 , 0.5f);
				max = nk_propertyi(context , "#Max:" , Integer.MIN_VALUE , max , Integer.MAX_VALUE , 1 , 0.5f);

			}

		} else if(kind == PayloadKind.NAMED) {

			List<NVQEnumeration> enumerations = schema.enumerations();
			if(enumerations.isEmpty()) NVQWidgets.note(context , 40 , "Make an enumeration first, in the Enumerations section of the tree.");
			else {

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

		}

		String problem = schema.tagTypeProblem(name.text() , kind , hasRange , min , max , kind == PayloadKind.NAMED ? enumeration : null);
		if(problem != null) NVQWidgets.problem(context , stack , problem);
		else NVQWidgets.note(context , 40 , switch(kind) {
			case NONE -> "A tag of this type is either on an artboard or not.";
			case INTEGER -> "A tag of this type carries a number.";
			case NAMED -> "A tag of this type carries a value of the enumeration.";
		});

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
		if(nk_button_text(context , "Create") && problem == null) {

			schema.addTagType(new TagTypeDefinition(name.text() , kind , hasRange , min , max , kind == PayloadKind.NAMED ? enumeration : null));
			close();

		} else if(nk_button_text(context , "Cancel")) close();

	}

	private static String kindName(PayloadKind kind) {

		return switch(kind) {
			case NONE -> "None";
			case INTEGER -> "Integer";
			case NAMED -> "Named";
		};

	}

	private void close() {

		if(finished) return;
		finished = true;
		closeDialogue();

		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , name::free);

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
