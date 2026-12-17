package cs.csss.project.io;

import static cs.csss.utils.NumberUtils.nearestGreaterOrEqualPowerOfTwo;
import static org.lwjgl.opengl.GL11.GL_COLOR_CLEAR_VALUE;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11C.glClearColor;
import static org.lwjgl.opengl.GL11C.glGetFloatv;
import static org.lwjgl.opengl.GL11C.glViewport;
import static org.lwjgl.system.MemoryUtil.memFree;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.CSSSRenderer;
import cs.csss.engine.Engine;
import cs.csss.engine.Logging;
import cs.csss.project.Artboard;
import cs.csss.project.ArtboardPalette;
import cs.csss.project.CSSSProject;
import cs.csss.project.CSSSShader;
import cs.csss.project.PaletteSet;
import cs.csss.project.TextNote;
import cs.csss.project.nvq.NVQBuilder;
import cs.csss.utils.ByteBufferUtils;
import net.steelsoftworks.nvq.DocumentWriter;
import sc.core.graphics.SCFramebuffer;
import sc.core.graphics.SCOrthographicCamera;
import sc.core.graphics.SCRenderBuffer;
import sc.core.graphics.nanovg.SCNanoVG;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Class responsible for exporting projects as images.
 * 
 * <p>
 * 	This class handles everything needed to produce an image from a project. There are a few discrete steps for exporting:
 * 	<ol>
 * 		<li>
 * 			Begin exporting by opening an export widget
 * 		</li>
 * 		<li>
 * 			Arrange animations and loose artboards however the user wants
 * 		</li>
 * 		<li>
 * 			Render the current entire project to a render buffer using an alternate framebuffer
 * 		</li>
 * 		<li>
 * 			Download the render buffer to CPU
 * 		</li>
 * 		<li>
 * 			Send the downloaded frame to an exporter
 * 		</li>
 * 	</ol> 
 * 	This approach uses a framebuffer and render buffer to 'screenshot' the project, AKA rendering the project to a render buffer, then 
 * 	downloading the resulting image from VRAM and exporting it as is. This approach has some advantages and disadvantages.
 * 	<br>
 * 	<b>Advantages:</b>
 * 	<ul>
 * 		<li>
 * 			It is simple. The entire process of exporting is very simple to conceptualize and implement.
 * 		</li>
 * 		<li>
 * 			It gives the user complete control of how their image will look. Users can arrange artboards and animations however they like.
 * 		</li>
 * 		<li>
 * 			It is arguably faster than alternatives. The main overhead of this appraoch (outside of actually writing the image, which is 
 * 			currently handled by the stbi library), is downloading the image, but this is a single download, rather than the alternative
 * 			which is to download each artboard separately.
 * 		</li>
 * 	</ul>
 * 	<b>Disadvantages:</b>
 * 	<ul>
 * 		<li>
 * 			The main disadvantage of this appraoch is the fact that a render buffer must be allocated on VRAM. For large projects, this 
 * 			additional usage of VRAM could exceed the amount the user has remaining. One mitigation of this is to unload artboards from VRAM
 * 			during export until it is time to render them to the render buffer, at which point they could be loaded again, but this could
 * 			dramatically increase export times.
 * 		</li>
 * 		<li>
 * 			An additional disadvantage is the requirement to rerender the entire project. This is not required in alternate approaches, but
 * 			cannot be avoided in this one.
 * 		</li>
 * 	</ul>
 * </p>
 * <p>
 * 	The actual image rendering implementation of the exporter has been moved to {@link cs.csss.project.io.ImageGrabber ImageGrabber}.  
 * </p>
 * 
 * 	<b>TODO:</b>
 * <p>
 * 	Any project, no matter its number of channels, is rendered as a four byte per pixel image. Once it's downloaded, its converted into a byte 
 * 	buffer of the appropriate type for the number of channels per pixel of the project. This is clearly inferior to rendering the image as a propper
 * 	number of channels per pixel the first time.
 * </p>
 * 	
 * @author Chris Brown
 */
