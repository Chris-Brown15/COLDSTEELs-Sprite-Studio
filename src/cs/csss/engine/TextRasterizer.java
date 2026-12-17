package cs.csss.engine;

import static org.lwjgl.stb.STBTruetype.stbtt_GetCodepointBitmapBox;
import static org.lwjgl.stb.STBTruetype.stbtt_GetCodepointHMetrics;
import static org.lwjgl.stb.STBTruetype.stbtt_GetCodepointKernAdvance;
import static org.lwjgl.stb.STBTruetype.stbtt_GetFontVMetrics;
import static org.lwjgl.stb.STBTruetype.stbtt_InitFont;
import static org.lwjgl.stb.STBTruetype.stbtt_MakeCodepointBitmap;
import static org.lwjgl.stb.STBTruetype.stbtt_ScaleForPixelHeight;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.stb.STBTTFontinfo;

import sc.core.SCShutDown;

/**
 * Turns text into hard edged pixels with stb_truetype. Fonts are the {@code .ttf} and {@code .otf} files in {@code assets/fonts}, loaded
 * the first time they are needed and named by their file name without its extension.
 * <p>
 * 	Rasterizing happens on the CPU and touches no OpenGL state, so it may run on any thread.
 * </p>
 */
public final class TextRasterizer implements SCShutDown {

	/**
	 * The rasterizer for the fonts of {@code assets/fonts}.
	 */
	public static final TextRasterizer THE_RASTERIZER = new TextRasterizer("assets/fonts");

	private record Font(ByteBuffer data , STBTTFontinfo info) {}

	private final String folder;
	private Map<String , Font> fonts;
	private boolean freed = false;

	private TextRasterizer(String folder) {

		this.folder = folder;

	}

	private synchronized Map<String , Font> fonts() {

		if(fonts != null) return fonts;

		fonts = new LinkedHashMap<>();
		File[] files = new File(folder).listFiles((_ , name) -> {

			String lower = name.toLowerCase();
			return lower.endsWith(".ttf") || lower.endsWith(".otf");

		});

		if(files == null) return fonts;
		Arrays.sort(files);

		for(File file : files) {

			ByteBuffer data = null;

			try {

				byte[] bytes = Files.readAllBytes(file.toPath());
				//the font info points into this buffer, so it lives as long as the font does
				data = memAlloc(bytes.length).put(bytes).flip();
				STBTTFontinfo info = STBTTFontinfo.malloc();

				if(stbtt_InitFont(info , data)) {

					String name = file.getName();
					fonts.put(name.substring(0 , name.lastIndexOf('.')) , new Font(data , info));
					continue;

				}

				info.free();
				Logging.syserrln("Could not read font " + file);

			} catch (IOException e) {

				Logging.syserrln("Could not load font " + file);
				e.printStackTrace();

			}

			if(data != null) memFree(data);

		}

		return fonts;

	}

	/**
	 * Returns the names of the fonts that loaded, in file name order.
	 *
	 * @return Names of the available fonts.
	 */
	public List<String> fontNames() {

		return Collections.unmodifiableList(new ArrayList<>(fonts().keySet()));

	}

	/**
	 * Returns whether a font of the given name is available.
	 *
	 * @param name a font name
	 * @return {@code true} if a font of the given name loaded.
	 */
	public boolean hasFont(String name) {

		return fonts().containsKey(name);

	}

