/**
 *
 */
package cs.csss.ui.menus;

import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;
import static org.lwjgl.nuklear.Nuklear.nk_text;

import java.io.File;
import java.util.Arrays;

import org.lwjgl.system.MemoryStack;

import com.codedisaster.steamworks.SteamPublishedFileID;
import com.codedisaster.steamworks.SteamUGCDetails;

import static sc.core.ui.SCUIConstants.*;

import static cs.csss.ui.utils.UIUtils.toByte;

import cs.csss.editor.JythonScriptExecutor;
import cs.csss.editor.ScriptApi;
import cs.csss.editor.ScriptType;
import cs.csss.engine.Engine;
import cs.csss.misc.files.CSFile;
import cs.csss.misc.files.CSFolder;
import cs.csss.steamworks.WorkshopItemData;
import cs.csss.steamworks.WorkshopUploadHelper;
import cs.ext.steamworks.Friends;
import cs.ext.steamworks.UGC;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCGroup;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCNuklear;

/**
 * Menu for updating or deleting one of the user's Steam Workshop items. The items are listed from a query to Steam, which the engine sends
 * before opening this menu.
 */
public class SteamWorkshopItemUpdateMenu extends EditWorkshopItemMenu {

	private static final float width = 0.35f , height = 0.75f;

	private final Engine engine;

	private final SCNuklear nuklear;

	private boolean readyToClose = false , finishedValidly;

	private SteamUGCDetails item;

	private SCTextEditor changelogInput;

	//labels of the last query's results, made again only when the results change, so the list allocates nothing each frame
	private SteamUGCDetails[] labelledResults = null;
	private String[] labels;

	/**
	 * Creates a new update menu.
	 *
	 * @param nuklear the Nuklear factory
	 * @param friends the Steam Friends API
	 * @param engine the engine
	 * @param scripts the script executor, which checks the chosen script before it is uploaded
	 */
	public SteamWorkshopItemUpdateMenu(SCNuklear nuklear , Friends friends , Engine engine , JythonScriptExecutor scripts) {

		super(nuklear , friends , scripts , width , height);
		this.engine = engine;
		this.nuklear = nuklear;

		SCGroup selectItemGroup = ui.new SCDynamicRow(175).new SCGroup("Select a workshop item to update.");
		selectItemGroup.ui.flags |= UI_BORDERED|UI_TITLED;
		selectItemGroup.ui.attachedLayout((context) -> {

			SteamUGCDetails[] results = WorkshopUploadHelper.lastQueryForCreations();
			if(results == null) {

				nk_layout_row_dynamic(context , 20 , 1);
				nk_text(
					context ,
					WorkshopUploadHelper.queryPending() ? "Loading your Workshop items..." : "Your Workshop items couldn't be loaded from Steam." ,
					TEXT_LEFT|TEXT_MIDDLE
				);

				return;

			}

			if(results != labelledResults) label(results);

			if(results.length == 0) {

				nk_layout_row_dynamic(context , 20 , 1);
				nk_text(context , "You have no Workshop items." , TEXT_LEFT|TEXT_MIDDLE);

			}

			try(MemoryStack stack = MemoryStack.stackPush()) {

				for(int i = 0 ; i < results.length ; i++) {

					nk_layout_row_dynamic(context , 20 , 1);
					//the selected item is one of the results, and identity allocates nothing
					boolean selected = results[i] == item;
					if(nk_selectable_text(context , labels[i] , TEXT_LEFT|TEXT_MIDDLE , toByte(stack , selected)) && !selected) select(results[i]);

				}

			}

		});

		createNameInput();
		createDescriptionInput();
		createPreviewImageMessage("The preview image is unchanged unless you drag a PNG into the window.");
		createScriptSelect();
		createVisibilitySelection();

		SCDynamicRow visibilityNote = ui.new SCDynamicRow(20);
		visibilityNote.doLayout = () -> item != null && visibility == null;
		visibilityNote.new SCText(
			"Choose a visibility; Steam doesn't report it." ,
			TEXT_LEFT|TEXT_MIDDLE ,
			(byte)0xaa ,
			(byte)0xaa ,
			(byte)0x0 ,
			(byte)0xff
		);

		SCDynamicRow changelogRow = ui.new SCDynamicRow();
		changelogRow.new SCText("Change Note:" , TEXT_LEFT|TEXT_CENTERED);
		//Steam allows change notes as long as descriptions
		changelogInput = changelogRow.new SCTextEditor(UGC.PUBLISHED_DOCUMENT_DESCRIPTION_MAX , SCNuklear.NO_FILTER);

		createWorkshopLegalAgreementButton();

	 	SCDynamicRow finishRow = ui.new SCDynamicRow();
		finishRow.new SCButton("Update" , () -> {

			if(item == null || !tryFinish()) return;
			readyToClose = finishedValidly = true;
			onFinish();

		});

		finishRow.new SCButton("Delete" , this::startDelete);

		finishRow.new SCButton("Cancel" , () -> {

			readyToClose = true;
			onFinish();

		});

	}