@RenderThreadOnly public class ProjectExporter {

	private final CSSSRenderer renderer;
	private final CSSSProject project;
	
	private final SCFramebuffer framebuffer;	
	
	private final Runnable swapBuffersCallback;
	
	private final String 
		exportFolderPath ,
		exportName;
	
	private final ArrayList<ExportCallbackAndName> exporters;
	
	private final float
		exportMidX ,
		exportMidY;
	
	private final int 
		exportWidth ,
		exportHeight ,
		visualChannels;
	
	private final boolean
		exportPalettes ,
		exportHiddenLayers ,		
		hideCheckeredBackground ,
		exportNVQ ,
		exportAnimations ,
		exportColor;
	
	private final int[] windowSize;
	
	private final ImageGrabber imager;
	
	private final SCNanoVG nanoVG;
	
	private Vector4f previousClearColor = new Vector4f();

	//text notes belong in the visual image only, not in nonvisual layer images
	private boolean renderTextNotes = false;

	//the palettes are written on the thread pool; the editor doesn't wait for them, but the command line mode does
	private volatile Future<?> paletteExport = null;

	/**
	 * Creates a project exporter which will export a project by the given parameters.
	 * 
	 * @param renderer the standard renderer of the application 
	 * @param swapBuffersCallback a callback to swap buffers after rendering
	 * @param project a project to export
	 * @param exporters a list of exporters for the project; each will be used when the project is exported
	 * @param exportFolderPath absolute file path of the folder to export to
	 * @param exportName name given to exported files
	 * @param nanoVG the NanoVG object
	 * @param windowSize size in pixels of the window
	 * @param exportPalettes if {@code true}, the palettes will be exported alongside images
	 * @param exportHiddenLayers if {@code true}, layers that are currently hidden will also be exported
	 * @param hideCheckeredBackground if {@code true}, the checkered backgrounds will be hidden where possible.
	 * @param exportNVQ if {@code true}, the nonvisual data is exported as an NVQ document whose atlas places each frame in the image
	 * @param powerOfTwoSizes if {@code true}, the width and height of the exported project will be powers of two
	 * @param exportAsColor if {@code true}, the resulting image is colors, not indices
	 * @param exportAnimations if {@code true}, the animations of the project will be exported as {@code .ctsa} files
	 * @throws ExecutionException 
	 * @throws InterruptedException 
	 */
	public ProjectExporter(
		CSSSRenderer renderer , 
		Runnable swapBuffersCallback ,
		CSSSProject project , 
		ArrayList<ExportCallbackAndName> exporters ,
		String exportFolderPath ,
		String exportName ,
		SCNanoVG nanoVG ,
		int[] windowSize ,
		boolean exportPalettes , 
		boolean exportHiddenLayers , 
		boolean hideCheckeredBackground , 
		boolean exportNVQ ,
		boolean powerOfTwoSizes ,
		boolean exportAsColor ,
		boolean exportAnimations
	) throws InterruptedException, ExecutionException {

		this.renderer = renderer;
		this.project = project;
		this.exporters = exporters;
		this.exportFolderPath = exportFolderPath;
		this.exportName = exportName;
		this.exportPalettes = exportPalettes;
		this.exportHiddenLayers = exportHiddenLayers;
		this.hideCheckeredBackground = hideCheckeredBackground;
		this.exportNVQ = exportNVQ;
		this.visualChannels = project.channelsPerPixel();
		this.exportColor = exportAsColor;
		
		this.windowSize = windowSize;
		this.swapBuffersCallback = swapBuffersCallback;
		this.exportAnimations = exportAnimations;
		this.nanoVG = nanoVG;		
		
		framebuffer = renderer.make(() -> {
	
			try(MemoryStack stack = MemoryStack.stackPush()) {

				FloatBuffer colors = stack.mallocFloat(4);				
				glGetFloatv(GL_COLOR_CLEAR_VALUE , colors);
				previousClearColor.set(colors);
				
			}
			
			SCFramebuffer newFramebuffer = new SCFramebuffer();
			newFramebuffer.initialize();
			return newFramebuffer;
			
		}).get();
			
		//the image also covers text notes outside of every artboard
		ProjectSizeAndPositions exportInfo = project.getExportBounds();

		if(powerOfTwoSizes) { 
			
			exportWidth = nearestGreaterOrEqualPowerOfTwo(exportInfo.width());
			exportHeight = nearestGreaterOrEqualPowerOfTwo(exportInfo.height());
			
		} else { 
			
			exportWidth = (int) Math.ceil(exportInfo.width());
			exportHeight = (int) Math.ceil(exportInfo.height());
		
		}
					
		exportMidX = exportInfo.midpointX();
		exportMidY = exportInfo.midpointY();
		
		SCRenderBuffer renderbuffer;
		renderbuffer = renderer.make(() -> {
			
			SCRenderBuffer newRenderbuffer = new SCRenderBuffer(exportWidth , exportHeight , GL_RGBA);
			return newRenderbuffer;
			
		}).get();
		
		imager = new ImageGrabber(framebuffer , renderbuffer , this::render , exportWidth , exportHeight);
		
	}
	
