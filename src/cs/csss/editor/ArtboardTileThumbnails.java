package cs.csss.editor;

import static org.lwjgl.opengl.GL11C.GL_ONE;
import static org.lwjgl.opengl.GL11C.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.opengl.GL14C.GL_BLEND_DST_ALPHA;
import static org.lwjgl.opengl.GL14C.GL_BLEND_DST_RGB;
import static org.lwjgl.opengl.GL14C.GL_BLEND_SRC_ALPHA;
import static org.lwjgl.opengl.GL14C.GL_BLEND_SRC_RGB;
import static org.lwjgl.opengl.GL14C.glBlendFuncSeparate;

import java.util.ArrayList;

import org.joml.Matrix4f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.ui.FramePreviewTarget;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.PaletteSet;
import cs.csss.project.TileSet;
import sc.core.SCShutDown;

/**
 * Thumbnails of the tiles of the current tile set, drawn without the checkered background. They are drawn again when the panel opens, the tile
 * set or its tiles change, the shown palette changes or any edit is made. The targets are reused, so their texture IDs stay valid for the layout,
 * which reads the published arrays.
 */
final class ArtboardTileThumbnails implements SCShutDown {

	private static final int SIZE = 64;

	private ArrayList<FramePreviewTarget> targets = new ArrayList<>();
	private final Matrix4f projection = new Matrix4f();

	//published together: textures is written last and read first
	private volatile Artboard[] boards = new Artboard[0];
	private volatile int[] textures = new int[0];

	private TileSet drawnSet = null;
	private long drawnVersion = -1;
	private PaletteSet.Entry drawnPalette = null;
	private volatile boolean stale = true;
	private boolean freed = false;

	/**
	 * Makes the next {@link #render} draw again.
	 */
	void markStale() {

		stale = true;

	}

	/**
	 * Returns the texture showing an artboard.
	 *
	 * @param board a tile's artboard
	 * @return OpenGL ID of a texture, or 0 if it has none yet.
	 */
	int texture(Artboard board) {

		int[] textures = this.textures;
		Artboard[] boards = this.boards;
		for(int i = 0 , number = Math.min(textures.length , boards.length) ; i < number ; i++) if(boards[i] == board) return textures[i];
		return 0;

	}

	/**
	 * Draws the thumbnails of {@code set} if they are out of date.
	 *
	 * @param project the current project
	 * @param set the current tile set, or {@code null}
	 * @param version the editor's current edit count
	 * @return Whether anything was drawn, which leaves the artboard shader bound with the thumbnails' matrices.
	 */
	@RenderThreadOnly boolean render(CSSSProject project , TileSet set , long version) {

		if(freed) return false;

		int number = set == null ? 0 : set.numberTiles();
		PaletteSet.Entry shown = project.paletteSet().shown();

		boolean same = !stale && set == drawnSet && version == drawnVersion && shown == drawnPalette && number == boards.length;
		for(int i = 0 ; same && i < number ; i++) same = set.tile(i).board() == boards[i];
		if(same) return false;

		int[] newTextures = new int[number];
		Artboard[] newBoards = new Artboard[number];

		ArtboardPalette palette = project.visualPalette().displayed();
		palette.hideCheckeredBackground();

		/*
		 * These draw after NanoVG, whose blending is for premultiplied colors. With that, the hidden checker's alpha of 0 doesn't stop its color
		 * adding to the background, which is why the art needs ordinary blending here. Alpha is kept at 1 so the thumbnail covers the panel.
		 */
		int sourceRGB = glGetInteger(GL_BLEND_SRC_RGB) , destinationRGB = glGetInteger(GL_BLEND_DST_RGB);
		int sourceAlpha = glGetInteger(GL_BLEND_SRC_ALPHA) , destinationAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
		glBlendFuncSeparate(GL_SRC_ALPHA , GL_ONE_MINUS_SRC_ALPHA , GL_ONE , GL_ONE_MINUS_SRC_ALPHA);

		for(int i = 0 ; i < number ; i++) {

			if(i == targets.size()) targets.add(new FramePreviewTarget());
			FramePreviewTarget target = targets.get(i);

			newBoards[i] = set.tile(i).board();
			FramePreviewTarget.fitProjection(newBoards[i] , SIZE , SIZE , 1f , 0 , 0 , projection);
			target.begin(SIZE , SIZE);
			newBoards[i].renderTo(projection);
			target.end();
			newTextures[i] = target.texture();

		}

		glBlendFuncSeparate(sourceRGB , destinationRGB , sourceAlpha , destinationAlpha);
		palette.showCheckeredBackground();

		drawnSet = set;
		drawnVersion = version;
		drawnPalette = shown;
		stale = false;
		boards = newBoards;
		textures = newTextures;
		return number > 0;

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(freed) return;

		freed = true;
		textures = new int[0];
		boards = new Artboard[0];
		targets.forEach(FramePreviewTarget::shutDown);
		targets.clear();
		targets = null;
		drawnSet = null;
		drawnPalette = null;

	}

	@Override public boolean isFreed() {

		return freed;

	}

}