	@Override protected SteamPublishedFileID editedItemID() {

		return item == null ? null : item.getPublishedFileID();

	}

	/**
	 * Returns whether this menu is ready to close, which will be the case if the Cancel button was pressed or the Update button was
	 * pressed and the menu is in a state to return all the data needed to update the item.
	 *
	 * @return Whether this menu is ready to close.
	 */
	public boolean readyToClose() {

		return readyToClose;

	}

	/**
	 * Returns whether this menu finished in such a state that it could produce an update.
	 *
	 * @return Whether this menu finished in such a state that it could produce an update.
	 */
	public boolean finishedValidly() {

		return finishedValidly;

	}

	/**
	 * Returns the data of the update, valid if {@link #finishedValidly()}.
	 *
	 * @return The update's data.
	 */
	public WorkshopItemData item() {

		return itemData(item.getPublishedFileID() , changeLogInput());

	}

	/**
	 * Gets and returns the input to the changelog field. This can also return {@code null} if no input was given, which the Steam API
	 * takes to mean no changelog should be attached to this update.
	 *
	 * @return Changelog input.
	 */
	public String changeLogInput() {

		String input = changelogInput.toString();
		if(input.equals("")) return null;
		return input;

	}

	/*
	 * Fills the fields from the chosen item. Visibility comes from this computer's record of the item, since Steam's query doesn't return
	 * it; without one, the user must choose. The script is the local script the item was last uploaded from, if it still exists.
	 */
	private void select(SteamUGCDetails details) {

		item = details;
		SteamPublishedFileID ID = details.getPublishedFileID();

		nameInput.setStringBuffer(details.getTitle());
		descriptionEditor.setStringBuffer(details.getDescription());
		previewImageFilePath = null;
		uiFileName = null;
		type = typeOf(details);
		visibility = WorkshopUploadHelper.recordedVisibility(ID);
		scriptFilePath = null;

		File staged = WorkshopUploadHelper.stagedScript(ID);
		if(staged == null || type == null) return;

		CSFolder folder = CSFolder.getRoot("program").getOrCreateSubdirectory("scripts").getOrCreateSubdirectory(type.associatedFolderName);
		for(CSFile x : folder.files()) if(x.name().equals(staged.getName())) scriptFilePath = x.getRealPath();

	}

	private void startDelete() {

		if(item == null) return;

		SteamPublishedFileID ID = item.getPublishedFileID();
		new ConfirmationBox(
			nuklear ,
			"Delete Workshop Item" ,
			"Delete " + item.getTitle() + " from the Workshop? This can't be undone." ,
			.4f ,
			.4f ,
			"Delete" ,
			() -> {

				UGC ugc = engine.UGC();
				if(ugc == null) return;
				//Steam's answer removes the item from the list and deletes its local folder
				ugc.deleteItem(ID);
				clearSelection();

			} ,
			() -> {}
		);

	}

	private void clearSelection() {

		item = null;
		nameInput.setStringBuffer(null);
		descriptionEditor.setStringBuffer(null);
		type = null;
		visibility = null;
		scriptFilePath = previewImageFilePath = uiFileName = null;

	}

	private void label(SteamUGCDetails[] results) {

		labelledResults = results;
		labels = new String[results.length];
		for(int i = 0 ; i < results.length ; i++) {

			ScriptType type = typeOf(results[i]);
			boolean current = type != null && Arrays.asList(tagsOf(results[i])).contains(ScriptApi.VERSION_TAG);
			labels[i] = results[i].getTitle() + (current ? " (" + type.asTagName() + ")" : " (old API)");

		}

	}

	private static ScriptType typeOf(SteamUGCDetails details) {

		for(String x : tagsOf(details)) {

			ScriptType type = ScriptType.fromTagName(x);
			if(type != null) return type;

		}

		return null;

	}

	private static String[] tagsOf(SteamUGCDetails details) {

		String tags = details.getTags();
		if(tags == null || tags.isBlank()) return new String[0];
		String[] split = tags.split(",");
		for(int i = 0 ; i < split.length ; i++) split[i] = split[i].strip();
		return split;

	}

}