	/**
	 * Exports the project by the parameters given in the constructor.
	 */
	public void export() {
		
		prepareForExport();
		
		exportVisual();
		//before restoreFromExport, which arranges the artboards again, so the atlas has the positions the image was rendered with
		if(exportNVQ) exportNVQ();
		if(exportPalettes) exportPalettes();
		if(exportAnimations) exportAnimations();
		
		restoreFromExport();
		
	}
	
	/**
	 * Waits until the palette images are written, which {@link #export()} leaves to another thread. The editor doesn't wait for them; the
	 * command line mode does, so it knows every file is written before it reports the export done.
	 *
	 * @throws InterruptedException if the waiting thread is interrupted.
	 * @throws ExecutionException if writing a palette threw.
	 */
	public void awaitPalettes() throws InterruptedException , ExecutionException {

		Future<?> palettes = paletteExport;
		if(palettes != null) palettes.get();

	}

	private void prepareForExport() {
		
		if((hideCheckeredBackground)) renderer.post(() -> {
			
			//images are drawn with whichever visual palette is shown, so every one hides it
			for(PaletteSet.Entry x : project.paletteSet().entries()) x.palette().hideCheckeredBackground();
			
		});
		
	}
	
	private void restoreFromExport() {
		
		renderer.post(() -> {
			
			project.forEachPalette(ArtboardPalette::showCheckeredBackground);
			for(PaletteSet.Entry x : project.paletteSet().entries()) x.palette().showCheckeredBackground();
			framebuffer.shutDown();
			SCFramebuffer.deactivate();
			
			project.arrangeArtboards();

			glViewport(0 , 0 , windowSize[0] , windowSize[1]);
			glClearColor(previousClearColor.x , previousClearColor.y , previousClearColor.z , previousClearColor.w);
			
		});
				
	}

	private void exportVisual() {
		
		ByteBuffer download;
		try {
			
			download = renderer.make(() -> {

				project.forEachArtboard(artboard -> {
					
					artboard.setToCheckeredBackground();
					artboard.switchToVisualLayers();					
					artboard.showAllNonHiddenVisualLayers();
					
				});
				 
				if(exportHiddenLayers) project.forEachNonShallowCopiedArtboard(artboard -> artboard.forEachVisualLayer(layer -> {
					
					if(layer.hiding()) layer.show(artboard);
					
				}));
				
				//when exporting indices, notes are drawn as lookups like the artboards are
				if(!exportColor) for(TextNote x : project.textNotes()) x.beginExportingLookups(project.visualPalette());
				renderTextNotes = true;

				try {

					//resulting data
					return imager.renderImage();

				} finally {

					renderTextNotes = false;
					if(!exportColor) project.textNotes().forEach(TextNote::endExportingLookups);

				}
				
			}).get();
			
		} catch (InterruptedException e) {

			e.printStackTrace();
			return;
			
		} catch (ExecutionException e) {
			
			e.printStackTrace();
			return;
			
		}
		
		exportDownload(exportName , download , exportColor ? visualChannels : 2);

	}

