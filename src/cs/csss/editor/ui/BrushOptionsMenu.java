package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.nk_button_text;
import static org.lwjgl.nuklear.Nuklear.nk_label_wrap;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_option_label;
import static org.lwjgl.nuklear.Nuklear.nk_propertyi;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static sc.core.ui.SCUIConstants.*;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import org.lwjgl.nuklear.NkContext;

import cs.csss.editor.Editor;
import cs.csss.editor.RegionLayerMode;
import cs.csss.editor.RotationStep;
import cs.csss.editor.SelectionShape;
import cs.csss.editor.brush.CSSSBrush;
import cs.csss.editor.brush.CSSSModifyingBrush;
import cs.csss.editor.brush.CSSSObjectBrush;
import cs.csss.editor.brush.Select_AreaBrush;
import cs.csss.ui.menus.SelectScriptMenu;
import cs.csss.ui.utils.UIUtils;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * The options of one brush, opened beside its icon in the {@link BrushStrip} by double clicking it. It shows the brush's description, then
 * what the brush has: a radius for modifying brushes, the choice of shape or line for object brushes, and the scripts a script brush can be
 * made from. It stays open while the brush is used, until its close button is pressed, its icon is double clicked again, or another brush
 * is picked.
 */
public class BrushOptionsMenu {

	//the Select Area brush's layer modes, kept so laying out the menu makes no array each frame
	private static final RegionLayerMode[] LAYER_MODES = RegionLayerMode.values();
	private static final SelectionShape[] SELECTION_SHAPES = SelectionShape.values();
	private static final RotationStep[] ROTATION_STEPS = RotationStep.values();

	private static final int
		WIDTH = 280 ,
		ROW = 30 ,
		OPTION_ROW = 24 ,
		LABEL_ROW = 20 ,
		//room for the rows this menu can have: description, radius, the layer modes, the label and buttons of scripts, and options or scripts
		MAX_FIXED_ROWS = 12;

	/**
	 * What a script brush's menu needs: the folder its scripts are in, how to make the brush from one, and the file name of the one it was
	 * made from.
	 *
	 * @param directory name of the script folder, such as {@code "brushes"}
	 * @param choose makes the brush from a script file
	 * @param chosenFileName file name of the script the brush was made from, or {@code null}
	 */
	public record ScriptChoice(String directory , Consumer<File> choose , Supplier<String> chosenFileName) {}

	private final Editor editor;
	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	//the brush of an entry of the strip, which for script brushes changes when a script is chosen
	private final IntFunction<CSSSBrush> brushOfEntry;

	private boolean open = false;
	private int entry = -1;
	private int anchorRightX , anchorTopY;
	private String description = "";
	private int descriptionLines = 1;
	private float descriptionHeight;
	private String[] objectNames = new String[0];
	private ScriptChoice script;
	private List<File> scripts = List.of();
	private String[] scriptNames = new String[0];
	private int highlightedScript = -1;

	//rows the menu had when its height was last worked out, and that height
	private int sizedRows = -1;
	private int height = 100;
	private float[] rowHeights = new float[MAX_FIXED_ROWS + 8];

	/**
	 * Creates the menu, hidden.
	 *
	 * @param editor the editor
	 * @param nuklear the Nuklear factory
	 * @param brushOfEntry returns the brush of an entry of the strip, or {@code null} for a script brush with no script yet
	 */
	public BrushOptionsMenu(Editor editor , SCNuklear nuklear , IntFunction<CSSSBrush> brushOfEntry) {

		this.editor = editor;
		this.nuklear = nuklear;
		this.brushOfEntry = brushOfEntry;

		ui = new SCUserInterface(nuklear , "Brush Options" , 0 , 0 , WIDTH , height);
		ui.flags = UI_TITLED|UI_BORDERED|UI_CLOSABLE;
		ui.attachedLayout(this::layout);
		//the constructor adds it; it is only added while open
		nuklear.removeUserInterface(ui);

	}

