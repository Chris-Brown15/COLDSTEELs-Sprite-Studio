/**
 *
 */
package cs.csss.steamworks;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.Stream;

import com.codedisaster.steamworks.SteamPublishedFileID;
import com.codedisaster.steamworks.SteamRemoteStorage.PublishedFileVisibility;
import com.codedisaster.steamworks.SteamRemoteStorage.WorkshopFileType;
import com.codedisaster.steamworks.SteamResult;
import com.codedisaster.steamworks.SteamUGCDetails;
import com.codedisaster.steamworks.SteamUGCUpdateHandle;

import cs.csss.annotation.Nullable;
import cs.csss.engine.Engine;
import cs.csss.engine.Logging;
import cs.csss.misc.files.CSFolder;
import cs.ext.steamworks.SteamApplicationData;
import cs.ext.steamworks.SteamLanguages;
import cs.ext.steamworks.UGC;

/**
 * Uploads Workshop items, new and updated, and holds the last query for the items the user published.
 * <p>
 * 	Steam is the record of the user's items. Locally, each item has a folder {@code program/workshop/items/<ID>/}, named by its decimal
 * 	published file ID. Its {@code content} folder is what is uploaded: a copy of the script and the item meta file, made again for every
 * 	upload. Its {@code local.properties} file remembers the item's visibility, which Steam's queries don't return.
 * </p>
 * <p>
 * 	One upload runs at a time. For a new item, {@link #beginNewItem} asks Steam to create the item; when Steam answers,
 * 	{@link #created} or {@link #creationFailed} continues. An update is submitted at once by {@link #beginUpdate}. Either way,
 * 	{@link #submitted} finishes it when Steam answers the submit. These run on the main thread, which also runs Steam's callbacks.
 * </p>
 */
public class WorkshopUploadHelper {

	private static final String
		itemsFolderName = "items" ,
		contentFolderName = "content" ,
		localFileName = "local.properties" ,
		visibilityKey = "visibility";

	private static WorkshopItemData pending = null;
	private static boolean pendingIsNew = false;
	private static SteamUGCUpdateHandle pendingHandle = null;

	private static SteamUGCDetails[] lastQueryForCreations = null;
	private static boolean queryPending = false;

	/**
	 * Returns whether an upload is in progress, from the request to create an item, or the submit of an update, until Steam answers.
	 *
	 * @return Whether an upload is in progress.
	 */
	public static boolean busy() {

		return pending != null;

	}

	/**
	 * Returns the handle of the update being submitted, for reading its progress.
	 *
	 * @return The handle of the update being submitted, or {@code null} if none is being submitted, such as while a new item is created.
	 */
	public static SteamUGCUpdateHandle uploadHandle() {

		return pendingHandle;

	}

	/**
	 * Starts uploading a new item by asking Steam to create it. Steam's answer calls {@link #created} or {@link #creationFailed}.
	 *
	 * @param ugc the Steam UGC
	 * @param item the item's data, whose ID is ignored
	 * @throws IllegalStateException if an upload is in progress.
	 */
	public static void beginNewItem(UGC ugc , WorkshopItemData item) {

		if(busy()) throw new IllegalStateException("A Workshop upload is in progress.");
		pending = item.withID(null);
		pendingIsNew = true;
		ugc.createItem(SteamApplicationData.steamAppID() , WorkshopFileType.Community);

	}

	/**
	 * Continues a new item's upload once Steam created the item, submitting its content and details.
	 *
	 * @param engine the engine
	 * @param ugc the Steam UGC
	 * @param ID published file ID of the created item
	 */
	public static void created(Engine engine , UGC ugc , SteamPublishedFileID ID) {

		if(pending == null || !pendingIsNew) {

			Logging.syserrln("Steam created a Workshop item while no new item was being uploaded; ID " + WorkshopItemData.IDString(ID));
			return;

		}

		pending = pending.withID(ID);
		submit(engine , ugc , "Initial upload");

	}

