package cs.csss.ui.menus;

import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.TEXT_MIDDLE;
import static sc.core.ui.SCUIConstants.UI_BORDERED;
import static sc.core.ui.SCUIConstants.UI_MOVABLE;
import static sc.core.ui.SCUIConstants.UI_TITLED;

import java.nio.file.Files;
import java.nio.file.Path;

import cs.csss.engine.Engine;
import cs.csss.misc.files.CSFolder;
import cs.csss.project.TileSet;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCRadio;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Asks how to export an authored tile set: its set ID, display name and revision, the folder its files go in, and whether its art is
 * written as colors or as indices plus a palette. Prefilled from the last export, with the revision raised. A folder can be dropped in.
 */
public class ExportTileSetMenu extends DroppedFileAcceptingDialogue {

	/**
	 * What the menu was given.
	 *
	 * @param setId the set ID, a namespace and a name joined by a slash
	 * @param displayName the name shown to users
	 * @param revision the revision
	 * @param folder the folder the files go in
	 * @param fileName the base name of the files
	 * @param indexed whether the art is indices plus a palette
	 */
	public record Choices(String setId , String displayName , long revision , String folder , String fileName , boolean indexed) {}

	private static final int WIDTH = 520 , HEIGHT = 420;

	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final SCTextEditor setId , displayName , revision , folder , fileName;
	private final SCRadio colors , indices;
	private volatile boolean finished = false;
	private volatile String problem = "";
	private Choices chosen;

	/**
	 * Creates the menu.
	 *
	 * @param nuklear the Nuklear factory
	 * @param set the set being exported
	 */
	public ExportTileSetMenu(SCNuklear nuklear , TileSet set) {

		this.nuklear = nuklear;
		ui = new SCUserInterface(nuklear , "Export Tile Set" , (nuklear.windowWidth() - WIDTH) / 2 , (nuklear.windowHeight() - HEIGHT) / 2 , WIDTH , HEIGHT);
		ui.flags = UI_TITLED|UI_BORDERED|UI_MOVABLE;

		String simpleName = set.name().toLowerCase().replaceAll("[^a-z0-9_]+" , "_");

		setId = field("Set ID (namespace/name):" , set.exportSetId().isEmpty() ? "mine/" + simpleName : set.exportSetId());
		displayName = field("Display Name:" , set.name());
		revision = field("Revision:" , Long.toString(set.exportRevision() + 1));
		folder = field("Folder (drop one in):" , set.exportFolder().isEmpty() ? CSFolder.getRoot("exports").getRealPath() : set.exportFolder());
		fileName = field("File Name:" , simpleName);

		ui.new SCDynamicRow(20).new SCText("Art:" , TEXT_LEFT|TEXT_MIDDLE);
		colors = ui.new SCDynamicRow(25).new SCRadio("Colors (one PNG)" , !set.exportIndexed() , () -> {});
		indices = ui.new SCDynamicRow(25).new SCRadio("Indices plus a palette (two PNGs)" , set.exportIndexed() , () -> {});
		SCRadio.groupAll(colors , indices);

		ui.new SCDynamicRow(20).new SCText(() -> problem);

		SCDynamicRow buttons = ui.new SCDynamicRow(30);
		buttons.new SCButton("Export" , this::tryFinish);
		buttons.new SCButton("Cancel" , this::finish);

	}

	private SCTextEditor field(String label , String initial) {

		ui.new SCDynamicRow(20).new SCText(label , TEXT_LEFT|TEXT_MIDDLE);
		SCTextEditor editor = ui.new SCDynamicRow(28).new SCTextEditor(512);
		editor.setStringBuffer(initial);
		return editor;

	}

	private void tryFinish() {

		String id = setId.toString().strip() , name = displayName.toString().strip() , where = folder.toString().strip();
		String file = fileName.toString().strip();
		int slash = id.indexOf('/');
		if(slash <= 0 || slash == id.length() - 1 || id.indexOf('/' , slash + 1) >= 0) {

			problem = "The set ID must be a namespace and a name joined by one slash.";
			return;

		}

		long number;
		try {

			number = Long.parseLong(revision.toString().strip());
			if(number < 0) throw new NumberFormatException();

		} catch(NumberFormatException e) {

			problem = "The revision must be a whole number of 0 or more.";
			return;

		}

		if(name.isEmpty() || file.isEmpty() || file.matches(".*[\\\\/:*?\"<>|].*")) {

			problem = "Give a display name and a file name without \\ / : * ? \" < > |.";
			return;

		}

		if(!Files.isDirectory(Path.of(where))) {

			problem = "The folder doesn't exist.";
			return;

		}

		chosen = new Choices(id , name , number , where , file , indices.checked());
		finish();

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
		Path dropped = Path.of(filepaths[0]);
		folder.setStringBuffer((Files.isDirectory(dropped) ? dropped : dropped.toAbsolutePath().getParent()).toString());

	}

	/** @return whether the menu closed */
	public boolean isFinished() {

		return finished;

	}

	/** @return what was chosen, or {@code null} if the menu was cancelled */
	public Choices get() {

		return chosen;

	}

}