	/**
	 * Opens the menu for an entry of the strip, beside the icon whose top is {@code iconTopY}. Opening it for another entry replaces it.
	 *
	 * @param entry index of the entry in the strip
	 * @param name name of the brush, the menu's title
	 * @param description what the brush does
	 * @param script what a script brush needs, or {@code null} for other brushes
	 * @param stripRightX right edge of the strip
	 * @param iconTopY top of the icon
	 */
	public void open(int entry , String name , String description , ScriptChoice script , int stripRightX , int iconTopY) {

		this.entry = entry;
		this.description = description != null ? description : "";
		this.script = script;
		anchorRightX = stripRightX;
		anchorTopY = iconTopY;
		ui.setDisplayName(name);

		//the options are copied so laying them out doesn't make an iterator every frame
		CSSSBrush brush = brushOfEntry.apply(entry);
		if(brush instanceof CSSSObjectBrush<?> objectBrush) objectNames = objectBrush.objectNames().toArray(String[]::new);
		else objectNames = new String[0];

		if(script != null) refreshScripts();

		descriptionLines = -1;
		sizedRows = -1;
		open = true;

	}

	/**
	 * Closes the menu.
	 */
	public void close() {

		open = false;
		entry = -1;

	}

	/**
	 * Returns whether the menu is open.
	 *
	 * @return {@code true} if open.
	 */
	public boolean isOpen() {

		return open;

	}

	/**
	 * Returns the strip entry the menu is open for, or -1 if it's closed.
	 *
	 * @return An entry index, or -1.
	 */
	public int entry() {

		return entry;

	}

	/**
	 * Shows or hides the menu as needed and places it. Call every frame from the strip's layout.
	 *
	 * @param context the Nuklear context
	 * @param windowHeight height of the window
	 */
	void update(NkContext context , int windowHeight) {

		//its close button hides it
		if(open && nuklear.hasUserInterface(ui) && ui.hidden()) close();

		Popups.sync(nuklear , ui , open);
		if(!open) return;

		if(descriptionLines == -1) {

			//wrapped text needs a line per menu width of text, and words that don't fit move to the next line, so some room is added
			float textWidth = WIDTH - 2 * context.style().window().padding().x() - 16;
			descriptionLines = description.isEmpty() ? 0 : Math.max(1 , (int) Math.ceil(UIUtils.textLength(description) * 1.15f / textWidth));
			descriptionHeight = descriptionLines * (context.style().font().height() + 4);

		}

		int rows = rowSignature();
		if(rows != sizedRows) {

			height = Popups.windowHeight(context , true , rowHeights , fillRowHeights());
			sizedRows = rows;

		}

		Popups.placeRightOf(ui , anchorRightX , anchorTopY , WIDTH , height , windowHeight);

	}

	private void layout(NkContext context) {

		CSSSBrush brush = brushOfEntry.apply(entry);

		if(descriptionLines > 0) {

			nk_layout_row_dynamic(context , descriptionHeight , 1);
			nk_label_wrap(context , description);

		}

		if(brush instanceof CSSSModifyingBrush modifying) {

			nk_layout_row_dynamic(context , ROW , 1);
			modifying.radius(nk_propertyi(context , "Radius" , 1 , modifying.radius() + 1 , editor.maxBrushRadius() , 1 , 1) - 1);

		}

		if(brush instanceof CSSSObjectBrush<?> objectBrush && objectNames.length > 0) {

			nk_layout_row_dynamic(context , OPTION_ROW , 1);
			String active = objectBrush.activeDescriptorName();
			for(String name : objectNames) {

				boolean isActive = name.equals(active);
				if(nk_option_label(context , name , isActive) && !isActive) objectBrush.activeDescriptor(name);

			}

		}

		if(brush instanceof Select_AreaBrush selectArea) {

			nk_layout_row_dynamic(context , OPTION_ROW , 1);
			for(RegionLayerMode layerMode : LAYER_MODES) {

				boolean isActive = selectArea.layerMode() == layerMode;
				if(nk_option_label(context , layerMode.label() , isActive) && !isActive) selectArea.layerMode(layerMode);

			}

			for(SelectionShape shape : SELECTION_SHAPES) {

				boolean isActive = selectArea.selectionShape() == shape;
				if(nk_option_label(context , shape.label() , isActive) && !isActive) selectArea.selectionShape(shape);

			}

			for(RotationStep step : ROTATION_STEPS) {

				boolean isActive = selectArea.rotationStep() == step;
				if(nk_option_label(context , step.label() , isActive) && !isActive) selectArea.rotationStep(step);

			}

		}

		if(script != null) layoutScripts(context);

	}

