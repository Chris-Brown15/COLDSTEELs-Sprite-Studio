package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.project.Artboard;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Draws the results of NVQ previews over the canvas: the texels the condition highlight found, with the anchor point when exactly one texel
 * matches, and the two masks and overlap region of the overlap tester.
 *
 * <p>
 * 	The UI thread publishes immutable results, made only when a preview's inputs or document change, and the render thread draws whatever
 * 	was published last. Drawing reads arrays and allocates nothing.
 * </p>
 */
public final class NVQOverlay {

	//RGBA
	private static final int
		HIGHLIGHT_FILL = 0xff40ff50 ,
		HIGHLIGHT_OUTLINE = 0xff40ffff ,
		ANCHOR = 0xffff40ff ,
		TESTER_A_FILL = 0x00e5ff40 ,
		TESTER_A_OUTLINE = 0x00e5ffff ,
		TESTER_B_FILL = 0xffd60a40 ,
		TESTER_B_OUTLINE = 0xffd60aff ,
		REGION = 0xff3030ff;

	//screen pixels; NanoVG takes stroke widths in screen pixels
	private static final float OUTLINE = 1.5f;

	/**
	 * Texels the condition highlight found on one artboard, as runs.
	 *
	 * @param artboard the artboard they are on
	 * @param runs {@code column , row , length} of each run, in texels from the artboard's bottom left
	 * @param runCount how many runs {@code runs} holds
	 * @param anchor whether exactly one texel matched, so its center is the anchor point
	 * @param anchorX the anchor's x in texels from the artboard's left, if there is one
	 * @param anchorY the anchor's y in texels from the artboard's bottom, if there is one
	 */
	public record Highlight(Artboard artboard , int[] runs , int runCount , boolean anchor , float anchorX , float anchorY) {}

	/**
	 * What the overlap tester shows: mask A on its artboard, mask B where the tester placed it, and their overlap region.
	 *
	 * @param a the artboard mask A comes from, drawn where its texels are
	 * @param runsA {@code column , row , length} of each run of mask A, in texels from {@code a}'s bottom left
	 * @param runCountA how many runs {@code runsA} holds
	 * @param rectsB {@code minX , minY , maxX , maxY} world rectangles of each run of mask B, as placed
	 * @param rectCountB how many rectangles {@code rectsB} holds
	 * @param region {@code minX , minY , maxX , maxY} of the overlap region in world units, or {@code null} if the masks don't overlap
	 */
	public record Tester(Artboard a , int[] runsA , int runCountA , float[] rectsB , int rectCountB , float[] region) {}

	private volatile Highlight highlight;
	private volatile boolean highlightShown;
	//set by the UI each frame the highlight's section is open, and moved to highlightShown once per frame
	private boolean highlightRequested;
	private volatile Tester tester;

	NVQOverlay() {}

	/**
	 * Shows the condition highlight's results this frame. Call every frame its section is open.
	 *
	 * @param highlight the latest results, or {@code null} to show nothing
	 */
	public void showHighlight(Highlight highlight) {

		this.highlight = highlight;
		highlightRequested = true;

	}

	/**
	 * Sets what the overlap tester shows, or {@code null} once it closes.
	 *
	 * @param tester the tester's latest results, or {@code null}
	 */
	public void tester(Tester tester) {

		this.tester = tester;

	}

	/**
	 * Ends the frame for the highlight: it stays shown only if it was asked for since the last call. Called by the editor once per frame.
	 */
	void endFrame() {

		highlightShown = highlightRequested;
		highlightRequested = false;

	}

	/**
	 * Draws whatever previews are showing.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 */
	@RenderThreadOnly void render(SCNanoVGFrame frame) {

		Highlight highlight = this.highlight;
		if(highlightShown && highlight != null && !highlight.artboard().isFreed()) {

			Artboard artboard = highlight.artboard();
			runs(frame , artboard , highlight.runs() , highlight.runCount() , HIGHLIGHT_FILL , HIGHLIGHT_OUTLINE);
			if(highlight.anchor()) {

				float x = artboard.leftX() + highlight.anchorX() , y = artboard.bottomY() + highlight.anchorY();
				frame.newPath().moveTo(x - 0.5f , y).lineTo(x + 0.5f , y).moveTo(x , y - 0.5f).lineTo(x , y + 0.5f).strokeColor(ANCHOR).strokeWidth(OUTLINE).stroke().closePath();

			}

		}

		Tester tester = this.tester;
		if(tester != null && !tester.a().isFreed()) {

			runs(frame , tester.a() , tester.runsA() , tester.runCountA() , TESTER_A_FILL , TESTER_A_OUTLINE);
			float[] b = tester.rectsB();
			for(int k = 0 ; k < tester.rectCountB() ; k++) {

				rectangle(frame , b[4 * k] , b[4 * k + 1] , b[4 * k + 2] , b[4 * k + 3] , TESTER_B_FILL , TESTER_B_OUTLINE);

			}

			float[] region = tester.region();
			if(region != null) rectangle(frame , region[0] , region[1] , region[2] , region[3] , 0 , REGION);

		}

	}

	private static void runs(SCNanoVGFrame frame , Artboard artboard , int[] runs , int count , int fill , int outline) {

		float left = artboard.leftX() , bottom = artboard.bottomY();
		for(int k = 0 ; k < count ; k++) {

			float x = left + runs[3 * k] , y = bottom + runs[3 * k + 1];
			rectangle(frame , x , y , x + runs[3 * k + 2] , y + 1 , fill , outline);

		}

	}

	private static void rectangle(SCNanoVGFrame frame , float minX , float minY , float maxX , float maxY , int fill , int outline) {

		frame.newPath()
			.fillColor(fill)
			.strokeColor(outline)
			.strokeWidth(OUTLINE)
			.moveTo(minX , minY)
			.lineTo(maxX , minY)
			.lineTo(maxX , maxY)
			.lineTo(minX , maxY)
			.lineTo(minX , minY);
		if(fill != 0) frame.fill();
		frame.stroke().closePath();

	}

}
