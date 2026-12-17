package cs.csss.ui.menus;

import com.codedisaster.steamworks.SteamPublishedFileID;
import com.codedisaster.steamworks.SteamRemoteStorage.PublishedFileVisibility;

import cs.csss.editor.JythonScriptExecutor;
import cs.csss.steamworks.WorkshopItemData;
import cs.ext.steamworks.Friends;
import sc.core.ui.SCElements.SCUI.SCDynamicRow;
import sc.core.ui.SCNuklear;

/**
 * UI menu for uploading a script to the Steam workshop.
 */
public class SteamWorkshopItemUploadMenu extends EditWorkshopItemMenu {

	private static boolean menuOpen = false;

	private static final float width = 0.28f , height = 0.75f;

	/**
	 * Returns whether an item upload menu is open.
	 *
	 * @return Whether an item upload menu is open.
	 */
	public static boolean menuOpen() {

		return menuOpen;

	}

	private boolean finished = false , finishedValidly = false;

	/**
	 * Creates a new Steam workshop Item upload menu.
	 *
	 * @param nuklear the nuklear factory
	 * @param friends the Steam Friends API
	 * @param scripts the script executor, which checks the chosen script before it is uploaded
	 */
	public SteamWorkshopItemUploadMenu(SCNuklear nuklear , Friends friends , JythonScriptExecutor scripts) {

		super(nuklear , friends , scripts , width , height);

		menuOpen = true;
		visibility = PublishedFileVisibility.Public;

		createNameInput();
		createDescriptionInput();
		createPreviewImageMessage("Drag a PNG into the window to set it as the preview image.");
		createScriptSelect();
		createVisibilitySelection();
		createWorkshopLegalAgreementButton();

		SCDynamicRow finishRow = ui.new SCDynamicRow();
		finishRow.new SCButton("Upload" , () -> {

			if(!tryFinish()) return;
			finishedValidly = true;
			onFinish();

		});

		finishRow.new SCButton("Cancel" , this::onFinish);

	}

	@Override protected SteamPublishedFileID editedItemID() {

		return null;

	}

	@Override public void onFinish() {

		if(finished) return;
		super.onFinish();
		finished = true;
		menuOpen = false;

	}

	/**
	 * Returns whether this UI was finished such that a new workshop item can be uploaded.
	 *
	 * @return {@code true} if this UI was finished such that a new workshop item can be uploaded.
	 */
	public boolean finishedValidly() {

		return finishedValidly;

	}

	/**
	 * Returns whether this UI is finished, which will be the case if the user closes the menu or completes it validly.
	 *
	 * @return Whether this UI is finished, which will be the case if the user closes the menu or completes it validly.
	 */
	public boolean finished() {

		return finished;

	}

	/**
	 * Returns the data of the new item, valid if {@link #finishedValidly()}.
	 *
	 * @return The new item's data.
	 */
	public WorkshopItemData item() {

		return itemData(null , null);

	}

}