	private void layoutScripts(NkContext context) {

		nk_layout_row_dynamic(context , LABEL_ROW , 1);
		nk_text(context , scriptNames.length == 0 ? "No scripts found." : "Scripts:" , TEXT_LEFT|TEXT_CENTERED);

		if(scriptNames.length > 0) {

			nk_layout_row_dynamic(context , OPTION_ROW , 1);
			for(int i = 0 ; i < scriptNames.length ; i++) if(nk_option_label(context , scriptNames[i] , i == highlightedScript)) highlightedScript = i;

		}

		nk_layout_row_dynamic(context , ROW , 2);
		if(nk_button_text(context , "Refresh")) refreshScripts();
		if(nk_button_text(context , "Select") && highlightedScript >= 0) {

			script.choose().accept(scripts.get(highlightedScript));
			CSSSBrush made = brushOfEntry.apply(entry);
			if(made != null) editor.setBrushTo(made);
			//a modifying script brush now has a radius to show
			sizedRows = -1;

		}

	}

	private void refreshScripts() {

		scripts = SelectScriptMenu.availableScripts(script.directory());
		scriptNames = new String[scripts.size()];
		String chosen = script.chosenFileName().get();
		highlightedScript = -1;
		for(int i = 0 ; i < scriptNames.length ; i++) {

			scriptNames[i] = scripts.get(i).getName();
			if(scriptNames[i].equals(chosen)) highlightedScript = i;

		}

		if(highlightedScript == -1 && scriptNames.length > 0) highlightedScript = 0;
		sizedRows = -1;

	}

	//a number that changes whenever the menu's rows do, so its height is only worked out again then
	private int rowSignature() {

		CSSSBrush brush = brushOfEntry.apply(entry);
		int rows = descriptionLines;
		if(brush instanceof CSSSModifyingBrush) rows += 100;
		if(brush instanceof CSSSObjectBrush<?>) rows += 1000 * objectNames.length;
		if(brush instanceof Select_AreaBrush) rows += 100000;
		if(script != null) rows += 10000 * (scriptNames.length + 1);
		return rows;

	}

	//writes the heights of the menu's rows into rowHeights and returns how many there are
	private int fillRowHeights() {

		CSSSBrush brush = brushOfEntry.apply(entry);
		int rows = objectNames.length + scriptNames.length + MAX_FIXED_ROWS;
		if(rowHeights.length < rows) rowHeights = new float[rows];

		int count = 0;
		if(descriptionLines > 0) rowHeights[count++] = descriptionHeight;
		if(brush instanceof CSSSModifyingBrush) rowHeights[count++] = ROW;
		if(brush instanceof CSSSObjectBrush<?>) for(int i = 0 ; i < objectNames.length ; i++) rowHeights[count++] = OPTION_ROW;
		if(brush instanceof Select_AreaBrush) for(int i = 0 ; i < LAYER_MODES.length + SELECTION_SHAPES.length + ROTATION_STEPS.length ; i++) rowHeights[count++] = OPTION_ROW;
		if(script != null) {

			rowHeights[count++] = LABEL_ROW;
			for(int i = 0 ; i < scriptNames.length ; i++) rowHeights[count++] = OPTION_ROW;
			rowHeights[count++] = ROW;

		}

		return count;

	}

	/**
	 * Frees the window. It is only in Nuklear's list while open, so Nuklear doesn't free it when it shuts down.
	 */
	public void shutDown() {

		ui.shutDown();

	}
}