	/**
	 * Exports a single downloaded frame. 
	 * 
	 * @param name name of the resulting file
	 * @param download data to export
	 * @param channels channels per pixel of the download
	 */
	private ExportFinishedAwait<?> exportDownload(String name , ByteBuffer download , int channels) {

		AtomicInteger finishedExporters = new AtomicInteger(0);						
		
		ByteBuffer exportBuffer = channels == 4 ? download : (download = ByteBufferUtils.reformatBufferRedAlpha(download , channels)); 
		
		//pass tasks to the thread pool
		try {

			Engine.THE_THREADS.invokeAll(Set.of(constructExportTasks(name , download , channels , finishedExporters)));
			
		} catch (InterruptedException e) {

			e.printStackTrace();
			
		}		
		
		//once all tasks have completed, free the downloaded memory
		Engine.THE_TEMPORAL.onTrue(() -> finishedExporters.get() == exporters.size() , () -> {
		
			Logging.sysDebugln("Finished exporting");
			memFree(exportBuffer);
		
		});
		
		return new ExportFinishedAwait<>(finishedExporters , exporters.size());
		
	}

	/**
	 * Exports palettes if the user selects the check box for it.
	 */
	private void exportPalettes() {

		paletteExport = Engine.THE_THREADS.submit(() -> {
			
			for(ExportCallbackAndName x : exporters) {
				
				exportPalette(project.visualPalette() , x , exportFolderPath , " Visual Palette");
				//variant palettes share the primary's cells, so each is exported to swap in for it
				List<PaletteSet.Entry> entries = project.paletteSet().entries();
				for(int i = 1 ; i < entries.size() ; i++) {

					exportPalette(entries.get(i).palette() , x , exportFolderPath , " Visual Palette " + entries.get(i).name());

				}

			}
			
		});
		
	}

	/**
	 * Exports the given palette with the given exporter.
	 * 
	 * @param palette palette to export
	 * @param exporter exporter to use
	 * @param filePath filepath to export to
	 * @param paletteName palette name
	 */
	private void exportPalette(ArtboardPalette palette , ExportCallbackAndName exporter , String filePath , String paletteName) {
		
		String totalPath = filePath + paletteName + exporter.extension();		
		exporter.callback().export(totalPath , palette.texelData(), palette.width(), palette.height() , palette.channelsPerPixel());
		
	}
	
	/**
	 * Exports all animations of the project in the same directory as all other exported files. The resulting file format, {@code .ctsa},
	 * is an uncompressed animation file format.
	 */
	private void exportAnimations() {
		
		project.forEachAnimation(animation -> {
			
			//UVs are fractions of the exported image, which can be bigger than the artboards (text notes, power of two sizes)
			CTSAFile ctsaFile = new CTSAFile(animation , imageBounds());
			try {
				
				ctsaFile.write(exportFolderPath);
				
			} catch (IOException e) {
				
				e.printStackTrace();
				
			}
			
		});
		
	}

	/**
	 * Writes the project's nonvisual data as {@code <exportName>.nvq}: every artboard that isn't a shallow copy as a frame, the animations
	 * with durations in whole milliseconds, an atlas placing each frame's art in the exported image, and the producer.
	 */
	private void exportNVQ() {

		try {

			byte[] document = nvqDocument(project , exportName , exporters , imageBounds());
			Files.write(Paths.get(exportFolderPath + exportName + ".nvq") , document);

		} catch(IOException | RuntimeException e) {

			e.printStackTrace();

		}

	}

