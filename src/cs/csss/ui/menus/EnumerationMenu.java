package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_begin;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_end;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_template_push_static;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.engine.Engine;
import cs.csss.project.CSSSProject;
import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.nvq.NVQEnumeration;
import cs.csss.project.nvq.NonVisualSchema;
import cs.csss.project.nvq.NonVisualValues;
import cs.csss.ui.utils.NVQWidgets;
import cs.csss.ui.utils.TextField;
import sc.core.ui.SCNuklear;

/**
 * Menu for making or editing an enumeration (NVQ spec §5.1): a name and a list of values, each with a name and the color it's drawn with.
 * An enumeration's name can't change once it exists.
 */
public class EnumerationMenu extends Dialogue {

	private static final int ROW_HEIGHT = 25 , NAME_CAPACITY = 128;

	private final Editor editor;
	private final CSSSProject project;
	//the enumeration being edited, or null when making a new one
	private final NVQEnumeration editing;

	private final TextField name;
	private final List<Row> rows = new ArrayList<>();
	private boolean finished = false;

	//a value being edited
	private static final class Row {

		int value , color;
		final TextField name;

		Row(int value , String name , int color) {

			this.value = value;
			this.name = new TextField(name , NAME_CAPACITY);
			this.color = color;

		}

	}

	/**
	 * Opens a menu making a new enumeration, or editing {@code editing}.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param project the project the enumeration belongs to
	 * @param editing an enumeration to edit, or {@code null} to make a new one
	 */
	public EnumerationMenu(Editor editor , SCNuklear nuklear , CSSSProject project , NVQEnumeration editing) {

		super(nuklear , editing != null ? "Edit " + editing.name() : "New Enumeration");

		this.editor = editor;
		this.project = project;
		this.editing = editing;
		name = new TextField(editing != null ? editing.name() : "" , NAME_CAPACITY);
		if(editing != null) for(NVQEnumeration.Entry x : editing.entries()) rows.add(new Row(x.value() , x.name() , x.color()));
		else rows.add(new Row(0 , "" , NonVisualValues.hashedColor(0)));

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

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT , 1);
		nk_text(context , "Values:" , TEXT_LEFT|TEXT_CENTERED);

		for(int i = 0 ; i < rows.size() ; i++) {

			Row row = rows.get(i);
			nk_layout_row_template_begin(context , ROW_HEIGHT + 5);
			nk_layout_row_template_push_static(context , 125);
			nk_layout_row_template_push_dynamic(context);
			nk_layout_row_template_push_static(context , 40);
			nk_layout_row_template_push_static(context , 25);
			nk_layout_row_template_end(context);

			//names starting with # are hidden and give each row's number its own state
			row.value = nk_propertyi(context , "#Value " + i , Integer.MIN_VALUE , row.value , Integer.MAX_VALUE , 1 , 0.2f);
			row.name.layout(context);
			row.color = NVQWidgets.color(context , stack , row.color , width);
			if(nk_button_text(context , "X")) {

				Row removed = rows.remove(i);
				//deferred because Nuklear may still be using the field's buffers this frame
				Engine.THE_TEMPORAL.onTrue(() -> true , removed.name::free);
				break;

			}

		}

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 1);
		if(nk_button_text(context , "Add Value")) {

			int next = 0;
			for(Row x : rows) if(x.value < Integer.MAX_VALUE) next = Math.max(next , x.value + 1);
			rows.add(new Row(next , "" , NonVisualValues.hashedColor(next)));

		}

		List<NVQEnumeration.Entry> entries = entries();
		String problem = schema.enumerationProblem(name.text() , entries , editing);
		if(problem != null) NVQWidgets.problem(context , stack , problem);
		else NVQWidgets.note(context , 40 , "Texels and tags may also hold values the enumeration doesn't name.");

		nk_layout_row_dynamic(context , ROW_HEIGHT + 5 , 2);
		if(nk_button_text(context , editing != null ? "Save" : "Create") && problem == null) {

			if(editing == null) schema.addEnumeration(new NVQEnumeration(name.text() , entries));
			else {

				schema.editEnumeration(editing , entries);
				//names and colors may have changed for values already painted
				editor.rendererPost(() -> schema.layerTypes().forEach(NonVisualLayerPrototype::refreshDisplay));

			}

			close();

		} else if(nk_button_text(context , "Cancel")) close();

	}

	private List<NVQEnumeration.Entry> entries() {

		List<NVQEnumeration.Entry> list = new ArrayList<>(rows.size());
		for(Row x : rows) list.add(new NVQEnumeration.Entry(x.value , x.name.text() , x.color));
		return list;

	}

	private void close() {

		if(finished) return;
		finished = true;
		closeDialogue();

		//deferred because this runs during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , () -> {

			name.free();
			rows.forEach(x -> x.name.free());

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
