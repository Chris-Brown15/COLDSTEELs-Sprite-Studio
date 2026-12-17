package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_text_wrap_colored;
import static sc.core.ui.SCUIConstants.*;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.system.MemoryStack;

import java.util.function.Predicate;

import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCNuklear;

/**
 * UI menu for typing a new name for something, such as an artboard or an animation.
 */
public class RenameMenu extends Dialogue {

	private volatile boolean isFinished = false;
	private boolean nameUsable = false;

	private String artboardName;

	private final SCTextEditor textInput;
	private final Runnable finish;

	/**
	 * Creates a new rename menu.
	 *
	 * @param kind what is being renamed, for the title and the message about a name in use, such as "Artboard"
	 * @param currentName the current name, which the text box starts with
	 * @param isUsable whether a name could be given to the thing being renamed; blank names are refused before this is asked
	 * @param nuklear the Nuklear factory
	 */
	public RenameMenu(String kind , String currentName , Predicate<String> isUsable , SCNuklear nuklear) {

		super(nuklear , "Rename " + kind);

		finish = () -> {

			closeDialogue();
			isFinished = true;

		};

		SCDynamicRow row = ui.new SCDynamicRow();
		row.new SCText("New Name:" , TEXT_CENTERED|TEXT_MIDDLE);
		textInput = row.new SCTextEditor(100);
		textInput.setStringBuffer(currentName);

		ui.attachedLayout(context -> {

			String input = textInput.input();
			nameUsable = !input.isBlank() && isUsable.test(input);

			//a blank name is silently refused; a taken one gets an explanation
			if(!input.isBlank() && !nameUsable) {

				try(MemoryStack stack = MemoryStack.stackPush()) {

					nk_layout_row_dynamic(context , 40 , 1);
					NkColor red = NkColor.malloc(stack).set((byte)-1 , (byte)0 , (byte)0 , (byte)-1);
					nk_text_wrap_colored(context , input + " already names an " + kind.toLowerCase() + ". Cannot use this name." , red);

				}

			}

		});

		SCDynamicRow buttonRow = ui.new SCDynamicRow();
		buttonRow.new SCButton("Rename" , this::attemptFinish);
		buttonRow.new SCButton("Cancel" , finish);

	}

	private void attemptFinish() {

		if(nameUsable) {

			artboardName = textInput.input();
			finish.run();

		}

	}

	/**
	 * Returns whether this UI is ready to finish.
	 *
	 * @return Whether this UI is ready to finish.
	 */
	public boolean isFinished() {

		return isFinished;

	}

	/**
	 * Returns the name the user input, or {@code null} if the menu was cancelled.
	 *
	 * @return the name the user input
	 */
	public String get() {

		return artboardName;

	}

}
