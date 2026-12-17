/**
 * Copyright 2025, All Rights Reserved.
 * ————————————————————————————————————
 * This file and any accompanying files
 * belong to STEEL Softworks, LLC. Do 
 * not distribute these files without 
 * permission from Chris Brown, owner 
 * of STEEL Softworks, at 
 * chris@steelsoftworks.net
 * ————————————————————————————————————
 */
package cs.csss.editor;

import static sc.core.graphics.SCRendererConstants.*;

import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memAlloc;

import java.nio.ByteBuffer;
import java.util.Objects;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.TransformPosition;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSShader;
import cs.csss.project.IndexTexture;
import cs.csss.project.Layer;
import cs.csss.project.LayerPixel;
import sc.core.SCShutDown;
import sc.core.graphics.SCOrthographicCamera;
import sc.core.graphics.SCTexture;
import sc.core.graphics.SCVAO;
import sc.core.graphics.utils.SCVertexBufferBuilder;
import sc.core.binary.SCGraphic;

/**
 * Class extending {@code CSRender} used for rendering sub regions of an artboard.
 * 
 * <p>
 * 	This class is a {@code CSRender}, which means its {@code shutDown} method will make steps toward freeing any GPU resources attached to
 * 	this object. However, the palette texture needs to last long beyond the lifetime of an instance of this, so it cannot be a member of the
 * 	textures array for this object. This is why it is not part of the textures array. In addition, the shader given is likely a the 
 * 	palette shader. This shader is supposed to upload multiple uniforms when it is used, but that doesn't happen here. It is ok however, 
 * 	because these {@code SelectionAreaRender}s are always rendered after all artboards. Therefore, the uniform values of the palette shader
 * 	are still correct when it is used to render one of these.
 * </p>
 * 
 */
public class SelectionAreaRender implements SCShutDown {

	private ArtboardPalette palette;
	private CSSSShader shader;
	
	public final TransformPosition positions;

	public final int startingLeftX , startingBottomY , width , height;
	
	private final LayerPixel[][] regionContents;
	
	private final SCOrthographicCamera camera;
	
	private SCVAO vao;
	private SCTexture texture;
	
	/**
	 * Creates a new selection area render from the given parameters.
	 * 
	 * @param shader the palette shader
	 * @param startingLeftX starting left x coordinate in world space of this bounder
	 * @param startingBottomY starting bottom y coordinate in world space of this bounder
	 * @param width width of the render
	 * @param height height of the render
	 * @param moveToX x coordinate to move to
	 * @param moveToY y coordinate to move to
	 * @param region pixels that make up this region
	 * @param palette color palette for this region
	 * @param camera camera to render this object with
	 */
	@RenderThreadOnly public SelectionAreaRender(
		CSSSShader shader ,
		int startingLeftX ,
		int startingBottomY ,
		int width, 
		int height , 
		int moveToX , 
		int moveToY , 
		LayerPixel[][] region ,
		ArtboardPalette palette ,
		SCOrthographicCamera camera
	) {
		
		this.startingLeftX = startingLeftX;
		this.startingBottomY = startingBottomY;
		this.width = width;
		this.height = height;
		this.shader = shader;
		this.camera = camera;
		this.regionContents = region;
		
		ByteBuffer contents = texels();
		
		SCVertexBufferBuilder bufferBuilder = new SCVertexBufferBuilder(POSITION_2D|UV);
		bufferBuilder.dimensions(width , height);
		
		vao = new SCVAO(bufferBuilder.attributes , STATIC_DRAW , bufferBuilder.get());
		vao.drawAsElements(6, UINT);
		
		positions = new TransformPosition(bufferBuilder.attribute(POSITION_2D)); 
				
		TexelSubRegionGraphic graphic = new TexelSubRegionGraphic(contents , width , height);
		texture = new SCTexture(graphic , IndexTexture.textureOptions);
		graphic.shutDown();
		
		this.palette = palette;
		
		positions.moveTo(moveToX , moveToY);
		
	}

