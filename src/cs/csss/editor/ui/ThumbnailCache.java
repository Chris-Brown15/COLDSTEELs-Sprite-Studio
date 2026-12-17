package cs.csss.editor.ui;

import org.joml.Matrix4f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;

/**
 * A fixed number of square artboard thumbnails, for lists too long to give every artboard one. Whatever lays out the list asks for the
 * artboards it is showing, between {@link #beginRequest()} and {@link #endRequest()}, and {@link #update(Artboard)} gives those artboards
 * textures, reusing the ones of the artboards that went longest without being asked for, and renders them.
 *
 * <p>
 * 	Thumbnails aren't told when their artboards change. Instead, every update redraws a few of the requested thumbnails in turn, so
 * 	what's visible is kept up to date within a few frames.
 * </p>
 *
 * <p>
 * 	Nothing is allocated after construction. The layout and the renderer each fill one of two buffers while the other side reads the one
 * 	published last, so the layout may run on another thread. Texture IDs never change once made, so an ID the layout got from
 * 	{@link #texture(Artboard)} stays valid even if that texture is rendered again or given to another artboard meanwhile. With the small
 * 	capacities this is meant for, looking artboards up by scanning the slots is as fast as hashing, and allocates nothing.
 * </p>
 */
public class ThumbnailCache {

	//thumbnails whose requests are older than this are no longer rendered, such as when the list is hidden
	private static final long REQUEST_TIMEOUT_NANOS = 1_000_000_000L;

	private final int size , capacity , refreshesPerUpdate;

	//render thread only: the slots
	private final FramePreviewTarget[] targets;
	private final Artboard[] owners;
	private final boolean[] rendered;
	private final long[] lastWanted;
	private final Matrix4f projection = new Matrix4f();
	private long updates = 0;
	private int refreshCursor = 0;

	//requests, written by the layout into the buffer not published
	private final Artboard[][] requestBuffers;
	private final int[] requestCounts = new int[2];
	private volatile int publishedRequest = 0;
	private volatile long requestTime = 0;
	private int writingRequest = 1;

	//the artboard and texture of each rendered thumbnail, written by the renderer into the buffer not published
	private final Artboard[][] textureOwnerBuffers;
	private final int[][] textureBuffers;
	private final int[] textureCounts = new int[2];
	private volatile int publishedTextures = 0;

	/**
	 * Creates a thumbnail cache.
	 *
	 * @param size width and height of thumbnails in pixels
	 * @param capacity number of thumbnails kept, which should be more than are visible at once
	 * @param refreshesPerUpdate number of up to date thumbnails redrawn per update, to pick up changes to their artboards
	 */
	public ThumbnailCache(int size , int capacity , int refreshesPerUpdate) {

		this.size = size;
		this.capacity = capacity;
		this.refreshesPerUpdate = refreshesPerUpdate;

		targets = new FramePreviewTarget[capacity];
		owners = new Artboard[capacity];
		rendered = new boolean[capacity];
		lastWanted = new long[capacity];
		for(int i = 0 ; i < capacity ; i++) targets[i] = new FramePreviewTarget();

		requestBuffers = new Artboard[2][capacity];
		textureOwnerBuffers = new Artboard[2][capacity];
		textureBuffers = new int[2][capacity];

	}

	/**
	 * Starts a request, which replaces the previous one when {@link #endRequest()} is called.
	 */
	public void beginRequest() {

		writingRequest = 1 - publishedRequest;
		requestCounts[writingRequest] = 0;

	}

	/**
	 * Asks for a thumbnail of {@code artboard} in the current request. Artboards past the capacity are ignored.
	 *
	 * @param artboard an artboard being shown
	 */
	public void want(Artboard artboard) {

		int count = requestCounts[writingRequest];
		if(count == capacity) return;
		requestBuffers[writingRequest][count] = artboard;
		requestCounts[writingRequest] = count + 1;

	}

	/**
	 * Finishes and publishes the current request. Call every frame the list is shown.
	 */
	public void endRequest() {

		requestTime = System.nanoTime();
		publishedRequest = writingRequest;

	}

