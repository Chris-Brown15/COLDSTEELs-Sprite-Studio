package cs.csss.editor.ui;

import static org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL11C.GL_NEAREST;
import static org.lwjgl.opengl.GL11C.GL_RGBA;
import static org.lwjgl.opengl.GL11C.GL_RGBA8;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11C.glBindTexture;
import static org.lwjgl.opengl.GL11C.glGenTextures;
import static org.lwjgl.opengl.GL11C.glTexImage2D;
import static org.lwjgl.opengl.GL11C.glTexParameteri;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReferenceArray;

import javax.imageio.ImageIO;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.Editor;

/**
 * The brush icons of each {@link IconTheme}, loaded from {@code assets/icons/<set>/<icon>.png} the first time a set is asked for. Loading
 * needs OpenGL, so it is posted to the render thread and a set is available a frame or so after it is first asked for. Sets stay loaded,
 * so switching back to a theme is instant; a set is 14 textures of 32 x 32 pixels.
 */
public class BrushIcons {

	/**
	 * Width and height in pixels the icons are drawn at, which is their size on disk.
	 */
	public static final int SIZE = 32;

	private static final String ROOT = "assets/icons/";

	/**
	 * The brush icons, named by their file in each set.
	 */
	public enum Icon {

		SELECT_ARTBOARD("select_artboard") ,
		PENCIL("pencil") ,
		ERASER("eraser") ,
		EYE_DROPPER("eye_dropper") ,
		FLOOD_FILL("flood_fill") ,
		REPLACE_ALL("replace_all") ,
		SELECT_AREA("select_area") ,
		ADD_FRAME("add_frame") ,
		PLACE_TILE("place_tile") ,
		SHAPES("shapes") ,
		LINES("lines") ,
		SUBREGION("subregion") ,
		SCRIPT("script");

		private final String file;

		Icon(String file) {

			this.file = file;

		}

	}

	private static final Icon[] ICONS = Icon.values();

	private final Editor editor;

	//texture IDs of each loaded set by IconTheme ordinal, indexed by Icon ordinal; 0 where an icon's file is missing
	private final AtomicReferenceArray<int[]> loaded = new AtomicReferenceArray<>(IconTheme.values().length);
	//main thread only: sets whose loading was posted
	private final boolean[] requested = new boolean[IconTheme.values().length];

	/**
	 * Creates the brush icons.
	 *
	 * @param editor the editor, used to post loading to the render thread
	 */
	public BrushIcons(Editor editor) {

		this.editor = editor;

	}

	/**
	 * Returns the textures of {@code set}, indexed by {@link Icon#ordinal()}, or {@code null} if they aren't loaded yet, in which case
	 * loading is started. An icon whose file is missing has texture 0.
	 *
	 * @param set an icon set
	 * @return Texture IDs, or {@code null}.
	 */
	public int[] textures(IconTheme set) {

		int index = set.ordinal();
		int[] textures = loaded.get(index);
		if(textures == null && !requested[index]) {

			requested[index] = true;
			editor.rendererPost(() -> loaded.set(index , load(set)));

		}

		return textures;

	}

	@RenderThreadOnly private static int[] load(IconTheme set) {

		int[] textures = new int[ICONS.length];
		for(Icon icon : ICONS) {

			String path = ROOT + set.folder + "/" + icon.file + ".png";
			//a set missing an icon uses the default set's
			if(!new File(path).exists()) path = ROOT + IconTheme.DEFAULT.folder + "/" + icon.file + ".png";
			textures[icon.ordinal()] = loadTexture(path);

		}

		return textures;

	}

	/**
	 * Loads the PNG at {@code path} into a texture, or returns 0 if it can't be read. ImageIO decodes it rather than stb, whose flip on
	 * load setting is global and is changed elsewhere, which could load the icon upside down.
	 */
	@RenderThreadOnly private static int loadTexture(String path) {

		if(!new File(path).exists()) return 0;

		BufferedImage image;
		try {

			image = ImageIO.read(new File(path));

		} catch(IOException e) {

			e.printStackTrace();
			return 0;

		}

		if(image == null) return 0;

		int width = image.getWidth() , height = image.getHeight();
		ByteBuffer pixels = memAlloc(width * height * 4);
		//rows top to bottom, which is how Nuklear draws image textures
		for(int y = 0 ; y < height ; y++) for(int x = 0 ; x < width ; x++) {

			int argb = image.getRGB(x , y);
			pixels.put((byte)(argb >>> 16)).put((byte)(argb >>> 8)).put((byte)argb).put((byte)(argb >>> 24));

		}

		pixels.flip();

		int texture = glGenTextures();
		glBindTexture(GL_TEXTURE_2D , texture);
		glTexImage2D(GL_TEXTURE_2D , 0 , GL_RGBA8 , width , height , 0 , GL_RGBA , GL_UNSIGNED_BYTE , pixels);
		//pixel art, drawn at its own size
		glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MIN_FILTER , GL_NEAREST);
		glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MAG_FILTER , GL_NEAREST);
		glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_WRAP_S , GL_CLAMP_TO_EDGE);
		glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_WRAP_T , GL_CLAMP_TO_EDGE);
		glBindTexture(GL_TEXTURE_2D , 0);

		memFree(pixels);
		return texture;

	}

}
