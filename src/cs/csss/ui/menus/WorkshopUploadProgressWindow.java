package cs.csss.ui.menus;

import static sc.core.ui.SCUIConstants.*;

import com.codedisaster.steamworks.SteamUGC.ItemUpdateInfo;
import com.codedisaster.steamworks.SteamUGC.ItemUpdateStatus;
import com.codedisaster.steamworks.SteamUGCUpdateHandle;

import cs.csss.engine.Engine;
import cs.csss.steamworks.WorkshopUploadHelper;
import cs.ext.steamworks.UGC;
import sc.core.SCShutDown;
import sc.core.ui.SCElements.SCUserInterface;
import sc.core.ui.SCNuklear;

/**
 * Small window showing the progress of the Workshop upload in progress. It closes itself once the upload finished, when
 * {@link WorkshopUploadHelper#busy()} is {@code false}. It isn't a dialogue, so the user can keep working while it uploads.
 */
public class WorkshopUploadProgressWindow implements SCShutDown {

	private static final int width = 300 , height = 80;

	private final SCNuklear nuklear;
	private final SCUserInterface ui;
	private final UGC ugc;

	//reused each frame and freed by shutDown
	private ItemUpdateInfo info = new ItemUpdateInfo();

	//remade only when the status or byte counts change, so laying out allocates nothing on most frames
	private String text = "Starting upload...";
	private ItemUpdateStatus lastStatus = null;
	private long lastProcessed = -1 , lastTotal = -1;

	private boolean closed = false;

	/**
	 * Opens a progress window.
	 *
	 * @param nuklear the Nuklear factory
	 * @param ugc the Steam UGC
	 */
	public WorkshopUploadProgressWindow(SCNuklear nuklear , UGC ugc) {

		this.nuklear = nuklear;
		this.ugc = ugc;

		ui = new SCUserInterface(nuklear , "Workshop Upload" , .4f , .05f , width , height);
		ui.flags = UI_BORDERED|UI_TITLED|UI_UNSCROLLABLE;
		ui.attachedLayout((_) -> update());
		ui.new SCDynamicRow(20).new SCText(() -> text , TEXT_LEFT|TEXT_MIDDLE);

	}

	@Override public void shutDown() {

		if(closed) return;
		closed = true;
		info = null;
		nuklear.removeUserInterface(ui);
		//deferred because this may run during the UI's own layout, which would then touch freed elements
		Engine.THE_TEMPORAL.onTrue(() -> true , ui::shutDown);

	}

	@Override public boolean isFreed() {

		return closed;

	}

	private void update() {

		if(closed) return;

		if(!WorkshopUploadHelper.busy()) {

			shutDown();
			return;

		}

		SteamUGCUpdateHandle handle = WorkshopUploadHelper.uploadHandle();
		if(handle == null) return;

		ItemUpdateStatus status = ugc.getItemUpdateProgress(handle , info);
		long processed = info.getBytesProcessed() , total = info.getBytesTotal();
		if(status == lastStatus && processed == lastProcessed && total == lastTotal) return;

		lastStatus = status;
		lastProcessed = processed;
		lastTotal = total;

		String stage = switch(status) {
			case PreparingConfig -> "Preparing details";
			case PreparingContent -> "Preparing content";
			case UploadingContent -> "Uploading content";
			case UploadingPreviewFile -> "Uploading preview image";
			case CommittingChanges -> "Committing changes";
			default -> "Waiting for Steam";
		};

		text = total > 0 ? String.format("%s: %d of %d bytes" , stage , processed , total) : stage + "...";

	}

}