	/**
	 * Ends a new item's upload because Steam couldn't create the item. The caller tells the user why.
	 */
	public static void creationFailed() {

		clear();

	}

	/**
	 * Uploads an update of an existing item.
	 *
	 * @param engine the engine
	 * @param ugc the Steam UGC
	 * @param item the item's new data, with the ID of the item to update
	 * @throws IllegalStateException if an upload is in progress.
	 * @throws NullPointerException if the ID of {@code item} is {@code null}.
	 */
	public static void beginUpdate(Engine engine , UGC ugc , WorkshopItemData item) {

		if(busy()) throw new IllegalStateException("A Workshop upload is in progress.");
		Objects.requireNonNull(item.ID());
		pending = item;
		pendingIsNew = false;
		submit(engine , ugc , item.changeNote());

	}

	/**
	 * Finishes the upload in progress once Steam answered its submit, telling the user how it went. A new item whose first submit failed is
	 * deleted, so no empty item is left on the Workshop.
	 *
	 * @param engine the engine
	 * @param ugc the Steam UGC
	 * @param ID published file ID of the submitted item
	 * @param result Steam's result
	 */
	public static void submitted(Engine engine , UGC ugc , SteamPublishedFileID ID , SteamResult result) {

		boolean ours = pending != null && ID.equals(pending.ID());

		if(result == SteamResult.OK) {

			if(ours) try {

				writeLocalRecord(pending);

			} catch(IOException e) {

				//only the visibility shown by the update menu is lost, so the upload still succeeded
				e.printStackTrace();

			}

			engine.newNotificationBox("Upload Successful" , "Your item was uploaded or updated successfully.");

		} else if(ours && pendingIsNew) {

			ugc.deleteItem(ID);
			engine.newNotificationBox(
				"Upload Failed" ,
				"Steam returned " + result.name() + ". The new item was removed from the Workshop, so you can try again."
			);

		} else engine.newNotificationBox("Upload Failed" , "Steam returned " + result.name() + ". The item was not changed.");

		if(ours) clear();

	}

	/**
	 * Marks the query for the user's items as sent, forgetting the results of the last one.
	 */
	public static void queryStarted() {

		queryPending = true;
		lastQueryForCreations = null;

	}

	/**
	 * Accepts and stores the results of the last query for items created by the current user.
	 *
	 * @param results results of the last query for the user's items, or {@code null} if it failed
	 */
	public static void acceptLastQueryForUGC(@Nullable SteamUGCDetails[] results) {

		lastQueryForCreations = results;
		queryPending = false;

	}

	/**
	 * Returns whether a query for the user's items was sent and Steam hasn't answered it yet.
	 *
	 * @return Whether a query for the user's items is pending.
	 */
	public static boolean queryPending() {

		return queryPending;

	}

	/**
	 * Returns the results of the last query for the user's items.
	 *
	 * @return The results of the last query for the user's items, or {@code null} if it is pending or failed.
	 */
	public static SteamUGCDetails[] lastQueryForCreations() {

		return lastQueryForCreations;

	}

	/**
	 * Returns the visibility the item was last uploaded with from this computer.
	 *
	 * @param ID published file ID of an item
	 * @return The visibility, or {@code null} if this computer has no record of it.
	 */
	public static PublishedFileVisibility recordedVisibility(SteamPublishedFileID ID) {

		File record = new File(itemFolder(ID) , localFileName);
		if(!record.isFile()) return null;

		Properties properties = new Properties();
		try(FileInputStream reader = new FileInputStream(record)) {

			properties.load(reader);
			return PublishedFileVisibility.valueOf(properties.getProperty(visibilityKey));

		} catch(IOException | RuntimeException e) {

			e.printStackTrace();
			return null;

		}

	}

	/**
	 * Returns the script last uploaded for the item from this computer.
	 *
	 * @param ID published file ID of an item
	 * @return The uploaded copy of the script, or {@code null} if this computer has none.
	 */
	public static File stagedScript(SteamPublishedFileID ID) {

		File[] scripts = new File(itemFolder(ID) , contentFolderName).listFiles((_ , name) -> name.endsWith(".py"));
		return scripts == null || scripts.length == 0 ? null : scripts[0];

	}