	/**
	 * Returns the 2D array of pixels used to make this render.
	 * 
	 * @return 2D array of pixels used to make this render.
	 */
	public LayerPixel[][] regionContents() {
		
		return regionContents;
		
	}
	
	@RenderThreadOnly public void draw() {
		
		vao.activate();
		texture.activate();

		//drawn the way the artboard draws it. A nonvisual layer's palette holds its values, which aren't colors, so its display palette is
		//drawn instead; the background cells of that are always transparent, and showing the checkered background would make them opaque
		ArtboardPalette displayed = palette.displayed();
		boolean checkered = !palette.hasDisplayPalette();

		if(checkered) displayed.hideCheckeredBackground();
		shader.updatePassVariables(camera.projection() , camera.viewTranslation() , positions.translation);

		shader.updateTextures(displayed , texture);
		shader.activate();

		vao.draw();

		if(checkered) displayed.showCheckeredBackground();

	}
	
	/**
	 * Returns the {@link cs.csss.annotation.FreeAfterUse @FreeAfterUse} texel buffer that was passed to the constructor of this instance.
	 * 
	 * @return {@code @FreeAfterUse} texel buffer of this render.
	 */
	public ByteBuffer texels() {
				
		ByteBuffer regionTexelBuffer = memAlloc(width * height * IndexTexture.pixelSizeBytes);
		Layer.toByteBuffer(regionContents, regionTexelBuffer);		
		return regionTexelBuffer;
		
	}

	/**
	 * Gets this render's texture.
	 * 
	 * @return Texture of this render.
	 */
	public SCTexture texture() {
		
		return texture;
		
	}
	
	@RenderThreadOnly @Override public void shutDown() {
		
		if(isFreed()) return;

		texture.shutDown();
		vao.shutDown();
		
	}
	
	/**
	 * @throws UnsupportedOperationException use 
	 * {@link SelectionAreaRender#SelectionAreaRender(CSSSShader, int, int, int, int, int, int, LayerPixel[][], ArtboardPalette, 
	 * CSOrthographicCamera) SelectionAreaRender(CSSSShader, int, int, int, int, int, int, LayerPixel[][], ArtboardPalette, 
	 * CSOrthographicCamera)} instead.
	 */
	public SelectionAreaRender() {
		
		throw new UnsupportedOperationException("Wrong constructor for this object");		
		
	}

	/**
	 * @throws UnsupportedOperationException use 
	 * {@link SelectionAreaRender#SelectionAreaRender(CSSSShader, int, int, int, int, int, int, LayerPixel[][], ArtboardPalette, 
	 * CSOrthographicCamera) SelectionAreaRender(CSSSShader, int, int, int, int, int, int, LayerPixel[][], ArtboardPalette, 
	 * CSOrthographicCamera)} instead.
	 */
	public SelectionAreaRender(SCVAO vao) {
		
		throw new UnsupportedOperationException("Wrong constructor for this object");		
		
	}

	@Override public boolean isFreed() {

		return texture.isFreed();
		
	}
	
	private static class TexelSubRegionGraphic extends SCGraphic {

		private ByteBuffer contents;
		
		private final int
			width ,
			height ,
			channels;
		
		public TexelSubRegionGraphic(ByteBuffer source , int width , int height) {
			
			Objects.requireNonNull(source);
			this.contents = source;
			this.width = width;
			this.height = height;
			channels = 2;
			
		}
		
		@Override public void shutDown() {

			if(isFreed()) return;
			
			memFree(contents);
			contents = null;
			
		}

		@Override public boolean isFreed() {

			return contents == null;
			
		}

		@Override public int width() {

			return width;

		}

		@Override public int height() {

			return height;
			
		}

		@Override public int channels() {

			return channels;
			
		}

		@Override public ByteBuffer data() {

			return contents;
			
		}

		@Override public int bytesPerPixel() {
			
			return channels;
			
		}

		@Override public int bytesPerChannel() {
			
			return 1;
			
		}
		
	}

}
