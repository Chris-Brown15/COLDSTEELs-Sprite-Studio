package cs.csss.editor;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.engine.LookupPixel;
import cs.csss.project.CSSSShader;
import cs.csss.project.LayerPixel;
import sc.core.SCShutDown;
import sc.core.graphics.SCOrthographicCamera;

/**
 * Several {@link SelectionAreaRender}s of the same size drawn on top of one another, which shows contents that come from more than one
 * layer. They are drawn in the order they were given, so later ones are over earlier ones, and the GPU blends them with the alpha of
 * their pixels the way the layers themselves are blended.
 */
public class SelectionAreaRenders implements SCShutDown {

	private final SelectionAreaRender[] renders;
	private boolean freed;

	/**
	 * Creates a render for each grid.
	 *
	 * @param shader the palette shader
	 * @param camera camera to render with
	 * @param quads contents of each render from the lowest to the highest, all the same size; may be empty, in which case nothing is drawn
	 */
	@RenderThreadOnly public SelectionAreaRenders(CSSSShader shader , SCOrthographicCamera camera , RegionPreview.Quad[] quads) {

		renders = new SelectionAreaRender[quads.length];
		for(int i = 0 ; i < quads.length ; i++) {

			LookupPixel[][] grid = quads[i].grid();
			int height = grid.length , width = grid[0].length;

			LayerPixel[][] pixels = new LayerPixel[height][width];
			for(int row = 0 ; row < height ; row++) for(int col = 0 ; col < width ; col++) {

				LookupPixel pixel = grid[row][col];
				if(pixel != null) pixels[row][col] = new LayerPixel(col , row , pixel);

			}

			renders[i] = new SelectionAreaRender(shader , 0 , 0 , width , height , 0 , 0 , pixels , quads[i].palette() , camera);

		}

	}

	/**
	 * Wraps a single render.
	 *
	 * @param render the render to draw
	 */
	public SelectionAreaRenders(SelectionAreaRender render) {

		renders = new SelectionAreaRender[] {render};

	}

	/**
	 * Draws every render, the first at the bottom.
	 */
	@RenderThreadOnly public void draw() {

		for(SelectionAreaRender render : renders) render.draw();

	}

	/**
	 * Puts the bottom left corner of every render at a world position. Placing by the corner rather than the middle keeps renders of odd
	 * sizes on the boundaries of pixels.
	 *
	 * @param worldLeftX world x of the left edge
	 * @param worldBottomY world y of the bottom edge
	 */
	public void moveCornerTo(float worldLeftX , float worldBottomY) {

		for(SelectionAreaRender render : renders) {

			render.positions.translate(worldLeftX - render.positions.leftX() , worldBottomY - render.positions.bottomY());

		}

	}

	/**
	 * Returns the number of renders.
	 *
	 * @return Number of renders.
	 */
	public int count() {

		return renders.length;

	}

	/**
	 * Returns one of the renders.
	 *
	 * @param index index from the lowest
	 * @return The render at {@code index}.
	 */
	public SelectionAreaRender render(int index) {

		return renders[index];

	}

	@RenderThreadOnly @Override public void shutDown() {

		if(freed) return;

		for(SelectionAreaRender render : renders) render.shutDown();
		freed = true;

	}

	@Override public boolean isFreed() {

		return freed;

	}

}
