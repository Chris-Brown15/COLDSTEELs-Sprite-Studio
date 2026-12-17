package cs.csss.steamworks;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;

import cs.csss.misc.files.CSFolder;
import cs.ext.steamworks.WorkshopItemIDAndInfo;
import sc.core.SCShutDown;

/**
 * Remembers which Workshop scripts the user agreed to run. Workshop scripts can do anything a program can, so the user is asked before one
 * first runs.
 * <p>
 * 	An approval names the item and the time its script file was last written, which changes when Steam installs an update of the item, so
 * 	the user is asked again after every update. Approvals are kept in {@code program/workshop/trusted items.txt}, one per line, and read
 * 	once into memory, which {@link #shutDown()} frees.
 * </p>
 */
public class WorkshopTrust implements SCShutDown {

	private static final String fileName = "trusted items.txt";

	/**
	 * Returns the approval key of the script of an installed Workshop item.
	 *
	 * @param item an installed Workshop item
	 * @param script the item's script
	 * @return The key naming the item and this version of its script.
	 */
	public static String key(WorkshopItemIDAndInfo item , File script) {

		return WorkshopItemData.IDString(item.ID) + " " + script.lastModified();

	}

	/**
	 * Returns the approval key of a script in the folder Steam installs a Workshop item of the app in,
	 * {@code ...\workshop\content\<app ID>\<item ID>\}, read from the path alone, so it is known without Steam running. Steam names the
	 * folder after the item's ID in decimal, as {@link #key(WorkshopItemIDAndInfo, File)} writes it.
	 *
	 * @param script a script
	 * @param appID the app whose items are looked for
	 * @return The key, or {@code null} if {@code script} isn't directly in such a folder.
	 */
	public static String keyFromInstallFolder(File script , int appID) {

		Path item = script.toPath().toAbsolutePath().normalize().getParent();
		Path app = item != null ? item.getParent() : null;
		Path content = app != null ? app.getParent() : null;
		Path workshop = content != null ? content.getParent() : null;
		if(workshop == null || item.getFileName() == null || app.getFileName() == null) return null;

		boolean installed =
			workshop.getFileName() != null && workshop.getFileName().toString().equalsIgnoreCase("workshop") &&
			content.getFileName().toString().equalsIgnoreCase("content") &&
			app.getFileName().toString().equals(String.valueOf(appID)) &&
			item.getFileName().toString().matches("\\d+");

		return installed ? item.getFileName() + " " + script.lastModified() : null;

	}

	/**
	 * Returns whether {@code script} is anywhere inside a {@code workshop\content} folder, where Steam installs Workshop items.
	 *
	 * @param script a script
	 * @return Whether it is in a Workshop folder.
	 */
	public static boolean inWorkshopFolder(File script) {

		Path path = script.toPath().toAbsolutePath().normalize();
		for(Path folder = path.getParent() ; folder != null && folder.getParent() != null ; folder = folder.getParent()) {

			Path name = folder.getFileName() , parentName = folder.getParent().getFileName();
			if(name != null && parentName != null && name.toString().equalsIgnoreCase("content") && parentName.toString().equalsIgnoreCase("workshop")) {

				return true;

			}

		}

		return false;

	}

	private HashSet<String> approved = null;
	private boolean freed = false;

	/**
	 * Returns whether the user agreed to run the script named by {@code key}.
	 *
	 * @param key a key from {@link #key(WorkshopItemIDAndInfo , File)}
	 * @return Whether the script was approved.
	 */
	public synchronized boolean approved(String key) {

		return approvals().contains(key);

	}

	/**
	 * Records that the user agreed to run the script named by {@code key}.
	 *
	 * @param key a key from {@link #key(WorkshopItemIDAndInfo , File)}
	 */
	public synchronized void approve(String key) {

		if(!approvals().add(key)) return;

		try {

			Files.writeString(
				file().toPath() ,
				key + System.lineSeparator() ,
				StandardCharsets.UTF_8 ,
				StandardOpenOption.CREATE ,
				StandardOpenOption.APPEND
			);

		} catch(IOException e) {

			//the approval still holds until Sprite Studio closes
			e.printStackTrace();

		}

	}

	@Override public synchronized void shutDown() {

		if(approved != null) approved.clear();
		approved = null;
		freed = true;

	}

	@Override public synchronized boolean isFreed() {

		return freed;

	}

	private HashSet<String> approvals() {

		if(approved != null) return approved;

		approved = new HashSet<>();
		File file = file();
		if(file.isFile()) try {

			List<String> lines = Files.readAllLines(file.toPath() , StandardCharsets.UTF_8);
			for(String x : lines) if(!x.isBlank()) approved.add(x.strip());

		} catch(IOException e) {

			e.printStackTrace();

		}

		return approved;

	}

	private static File file() {

		return new File(CSFolder.getRoot("program").getOrCreateSubdirectory("workshop").asFile() , fileName);

	}

}
