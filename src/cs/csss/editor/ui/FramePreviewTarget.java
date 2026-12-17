package cs.csss.editor.ui;

import static org.lwjgl.opengl.GL11C.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11C.GL_COLOR_CLEAR_VALUE;
import static org.lwjgl.opengl.GL11C.GL_CULL_FACE;
import static org.lwjgl.opengl.GL11C.GL_LINEAR;
import static org.lwjgl.opengl.GL11C.GL_RGBA;
import static org.lwjgl.opengl.GL11C.GL_RGBA8;
import static org.lwjgl.opengl.GL11C.GL_SCISSOR_TEST;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11C.GL_VIEWPORT;
import static org.lwjgl.opengl.GL11C.glBindTexture;
import static org.lwjgl.opengl.GL11C.glClear;
import static org.lwjgl.opengl.GL11C.glClearColor;
import static org.lwjgl.opengl.GL11C.glDeleteTextures;
import static org.lwjgl.opengl.GL11C.glDisable;
import static org.lwjgl.opengl.GL11C.glEnable;
import static org.lwjgl.opengl.GL11C.glGenTextures;
import static org.lwjgl.opengl.GL11C.glGetFloatv;
import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.opengl.GL11C.glGetIntegerv;
import static org.lwjgl.opengl.GL11C.glIsEnabled;
import static org.lwjgl.opengl.GL11C.glTexImage2D;
import static org.lwjgl.opengl.GL11C.glTexParameteri;
import static org.lwjgl.opengl.GL11C.glViewport;
import static org.lwjgl.opengl.GL30C.GL_COLOR_ATTACHMENT0;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30C.glBindFramebuffer;
import static org.lwjgl.opengl.GL30C.glDeleteFramebuffers;
import static org.lwjgl.opengl.GL30C.glFramebufferTexture2D;
import static org.lwjgl.opengl.GL30C.glGenFramebuffers;

import java.nio.ByteBuffer;

import org.joml.Matrix4f;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import sc.core.SCShutDown;

/**
 * An offscreen color texture the animation panel renders the current frame into. Nuklear then draws the texture as an image inside the
 * panel, so the preview is layered like any other UI element and popups draw over it. The frame can't be drawn by Nuklear directly
 * because artboards need their index texture and palette bound together with the artboard shader.
 *
 * <p>
 * 	The texture's ID never changes once created; resizing reallocates its storage in place. The UI layout, which may run on another
 * 	thread, records the ID for Nuklear to draw later in the frame, so an ID that changed between layout and render would point at a
 * 	deleted texture.
 * </p>
 */
public class FramePreviewTarget implements SCShutDown {

	private int framebuffer = 0 , width = 0 , height = 0;

	private volatile int texture = 0;

	private final int[] previousViewport = new int[4];
	//reused so drawing allocates nothing
	private final float[] clear = new float[4];
	private int previousFramebuffer;
	private boolean scissorWasEnabled , cullingWasEnabled;
	private boolean freed = false;

	/**
	 * Returns the ID of the texture, or 0 if it hasn't been created yet.
	 *
	 * @return OpenGL ID of the target texture, or 0.
	 */
	public int texture() {

		return texture;

	}

	/**
	 * Makes this target the one being drawn to, sized {@code width} by {@code height}, and clears it to the window's clear color. Call
	 * {@link #end()} afterward.
	 *
	 * @param width width in pixels, positive
	 * @param height height in pixels, positive
	 */
	@RenderThreadOnly public void begin(int width , int height) {

		if(framebuffer == 0) {

			texture = glGenTextures();
			framebuffer = glGenFramebuffers();

		}

		if(width != this.width || height != this.height) {

			glBindTexture(GL_TEXTURE_2D , texture);
			glTexImage2D(GL_TEXTURE_2D , 0 , GL_RGBA8 , width , height , 0 , GL_RGBA , GL_UNSIGNED_BYTE , (ByteBuffer) null);
			glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MIN_FILTER , GL_LINEAR);
			glTexParameteri(GL_TEXTURE_2D , GL_TEXTURE_MAG_FILTER , GL_LINEAR);
			glBindTexture(GL_TEXTURE_2D , 0);

			previousFramebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING);
			glBindFramebuffer(GL_FRAMEBUFFER , framebuffer);
			glFramebufferTexture2D(GL_FRAMEBUFFER , GL_COLOR_ATTACHMENT0 , GL_TEXTURE_2D , texture , 0);
			glBindFramebuffer(GL_FRAMEBUFFER , previousFramebuffer);

			this.width = width;
			this.height = height;

		}

		previousFramebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING);
		glGetIntegerv(GL_VIEWPORT , previousViewport);
		scissorWasEnabled = glIsEnabled(GL_SCISSOR_TEST);
		cullingWasEnabled = glIsEnabled(GL_CULL_FACE);

		glBindFramebuffer(GL_FRAMEBUFFER , framebuffer);
		glViewport(0 , 0 , width , height);
		glDisable(GL_SCISSOR_TEST);
		//the preview's projection is flipped vertically, which reverses the winding of the artboard's triangles
		glDisable(GL_CULL_FACE);

		//the same background as the canvas, so the preview looks like a small view of it
		glGetFloatv(GL_COLOR_CLEAR_VALUE , clear);
		glClearColor(clear[0] , clear[1] , clear[2] , 1f);
		glClear(GL_COLOR_BUFFER_BIT);
		glClearColor(clear[0] , clear[1] , clear[2] , clear[3]);

	}

	/**
	 * Goes back to drawing to whatever was being drawn to before {@link #begin(int, int)}.
	 */
	@RenderThreadOnly public void end() {

		glBindFramebuffer(GL_FRAMEBUFFER , previousFramebuffer);
		glViewport(previousViewport[0] , previousViewport[1] , previousViewport[2] , previousViewport[3]);
		if(scissorWasEnabled) glEnable(GL_SCISSOR_TEST);
		if(cullingWasEnabled) glEnable(GL_CULL_FACE);

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(freed) return;

		freed = true;
		if(framebuffer == 0) return;

		glDeleteFramebuffers(framebuffer);
		glDeleteTextures(texture);
		framebuffer = 0;
		texture = 0;

	}

	@Override public boolean isFreed() {

		return freed;

	}

	/**
	 * Sets {@code destination} to a projection that fits {@code board} in a {@code width} by {@code height} pixel target with a margin, then
	 * zooms and translates it. The projection is flipped vertically to suit how Nuklear draws images.
	 *
	 * @param board artboard to fit
	 * @param width width of the target in pixels
	 * @param height height of the target in pixels
	 * @param zoom 1 to fit {@code board}; larger zooms out
	 * @param xTranslation x translation in world units
	 * @param yTranslation y translation in world units
	 * @param destination matrix to set
	 */
	public static void fitProjection(
		Artboard board ,
		int width ,
		int height ,
		float zoom ,
		float xTranslation ,
		float yTranslation ,
		Matrix4f destination
	) {

		//pixels per world unit at which the frame fits in the target with a margin, then zoomed
		float scale = Math.min((float) width / board.width() , (float) height / board.height()) * 0.9f / zoom;
		float halfWidth = width / 2f / scale , halfHeight = height / 2f / scale;
		float centerX = board.midX() - xTranslation , centerY = board.midY() - yTranslation;

		//top and bottom are swapped because Nuklear draws images with their first row at the top, while OpenGL renders the bottom row first
		destination.setOrtho(
			centerX - halfWidth ,
			centerX + halfWidth ,
			centerY + halfHeight ,
			centerY - halfHeight ,
			-10 ,
			10
		);

	}

}