	/**
	 * Forgets the item after it was deleted from the Workshop: deletes this computer's folder for it and removes it from the last query's
	 * results, since Steam may still return it for a while.
	 *
	 * @param ID published file ID of an item
	 */
	public static void forgetItem(SteamPublishedFileID ID) {

		if(lastQueryForCreations != null) lastQueryForCreations = Stream.of(lastQueryForCreations)
			.filter(x -> !x.getPublishedFileID().equals(ID))
			.toArray(SteamUGCDetails[]::new);

		try {

			deleteRecursively(itemFolder(ID).toPath());

		} catch(IOException e) {

			e.printStackTrace();

		}

	}

	/*
	 * Stages the pending item's content and submits it with its details. Staging failures end the upload, deleting a new item.
	 */
	private static void submit(Engine engine , UGC ugc , @Nullable String changeNote) {

		File content;

		try {

			content = stage(pending);

		} catch(IOException | RuntimeException e) {

			e.printStackTrace();
			if(pendingIsNew) ugc.deleteItem(pending.ID());
			engine.newNotificationBox("Upload Failed" , "The script couldn't be prepared for upload: " + e.getMessage());
			clear();
			return;

		}

		SteamUGCUpdateHandle handle = ugc.startItemUpdate(SteamApplicationData.steamAppID() , pending.ID());
		ugc.setItemTitle(handle , pending.title());
		ugc.setItemDescription(handle , pending.description());
		ugc.setItemUpdateLanguage(handle , SteamLanguages.English.APILanguageCode);
		ugc.setItemVisibility(handle , pending.visibility());
		ugc.setItemTags(handle , pending.tags());
		ugc.setItemContent(handle , content.getAbsolutePath());
		//without a new image, Steam keeps the item's current preview
		if(pending.previewImagePath() != null) ugc.setItemPreview(handle , pending.previewImagePath());
		ugc.submitItemUpdate(handle , changeNote);

		pendingHandle = handle;
		engine.startWorkshopUploadProgress();

	}

	/*
	 * Makes the item's content folder hold only a copy of its script and its item meta file, returning the folder. Steam reads the folder
	 * after the submit, so it isn't touched again until the upload finished.
	 */
	private static File stage(WorkshopItemData item) throws IOException {

		File script = new File(item.scriptPath());
		if(!script.isFile()) throw new IOException(script.getName() + " doesn't exist anymore.");

		File content = new File(itemFolder(item.ID()) , contentFolderName);
		deleteRecursively(content.toPath());
		Files.createDirectories(content.toPath());

		Files.copy(script.toPath() , new File(content , script.getName()).toPath() , StandardCopyOption.REPLACE_EXISTING);
		String name = script.getName();
		WorkshopItemData.writeItemMeta(content , name.substring(0 , name.length() - ".py".length()) , item.tags());

		return content;

	}

	private static void writeLocalRecord(WorkshopItemData item) throws IOException {

		Properties properties = new Properties();
		properties.setProperty(visibilityKey , item.visibility().name());
		try(FileOutputStream writer = new FileOutputStream(new File(itemFolder(item.ID()) , localFileName))) {

			properties.store(writer , "Sprite Studio's record of a Workshop item");

		}

	}

	private static File itemFolder(SteamPublishedFileID ID) {

		File workshop = CSFolder.getRoot("program").getOrCreateSubdirectory("workshop").asFile();
		return new File(new File(workshop , itemsFolderName) , WorkshopItemData.IDString(ID));

	}

	private static void deleteRecursively(Path path) throws IOException {

		if(!Files.exists(path)) return;
		try(Stream<Path> paths = Files.walk(path)) {

			//deepest first, so folders are empty when deleted
			for(Path x : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) Files.delete(x);

		}

	}

	private static void clear() {

		pending = null;
		pendingIsNew = false;
		pendingHandle = null;

	}

	private WorkshopUploadHelper() {}

}