	/**
	 * Rasterizes text, cropped to the pixels it covers.
	 *
	 * @param settings what to rasterize
	 * @return Grid of pixels indexed {@code [row][column]} from the bottom left, {@code true} where the text is, or {@code null} if the
	 * 		   text covers no pixels.
	 * @throws IllegalArgumentException if the font of {@code settings} is not available.
	 */
	public synchronized boolean[][] rasterize(TextSettings settings) {

		if(freed) throw new IllegalStateException("The rasterizer is shut down.");

		Font font = fonts().get(settings.font());
		if(font == null) throw new IllegalArgumentException("No font named " + settings.font());

		STBTTFontinfo info = font.info();
		float scale = stbtt_ScaleForPixelHeight(info , settings.size());

		int[] ascent = new int[1] , descent = new int[1] , lineGap = new int[1];
		stbtt_GetFontVMetrics(info , ascent , descent , lineGap);
		int baselineOffset = Math.round(ascent[0] * scale);
		int lineAdvance = Math.max(1 , Math.round((ascent[0] - descent[0] + lineGap[0]) * scale) + settings.lineSpacing());

		String[] lines = settings.text().split("\n" , -1);
		List<List<Glyph>> placedLines = new ArrayList<>(lines.length);
		int[] lineWidths = new int[lines.length];

		int[] advance = new int[1] , bearing = new int[1];
		int[] x0 = new int[1] , y0 = new int[1] , x1 = new int[1] , y1 = new int[1];

		//lay out every line from x = 0, remembering each glyph's box
		for(int i = 0 ; i < lines.length ; i++) {

			List<Glyph> glyphs = new ArrayList<>();
			int[] codepoints = lines[i].replace("\r" , "").codePoints().toArray();
			float penX = 0;
			int right = 0;

			for(int j = 0 ; j < codepoints.length ; j++) {

				int codepoint = codepoints[j];
				stbtt_GetCodepointHMetrics(info , codepoint , advance , bearing);
				stbtt_GetCodepointBitmapBox(info , codepoint , scale , scale , x0 , y0 , x1 , y1);

				int left = Math.round(penX) + x0[0];
				if(x1[0] > x0[0] && y1[0] > y0[0]) glyphs.add(new Glyph(codepoint , left , y0[0] , x1[0] - x0[0] , y1[0] - y0[0]));

				penX += advance[0] * scale;
				if(j + 1 < codepoints.length) penX += stbtt_GetCodepointKernAdvance(info , codepoint , codepoints[j + 1]) * scale;
				right = Math.max(right , Math.max(Math.round(penX) , left + x1[0] - x0[0]));

			}

			placedLines.add(glyphs);
			lineWidths[i] = right;

		}

		int widest = Arrays.stream(lineWidths).max().orElse(0);

		//glyphs can reach past the pen on either side and above or below the line, so the canvas has a margin all around
		int margin = settings.size() + 2;
		int canvasWidth = widest + margin * 2;
		int canvasHeight = (lines.length - 1) * lineAdvance + settings.size() * 2 + margin * 2;
		int firstBaseline = margin + baselineOffset;

		//coverage, with row 0 at the top
		int[][] coverage = new int[canvasHeight][canvasWidth];

		for(int i = 0 ; i < placedLines.size() ; i++) {

			int shift = switch(settings.alignment()) {

				case LEFT -> 0;
				case CENTER -> (widest - lineWidths[i]) / 2;
				case RIGHT -> widest - lineWidths[i];

			};

			int baseline = firstBaseline + i * lineAdvance;

			for(Glyph glyph : placedLines.get(i)) {

				ByteBuffer bitmap = memAlloc(glyph.width * glyph.height);
				stbtt_MakeCodepointBitmap(info , bitmap , glyph.width , glyph.height , glyph.width , scale , scale , glyph.codepoint);

				for(int row = 0 ; row < glyph.height ; row++) for(int col = 0 ; col < glyph.width ; col++) {

					int canvasX = margin + shift + glyph.left + col;
					int canvasY = baseline + glyph.top + row;
					if(canvasX < 0 || canvasY < 0 || canvasX >= canvasWidth || canvasY >= canvasHeight) continue;

					int value = Byte.toUnsignedInt(bitmap.get(row * glyph.width + col));
					//overlapping glyphs keep the stronger coverage
					if(value > coverage[canvasY][canvasX]) coverage[canvasY][canvasX] = value;

				}

				memFree(bitmap);

			}

		}

		return crop(coverage , settings.cutoff());

	}

	/**
	 * Crops coverage to the pixels at or above {@code cutoff}, flipping it so row 0 is the bottom.
	 */
	private static boolean[][] crop(int[][] coverage , int cutoff) {

		int top = Integer.MAX_VALUE , bottom = -1 , left = Integer.MAX_VALUE , right = -1;
		for(int row = 0 ; row < coverage.length ; row++) for(int col = 0 ; col < coverage[row].length ; col++) {

			if(coverage[row][col] < cutoff) continue;
			top = Math.min(top , row);
			bottom = Math.max(bottom , row);
			left = Math.min(left , col);
			right = Math.max(right , col);

		}

		if(bottom == -1) return null;

		int height = bottom - top + 1;
		int width = right - left + 1;
		boolean[][] pixels = new boolean[height][width];
		for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

			pixels[row][col] = coverage[bottom - row][left + col] >= cutoff;

		}

		return pixels;

	}

	/**
	 * Colors the pixels of rasterized text.
	 *
	 * @param pixels result of {@link #rasterize(TextSettings)}
	 * @param color color for the text's pixels
	 * @return Grid of the same shape as {@code pixels}, {@code color} where the text is and {@code null} elsewhere.
	 */
	public static ColorPixel[][] colors(boolean[][] pixels , ColorPixel color) {

		ColorPixel[][] colors = new ColorPixel[pixels.length][];
		for(int row = 0 ; row < pixels.length ; row++) {

			colors[row] = new ColorPixel[pixels[row].length];
			for(int col = 0 ; col < pixels[row].length ; col++) if(pixels[row][col]) colors[row][col] = color;

		}

		return colors;

	}

	/**
	 * Counts the text pixels of rasterized text.
	 *
	 * @param pixels result of {@link #rasterize(TextSettings)}, may be {@code null}
	 * @return Number of {@code true} entries.
	 */
	public static int count(boolean[][] pixels) {

		if(pixels == null) return 0;

		int count = 0;
		for(boolean[] row : pixels) for(boolean pixel : row) if(pixel) count++;
		return count;

	}

	@Override public synchronized void shutDown() {

		if(freed) return;
		freed = true;

		if(fonts == null) return;
		for(Font font : fonts.values()) {

			font.info().free();
			memFree(font.data());

		}

	}

	@Override public synchronized boolean isFreed() {

		return freed;

	}

	//top is relative to the baseline, negative above it
	private record Glyph(int codepoint , int left , int top , int width , int height) {}

}
