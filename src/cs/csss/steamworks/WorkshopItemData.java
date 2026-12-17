/**
 *
 */
package cs.csss.steamworks;

import static cs.csss.misc.files.FileOperations.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Objects;

import com.codedisaster.steamworks.SteamNativeHandle;
import com.codedisaster.steamworks.SteamPublishedFileID;
import com.codedisaster.steamworks.SteamRemoteStorage.PublishedFileVisibility;

import cs.csss.annotation.Nullable;
import cs.csss.editor.ScriptType;

/**
 * The data of one Workshop upload, of a new item or an update of an existing one, as the upload and update menus collect it.
 * <p>
 * 	Also reads and writes the item meta file ({@code .ctsim}), which is uploaded with the script. It holds the item's tags, so an installed
 * 	copy knows its script type without asking Steam.
 * </p>
 *
 * @param ID published file ID of the item to update, or {@code null} for an item not created yet
 * @param title title of the item
 * @param description description of the item
 * @param type script type of the item
 * @param visibility visibility of the item
 * @param tags tags of the item
 * @param scriptPath file path of the script to upload
 * @param previewImagePath file path of a PNG to use as the preview image, or {@code null} to keep the item's current one
 * @param changeNote change note of an update, or {@code null} for none
 */
public record WorkshopItemData(
	@Nullable SteamPublishedFileID ID ,
	String title ,
	String description ,
	ScriptType type ,
	PublishedFileVisibility visibility ,
	String[] tags ,
	String scriptPath ,
	@Nullable String previewImagePath ,
	@Nullable String changeNote
) {

	/**
	 * File extension of item meta files.
	 */
	public static final String itemFileExtension = ".ctsim";

	/**
	 * Returns the decimal form of {@code ID}, which is how Steam shows it, such as in the URL of the item's page.
	 *
	 * @param ID a published file ID
	 * @return Decimal string of {@code ID}.
	 * @throws NullPointerException if {@code ID} is {@code null}.
	 */
	public static String IDString(SteamPublishedFileID ID) {

		return Long.toUnsignedString(SteamNativeHandle.getNativeHandle(Objects.requireNonNull(ID)));

	}

	/**
	 * Writes an item meta file holding {@code tags} to {@code folder}.
	 *
	 * @param folder folder to be uploaded to Steam
	 * @param name name of the file, without its extension
	 * @param tags the tags of the item being uploaded
	 * @throws IOException if an IO error occurs while writing to the file.
	 */
	public static void writeItemMeta(File folder , String name , String[] tags) throws IOException {

		try(FileOutputStream writer = new FileOutputStream(new File(folder , name + itemFileExtension))) {

			putStringArray(tags , writer);

		}

	}

	/**
	 * Reads and returns the tags held by the item meta file at {@code metaFilePath}.
	 *
	 * @param metaFilePath file path to a {@code .ctsim} file
	 * @return The tags.
	 * @throws NullPointerException if {@code metaFilePath} is null.
	 * @throws FileNotFoundException if {@code metaFilePath} does not point to a file.
	 * @throws IllegalArgumentException if {@code metaFilePath} is not a {@code .ctsim} file.
	 * @throws IOException if an IO error occurs during reading.
	 */
	public static String[] loadItemMeta(String metaFilePath) throws FileNotFoundException, IOException {

		Objects.requireNonNull(metaFilePath);
		if(!metaFilePath.endsWith(itemFileExtension)) throw new IllegalArgumentException(metaFilePath + " is not an Item Meta file.");

		try(FileInputStream reader = new FileInputStream(metaFilePath)) {

			return getStringArray(reader);

		}

	}

	/**
	 * Returns a copy of this data whose ID is {@code ID}.
	 *
	 * @param ID published file ID of the item
	 * @return Copy of this data for the item {@code ID}.
	 */
	public WorkshopItemData withID(SteamPublishedFileID ID) {

		return new WorkshopItemData(ID , title , description , type , visibility , tags , scriptPath , previewImagePath , changeNote);

	}

}