	/**
	 * Returns the texture holding {@code artboard}'s thumbnail, or 0 if it has none yet.
	 *
	 * @param artboard an artboard
	 * @return OpenGL ID of a texture, or 0.
	 */
	public int texture(Artboard artboard) {

		int buffer = publishedTextures;
		Artboard[] owners = textureOwnerBuffers[buffer];
		for(int i = 0 , count = textureCounts[buffer] ; i < count ; i++) if(owners[i] == artboard) return textureBuffers[buffer][i];
		return 0;

	}

	/**
	 * Gives the requested artboards thumbnails, renders those that have none, and redraws a few others.
	 *
	 * @param priority {@code @Nullable} artboard whose thumbnail, if requested, is redrawn every update, such as the one being edited
	 */
	@RenderThreadOnly public void update(Artboard priority) {

		if(System.nanoTime() - requestTime > REQUEST_TIMEOUT_NANOS) return;

		int requestBuffer = publishedRequest;
		Artboard[] wanted = requestBuffers[requestBuffer];
		int wantedCount = requestCounts[requestBuffer];

		updates++;
		boolean changed = false;

		for(int i = 0 ; i < wantedCount ; i++) {

			int slot = slotOf(wanted[i]);

			if(slot == -1) {

				slot = leastRecentlyWantedSlot();
				//more artboards are visible than there are thumbnails
				if(slot == -1) continue;

				owners[slot] = wanted[i];
				rendered[slot] = false;
				changed = true;

			}

			lastWanted[slot] = updates;

		}

		//every missing thumbnail is drawn right away, since a small thumbnail is cheap and scrolling shows many new ones at once
		for(int i = 0 ; i < wantedCount ; i++) {

			int slot = slotOf(wanted[i]);
			if(slot != -1 && !rendered[slot]) changed |= render(slot);

		}

		int prioritySlot = priority == null ? -1 : slotOf(priority);
		if(prioritySlot != -1) render(prioritySlot);

		for(int i = 0 ; i < refreshesPerUpdate && i < wantedCount ; i++) {

			refreshCursor = (refreshCursor + 1) % wantedCount;
			int slot = slotOf(wanted[refreshCursor]);
			if(slot != -1 && slot != prioritySlot) render(slot);

		}

		if(changed) publishTextures();

	}

	/**
	 * Copies the rendered slots into the texture buffer not being read and publishes it.
	 */
	private void publishTextures() {

		int buffer = 1 - publishedTextures , count = 0;
		for(int i = 0 ; i < capacity ; i++) if(owners[i] != null && rendered[i]) {

			textureOwnerBuffers[buffer][count] = owners[i];
			textureBuffers[buffer][count] = targets[i].texture();
			count++;

		}

		textureCounts[buffer] = count;
		publishedTextures = buffer;

	}

	/**
	 * Returns the slot given to {@code artboard}, or -1 if it has none.
	 */
	private int slotOf(Artboard artboard) {

		for(int i = 0 ; i < capacity ; i++) if(owners[i] == artboard) return i;
		return -1;

	}

	/**
	 * Returns a slot that wasn't requested this update, preferring empty slots and then the one requested longest ago, or -1 if every slot
	 * was requested this update.
	 */
	private int leastRecentlyWantedSlot() {

		int oldest = -1;
		for(int i = 0 ; i < capacity ; i++) {

			if(owners[i] == null) return i;
			if(lastWanted[i] != updates && (oldest == -1 || lastWanted[i] < lastWanted[oldest])) oldest = i;

		}

		return oldest;

	}

	/**
	 * Draws the thumbnail in {@code slot}, unless its artboard was deleted. Returns whether it was drawn.
	 */
	@RenderThreadOnly private boolean render(int slot) {

		Artboard artboard = owners[slot];
		if(artboard.isFreed()) return false;

		FramePreviewTarget.fitProjection(artboard , size , size , 1f , 0 , 0 , projection);
		targets[slot].begin(size , size);
		artboard.renderTo(projection);
		targets[slot].end();
		rendered[slot] = true;
		return true;

	}

}
