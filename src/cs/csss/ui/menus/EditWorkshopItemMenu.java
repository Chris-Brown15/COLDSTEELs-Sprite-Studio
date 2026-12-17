/**
 *
 */
package cs.csss.ui.menus;

import static sc.core.ui.SCUIConstants.*;
import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_selectable_text;

import java.io.File;
import java.util.Collection;

import org.lwjgl.system.MemoryStack;

import com.codedisaster.steamworks.SteamPublishedFileID;
import com.codedisaster.steamworks.SteamFriends.OverlayToWebPageMode;
import com.codedisaster.steamworks.SteamRemoteStorage.PublishedFileVisibility;
import com.codedisaster.steamworks.SteamUGCDetails;

import cs.csss.annotation.Nullable;
import cs.csss.editor.JythonScriptExecutor;
import cs.csss.editor.ScriptApi;
import cs.csss.editor.ScriptType;
import cs.csss.engine.Engine;
import cs.csss.misc.files.CSFile;
import cs.csss.misc.files.CSFolder;
import cs.csss.steamworks.WorkshopItemData;
import cs.csss.steamworks.WorkshopUploadHelper;
import cs.csss.ui.utils.UIUtils;
import cs.ext.steamworks.Friends;
import cs.ext.steamworks.UGC;
import sc.core.binary.SCPNG;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCElements.SCUI.SCLayout.SCExtendedText;
import sc.core.ui.SCElements.SCUI.SCLayout.SCGroup;
import sc.core.ui.SCElements.SCUI.SCLayout.SCRadio;
import sc.core.ui.SCElements.SCUI.SCLayout.SCTextEditor;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Contains common UI elements for creating and updating a Workshop item.
 * <p>
 * 	The type and visibility radios show the {@link #type} and {@link #visibility} fields, so setting a field also sets its radios. A script
 * 	is checked with the script executor before the menu finishes, so a script that can't run isn't uploaded.
 * </p>
 */
abstract class EditWorkshopItemMenu extends DroppedFileAcceptingDialogue {

	protected static final int numberOfTypesOfItemsToUpload = 4 , numberOfVisibilityOptions = 3;

	protected SCTextEditor nameInput , descriptionEditor;

	protected SCRadio[] scriptTypeRadios , visibilityOptions;

	protected String name , description , scriptFilePath , previewImageFilePath = null , uiFileName = null;

	protected ScriptType type = null;

	protected PublishedFileVisibility visibility = null;

	protected final SCUserInterface ui;

	private final SCNuklear nuklear;

	private final Friends friends;

	private final JythonScriptExecutor scripts;

	private boolean inputNameMatchesExisting;

	EditWorkshopItemMenu(SCNuklear nuklear , Friends friends , JythonScriptExecutor scripts , float width , float height) {

		this.nuklear = nuklear;
		this.friends = friends;
		this.scripts = scripts;
		ui = new SCUserInterface(nuklear , "Workshop Item Upload" , .5f - (width / 2) , .5f - (height / 2) , width , height);
		ui.flags = UI_TITLED|UI_BORDERED;

	}

	/**
	 * Returns the ID of the item being edited, whose own title doesn't count as taken.
	 *
	 * @return ID of the item being edited, or {@code null} if a new item is being made.
	 */
	protected abstract SteamPublishedFileID editedItemID();

	protected void createNameInput() {

		SCDynamicRow nameInputRow = ui.new SCDynamicRow();
		nameInputRow.new SCText("Workshop Item Name:" , TEXT_LEFT|TEXT_MIDDLE);
		nameInput = nameInputRow.new SCTextEditor(UGC.PUBLISHED_DOCUMENT_TITLE_MAX , SCNuklear.NO_FILTER);

		//checked each frame, since the query for the user's items may finish after the menu opens
		ui.attachedLayout((_) -> {

			name = nameInput.toString();
			inputNameMatchesExisting = nameTaken(name);

		});

		SCDynamicRow warning = ui.new SCDynamicRow();
		warning.doLayout = () -> inputNameMatchesExisting;
		warning.new SCText(
			() -> name + " already names one of your Workshop items." ,
			TEXT_LEFT|TEXT_CENTERED ,
			(byte)0xaa ,
			(byte)0xaa ,
			(byte)0x0 ,
			(byte)0xff
		);

	}

	protected void createDescriptionInput() {

		ui.new SCDynamicRow(20).new SCText("Workshop Item Description:" , TEXT_LEFT|TEXT_MIDDLE);
		descriptionEditor = ui.new SCDynamicRow(175).new SCTextEditor(UGC.PUBLISHED_DOCUMENT_DESCRIPTION_MAX , SCNuklear.NO_FILTER);
		descriptionEditor.flags |= EDIT_MULTILINE;

	}

	protected void createPreviewImageMessage(String withoutImage) {

		SCDynamicRow previewImageMessageRow = ui.new SCDynamicRow(20);
		previewImageMessageRow.new SCText(
			() -> uiFileName != null ? "Preview Image: " + uiFileName : withoutImage ,
			TEXT_LEFT|TEXT_MIDDLE ,
			(byte)0x0 ,
			(byte)0x79 ,
			(byte)0x0 ,
			(byte)0xff
		);

	}

	protected void createScriptSelect() {

		SCDynamicRow groupsRow = ui.new SCDynamicRow(34 + (numberOfTypesOfItemsToUpload * 26));
		SCGroup radiosGroup = groupsRow.new SCGroup("Type of Script:");
		radiosGroup.ui.flags |= UI_TITLED|UI_UNSCROLLABLE;

		scriptTypeRadios = new SCRadio[numberOfTypesOfItemsToUpload];
		scriptTypeRadios[0] = typeRadio(radiosGroup , "Artboard Script" , ScriptType.ARTBOARD);
		scriptTypeRadios[1] = typeRadio(radiosGroup , "Project Script" , ScriptType.PROJECT);
		scriptTypeRadios[2] = typeRadio(radiosGroup , "Brush Script" , ScriptType.BRUSH);
		scriptTypeRadios[3] = typeRadio(radiosGroup , "Exporter Script" , ScriptType.EXPORTER);

		SCRadio.groupAll(scriptTypeRadios);

		SCGroup selectScriptGroup = groupsRow.new SCGroup("Uploadable Scripts");
		selectScriptGroup.ui.flags |= UI_TITLED;
		selectScriptGroup.ui.attachedLayout((context) -> {

			if(type == null) return;
			CSFolder containingFolder = CSFolder.getRoot("program").getOrCreateSubdirectory("scripts").getOrCreateSubdirectory(
				type.associatedFolderName
			);

			Collection<CSFile> files = containingFolder.files();
			files.stream()
				.filter(file -> file.name().endsWith(".py") && !Engine.isReservedScriptName(file.name()))
				.forEach(file -> {

					try(MemoryStack stack = MemoryStack.stackPush()) {

						nk_layout_row_dynamic(context , 20 , 1);
						boolean selected = scriptFilePath != null && scriptFilePath.equals(file.getRealPath());
						//clicking the selected script deselects it, clicking another selects that one
						if(nk_selectable_text(context , file.name() , TEXT_LEFT|TEXT_MIDDLE , toByte(stack , selected))) {

							scriptFilePath = selected ? null : file.getRealPath();

						}

					}

				});

		});

	}

	protected void createVisibilitySelection() {

		ui.new SCDynamicRow(20).new SCText("Visibility:" , TEXT_LEFT|TEXT_MIDDLE);
		visibilityOptions = new SCRadio[numberOfVisibilityOptions];
		visibilityOptions[0] = visibilityRadio("Public" , PublishedFileVisibility.Public);
		visibilityOptions[1] = visibilityRadio("Friends" , PublishedFileVisibility.FriendsOnly);
		visibilityOptions[2] = visibilityRadio("Private" , PublishedFileVisibility.Private);

		SCRadio.groupAll(visibilityOptions);

		//visibility tooltips
		UIUtils.toolTip(visibilityOptions[0], "This item is \"visible to everyone.\"");
		UIUtils.toolTip(visibilityOptions[1], "This item is \"visible to friends only.\"");
		UIUtils.toolTip(visibilityOptions[2], "This item is \"only visible to the creator...\"");

	}

	protected void createWorkshopLegalAgreementButton() {

		SCDynamicRow workshopLegalAgreementAcceptRow = ui.new SCDynamicRow(20);
		SCExtendedText agreeText = workshopLegalAgreementAcceptRow.new SCExtendedText(
			"By submitting this item, you agree to the [WLA]."
		);

		agreeText.colorLast("[WLA].", 0x5555ffff);
		agreeText.changeLastButtonStatus("[WLA]." , () -> {

			friends.activateGameOverlayToWebPage("https://steamcommunity.com/sharedfiles/workshoplegalagreement", OverlayToWebPageMode.Default);

		});

	}

	/**
	 * Returns whether every field is filled in validly and the chosen script can run, the reason having been reported if not.
	 *
	 * @return Whether this menu can finish.
	 */
	protected boolean tryFinish() {

		name = nameInput.toString();
		if(name.isBlank() || nameTaken(name)) return false;
		description = descriptionEditor.toString();
		if(description.isBlank()) return false;

		if(type == null || visibility == null || scriptFilePath == null) return false;

		//reports why through ScriptErrors, which the editor shows as a notification
		return scripts.validate(new File(scriptFilePath) , type);

	}

	/**
	 * Returns the data of the upload this menu describes, valid after {@link #tryFinish()} returned {@code true}.
	 *
	 * @param ID ID of the item being updated, or {@code null} for a new item
	 * @param changeNote change note of an update, or {@code null}
	 * @return The upload's data.
	 */
	protected WorkshopItemData itemData(@Nullable SteamPublishedFileID ID , @Nullable String changeNote) {

		return new WorkshopItemData(ID , name , description , type , visibility , tags() , scriptFilePath , previewImageFilePath , changeNote);

	}

	/**
	 * Returns the name the user input in the item name field.
	 *
	 * @return The name the user input in the item name field.
	 */
	public String name() {

		return name;

	}

	/**
	 * Returns the description the user input in the item name field.
	 *
	 * @return The description the user input in the item name field.
	 */
	public String description() {

		return description;

	}

	/**
	 * Returns the type of script the user selected.
	 *
	 * @return The type of script the user selected.
	 */
	public ScriptType scriptType() {

		return type;

	}

	/**
	 * Returns the visibility value of the workshop item.
	 *
	 * @return The visibility value of the workshop item.
	 */
	public PublishedFileVisibility visibility() {

		return visibility;

	}

	/**
	 * Returns the file path to the preview image for the workshop item.
	 *
	 * @return File path to the preview image for the workshop item.
	 */
	public String previewFilePath() {

		return previewImageFilePath;

	}

	/**
	 * Returns the file path the script to upload is located at.
	 *
	 * @return File path the script to upload is located at.
	 */
	public String scriptFilePath() {

		return scriptFilePath;

	}

	/**
	 * Returns the tags of the item: its script type, {@code Script}, and the scripting API version.
	 *
	 * @return Array of the item's tags.
	 */
	public String[] tags() {

		return new String[] {type.asTagName() , "Script" , ScriptApi.VERSION_TAG};

	}

	@Override public void onFinish() {

		super.onFinish();
		nuklear.removeUserInterface(ui);
		//deferred because this may run during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);

	}

	@Override public void acceptDroppedFilePath(String... filepaths) {

		defaultAcceptDroppedFilePath(filepaths);

		String path = filepaths[0];
		if(!path.toLowerCase().endsWith(".png")) return;
		try {

			SCPNG loadedPNG = new SCPNG(path);
			loadedPNG.shutDown();

		} catch(Exception e ) {

			if(Engine.isDebug()) e.printStackTrace();
			return;
		}

		previewImageFilePath = path;
		uiFileName = new File(path).getName();

	}

	/*
	 * Whether name is the title of one of the user's items other than the one being edited. Allocates nothing, since it runs each frame.
	 */
	private boolean nameTaken(String name) {

		SteamUGCDetails[] items = WorkshopUploadHelper.lastQueryForCreations();
		if(items == null) return false;

		SteamPublishedFileID edited = editedItemID();
		for(SteamUGCDetails x : items) if(x.getTitle().equals(name) && !x.getPublishedFileID().equals(edited)) return true;
		return false;

	}

	private SCRadio typeRadio(SCGroup group , String text , ScriptType radioType) {

		return group.ui.new SCDynamicRow(20).new SCRadio(text , () -> type == radioType , () -> {

			//a script from another type's folder isn't of the new type
			if(type != radioType) scriptFilePath = null;
			type = radioType;

		});

	}

	private SCRadio visibilityRadio(String text , PublishedFileVisibility radioVisibility) {

		return ui.new SCDynamicRow(20).new SCRadio(text , () -> visibility == radioVisibility , () -> visibility = radioVisibility);

	}

}
