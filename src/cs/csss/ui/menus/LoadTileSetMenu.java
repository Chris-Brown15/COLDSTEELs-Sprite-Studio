package cs.csss.ui.menus;

import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.TEXT_MIDDLE;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_MOVABLE;
import static sc.core.ui.SCUIConstants.UI_TITLED;

import cs.csss.engine.Engine;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Asks for the {@code .ctst} file of a tile set to load, typed or dropped into Sprite Studio. Its images and {@code .nvq} files are found
 * beside it.
 */
public class LoadTileSetMenu extends DroppedFileAcceptingDialogue {

	private static final int WIDTH = 520 , HEIGHT = 190;

	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final SCTextEditor path;
	private volatile boolean finished = false;
	private String chosen;

	/**
	 * Creates the menu.
	 *
	 * @param nuklear the Nuklear factory
	 */
	public LoadTileSetMenu(SCNuklear nuklear) {

		this.nuklear = nuklear;
		ui = new SCUserInterface(nuklear , "Load Tile Set" , (nuklear.windowWidth() - WIDTH) / 2 , (nuklear.windowHeight() - HEIGHT) / 2 , WIDTH , HEIGHT);
		ui.flags = UI_TITLED|UI_BORDERED|UI_MOVABLE;

		ui.new SCDynamicRow(20).new SCText("Drop a .ctst file into Sprite Studio, or type its path:" , TEXT_LEFT|TEXT_MIDDLE);
		path = ui.new SCDynamicRow(30).new SCTextEditor(1024);

		SCDynamicRow buttons = ui.new SCDynamicRow(30);
		buttons.new SCButton("Load" , () -> {

			String typed = path.toString().strip();
			//quotes are what Windows' Copy As Path gives
			if(typed.length() > 1 && typed.startsWith("\"") && typed.endsWith("\"")) typed = typed.substring(1 , typed.length() - 1);
			if(typed.isEmpty()) return;
			chosen = typed;
			finish();

		});

		buttons.new SCButton("Cancel" , this::finish);

	}

	private void finish() {

		if(finished) return;
		finished = true;
		nuklear.removeUserInterface(ui);
		//deferred because this may run during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);
		onFinish();

	}

	@Override public void acceptDroppedFilePath(String... filepaths) {

		defaultAcceptDroppedFilePath(filepaths);
		path.setStringBuffer(filepaths[0]);

	}

	/** @return whether the menu closed */
	public boolean isFinished() {

		return finished;

	}

	/** @return the path chosen, or {@code null} if the menu was cancelled */
	public String get() {

		return chosen;

	}

}