	/**
	 * Builds the NVQ document an export writes. Frames are placed in the atlas image by their artboards' positions in the exported image,
	 * which is written with its top row first; a shallow copy's frame is placed where its source is.
	 *
	 * @param project the project being exported
	 * @param exportName name of the exported files
	 * @param exporters the image formats being exported; the atlas names the PNG if there is one, otherwise the first
	 * @param bounds the world area the exported image covers
	 * @return The document's bytes.
	 */
	public static byte[] nvqDocument(CSSSProject project , String exportName , List<ExportCallbackAndName> exporters , ProjectSizeAndPositions bounds) {

		NVQBuilder builder = new NVQBuilder(project);
		builder.addAnimations();
		DocumentWriter writer = builder.writer();

		if(!exporters.isEmpty()) {

			String extension = exporters.get(0).extension();
			for(ExportCallbackAndName x : exporters) if(x.extension().equals(ExportFileTypes.PNG.ending)) extension = x.extension();

			int width = Math.round(bounds.width()) , height = Math.round(bounds.height());
			int image = writer.addAtlasImage(exportName + extension , width , height);
			List<Artboard> frames = builder.frameArtboards();
			for(int frame = 0 ; frame < frames.size() ; frame++) {

				Artboard artboard = frames.get(frame);
				int left = Math.round(artboard.leftX() - bounds.leftmostX());
				int top = height - Math.round(artboard.topY() - bounds.lowermostY());
				boolean inside = left >= 0 && top >= 0 && left + artboard.width() <= width && top + artboard.height() <= height;
				if(inside && artboard.width() > 0 && artboard.height() > 0) writer.placeInAtlas(frame , image , left , top);

			}

		}

		writer.putMetadata("producer" , NVQBuilder.PRODUCER);
		return writer.write();

	}

	/**
	 * Returns the world area the exported image covers.
	 */
	private ProjectSizeAndPositions imageBounds() {

		float left = exportMidX - exportWidth / 2f , bottom = exportMidY - exportHeight / 2f;
		return new ProjectSizeAndPositions(
			left ,
			left + exportWidth ,
			bottom ,
			bottom + exportHeight ,
			exportWidth ,
			exportHeight ,
			exportMidX ,
			exportMidY
		);

	}

	private void render() {

		SCOrthographicCamera camera = new SCOrthographicCamera(Math.max(1 , exportWidth / 2) , Math.max(1 , exportHeight / 2));
		//the camera takes whole half sizes, which drops a pixel from odd sizes and squeezes the image, so the projection is set exactly
		camera.projection().setOrtho(-exportWidth / 2f , exportWidth / 2f , -exportHeight / 2f , exportHeight / 2f , -10 , 10);
		camera.translate(-exportMidX, -exportMidY , 0);
		CSSSShader shader = exportColor ? CSSSProject.thePaletteShader() : CSSSProject.theTextureShader();
		shader.updatePassVariables(camera.projection(), camera.viewTranslation());

		try(SCNanoVGFrame _ = nanoVG.getFrame()) {
			
			//only the art: unrasterized shapes are left out
			project.renderAllArtboardsForExport(shader);
			if(renderTextNotes) project.renderTextNotes(camera.projection() , camera.viewTranslation());
		
		}
		
		swapBuffersCallback.run();
	
	}
	
	/**
	 * Creates a list of {@code Lambda} to be passed to the thread pool.
	 * 
	 * @param exportName name of the resulting file
	 * @param download buffer downloaded from the GPU 
	 * @param channels number of channels of the download 
	 * @param finishedExporters atomic counter for completed exports 
	 * @return Array of functions to be passed to the thread pool
	 */
	private Callable<Object>[] constructExportTasks(String exportName , ByteBuffer download , int channels , AtomicInteger finishedExporters) {
		
		@SuppressWarnings("unchecked")
		Callable<Object>[] tasks = new Callable[exporters.size()];
		
		for(int i = 0 ; i < tasks.length ; i++) {
			
			int j = i;
			//set up each export task
			tasks[i] = () -> {
				
				ExportCallbackAndName iter = exporters.get(j); 
				iter.callback().export(exportFolderPath + exportName + iter.extension() , download , exportWidth , exportHeight , channels);
				finishedExporters.incrementAndGet();
				return null;
				
			};
			
		}
		
		return tasks;
		
	}
	
}
