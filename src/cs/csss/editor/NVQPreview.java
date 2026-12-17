package cs.csss.editor;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;

import cs.csss.project.Animation;
import cs.csss.project.Artboard;
import cs.csss.project.CSSSProject;
import cs.csss.project.nvq.NVQBuilder;
import net.steelsoftworks.nvq.Document;

/**
 * Keeps an NVQ document of the current project for the editor's previews of NVQ queries: the condition highlight, the tag timeline and the
 * overlap tester. The previews ask the NVQ library about this document, so what they show is what a game reading the exported file would
 * get.
 *
 * <p>
 * 	The document is built with {@link NVQBuilder}, as exports build theirs, on the render thread so it never reads layers while an event
 * 	is changing them. It is rebuilt only while a preview asks for it and something it depends on has changed: an event was done, undone or
 * 	redone, a definition changed, or the current animation's frames or durations changed. Building costs about as much as saving the
 * 	project's nonvisual data, once per change, never per frame.
 * </p>
 */
public final class NVQPreview {

	/**
	 * One build of the document, replaced whole so a reader never sees parts of two builds.
	 *
	 * @param project the project it was built from
	 * @param document the document, or {@code null} if the project's data couldn't be built
	 * @param problem why the document couldn't be built, or {@code null}
	 * @param frames each artboard that became a frame, by its frame index
	 * @param animations each animation, by its animation index
	 */
	public record Snapshot(
		CSSSProject project ,
		Document document ,
		String problem ,
		IdentityHashMap<Artboard , Integer> frames ,
		IdentityHashMap<Animation , Integer> animations
	) {

		/**
		 * Returns the frame index of an artboard, which for a shallow copy is its source's, or -1 if the artboard is newer than this build.
		 *
		 * @param artboard an artboard of the project
		 * @return Its frame index, or -1.
		 */
		public int frameOf(Artboard artboard) {

			if(project.isCopy(artboard)) artboard = project.getSource(artboard);
			Integer frame = frames.get(artboard);
			return frame == null ? -1 : frame;

		}

		/**
		 * Returns the animation index of an animation, or -1 if it is newer than this build.
		 *
		 * @param animation an animation of the project
		 * @return Its animation index, or -1.
		 */
		public int animationOf(Animation animation) {

			Integer index = animations.get(animation);
			return index == null ? -1 : index;

		}

	}

	private final Editor editor;
	private final Runnable build = this::build;
	private volatile Snapshot snapshot;

	//what the last build was requested for, read and written by the UI thread only
	private CSSSProject requestedProject;
	private long requestedKey;
	private Artboard missingRequested;

	NVQPreview(Editor editor) {

		this.editor = editor;

	}

	/**
	 * Returns the latest build of the current project's document, asking for a new one if the project changed since it was requested. The
	 * new build arrives a frame or so later; until then the previous one is returned. Call from the UI thread, each frame a preview is shown.
	 *
	 * @param artboard an artboard the caller needs in the document, or {@code null}; a build is asked for once if it is missing
	 * @return The latest build, or {@code null} if there is no project or none has been built yet.
	 */
	public Snapshot current(Artboard artboard) {

		CSSSProject project = editor.project();
		if(project == null) return null;

		long key = key(project);
		Snapshot built = snapshot;
		boolean missing = artboard != null && built != null && built.project() == project && built.document() != null && built.frameOf(artboard) == -1;
		if(project != requestedProject || key != requestedKey || missing && artboard != missingRequested) {

			requestedProject = project;
			requestedKey = key;
			missingRequested = missing ? artboard : null;
			editor.rendererPost(build);

		}

		return built != null && built.project() == project ? built : null;

	}

	/**
	 * Mixes everything a build depends on that can change without an event into one number. Runs every frame a preview is shown, so it
	 * only reads fields and indexes lists: O(frames of the current animation), without allocating.
	 */
	private long key(CSSSProject project) {

		long key = editor.editVersion() * 1_000_003L + project.nonVisualSchema().version();
		Animation animation = project.currentAnimation();
		if(animation != null) {

			key = key * 31 + System.identityHashCode(animation);
			for(int k = 0 ; k < animation.numberFrames() ; k++) {

				//frame times change from the animation panel without events
				key = key * 31 + NVQBuilder.exportMillis(animation.frameDuration(k));
				key = key * 31 + System.identityHashCode(animation.getFrame(k).board());

			}

		}

		return key;

	}

	private void build() {

		CSSSProject project = editor.project();
		if(project == null) return;

		IdentityHashMap<Artboard , Integer> frames = new IdentityHashMap<>();
		IdentityHashMap<Animation , Integer> animations = new IdentityHashMap<>();
		try {

			NVQBuilder builder = new NVQBuilder(project);
			builder.addAnimations();
			Document document = Document.load(builder.writer().write());
			List<Artboard> artboards = builder.frameArtboards();
			for(int i = 0 ; i < artboards.size() ; i++) frames.put(artboards.get(i) , i);
			int index = 0;
			for(Iterator<Animation> x = project.animations() ; x.hasNext() ; ) animations.put(x.next() , index++);
			snapshot = new Snapshot(project , document , null , frames , animations);

		} catch(RuntimeException e) {

			//the editor's checks are meant to make this impossible, so say what happened rather than show nothing
			snapshot = new Snapshot(project , null , "The nonvisual data can't be previewed: " + e.getMessage() , frames , animations);

		}

	}

}
