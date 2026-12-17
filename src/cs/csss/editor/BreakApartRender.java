package cs.csss.editor;

import java.util.List;

import cs.csss.annotation.RenderThreadOnly;
import cs.csss.editor.BreakApartLayout.Preview;
import cs.csss.editor.BreakApartLayout.Selector;
import cs.csss.project.Artboard;
import sc.core.graphics.nanovg.SCNanoVGFrame;

/**
 * Draws the selectors of the break apart menu over the artboard being broken apart. Selectors that will become artboards are the color
 * of their {@link #groupColor(int) group}, empty ones that will be skipped are gray, and ones that run off the source are red.
 */
public class BreakApartRender {

	//RGBA
	private static final int
		VALID_FILL_ALPHA = 0x28 ,
		EMPTY_OUTLINE = 0x9a9a9aff ,
		EMPTY_FILL = 0x9a9a9a18 ,
		INVALID_OUTLINE = 0xff3030ff ,
		INVALID_FILL = 0xff303040;

	//colors of groups, in order, repeating after the last; none are close to the gray and red of empty and invalid selectors
	private static final int[] GROUP_COLORS = {
		0x00e5ffff , //cyan
		0xffd60aff , //yellow
		0xff4fd8ff , //magenta
		0x3cff6eff , //green
		0xff9f1aff , //orange
		0x4d7cffff , //blue
		0xb36bffff , //purple
	};

	//on screen thickness of outlines, in screen pixels
	private static final float OUTLINE_THICKNESS = 1.5f;

	//on screen thickness of the outline of the cell under the break apart brush
	private static final float HOVER_THICKNESS = 2.5f;

	private volatile Preview preview;

	/**
	 * The cell under the break apart brush, in world coordinates, and its group's color.
	 */
	private record Hover(float left , float bottom , float right , float top , int color) {}

	private volatile Hover hover;

	/**
	 * Outlines a cell under the break apart brush, until {@link #clearHover()}.
	 *
	 * @param left left world coordinate of the cell
	 * @param bottom bottom world coordinate of the cell
	 * @param right right world coordinate of the cell
	 * @param top top world coordinate of the cell
	 * @param color RGBA color of the outline
	 */
	public void hover(float left , float bottom , float right , float top , int color) {

		hover = new Hover(left , bottom , right , top , color);

	}

	/**
	 * Stops outlining a cell under the break apart brush.
	 */
	public void clearHover() {

		hover = null;

	}

	/**
	 * Returns the color selectors of the group at {@code group} are outlined in.
	 *
	 * @param group index of a group
	 * @return Opaque RGBA color of the group.
	 */
	public static int groupColor(int group) {

		return GROUP_COLORS[group % GROUP_COLORS.length];

	}

	//which selectors of lastChecked are empty; recomputed only when the preview changes since checking reads every pixel
	private volatile Preview lastChecked;
	private volatile boolean[] empty = new boolean[0];

	/**
	 * Sets what to draw, or {@code null} to draw nothing.
	 *
	 * @param preview the current preview of the break apart menu, or {@code null}
	 */
	public void preview(Preview preview) {

		this.preview = preview;

	}

	/**
	 * Returns how many selectors of the current preview are empty, or 0 if they have not been checked yet. Empty selectors are only
	 * checked while the preview skips them.
	 *
	 * @param preview a preview
	 * @return Number of empty selectors of {@code preview}, if it is the one last drawn.
	 */
	public int numberEmpty(Preview preview) {

		//copied first since the render thread may replace these while this reads
		Preview checked = lastChecked;
		boolean[] empty = this.empty;
		if(checked != preview || empty.length != preview.selectors().size()) return 0;

		int count = 0;
		for(boolean x : empty) if(x) count++;
		return count;

	}

	/**
	 * Draws the current preview, if any.
	 *
	 * @param frame a NanoVG frame using world coordinates
	 */
	@RenderThreadOnly public void render(SCNanoVGFrame frame) {

		Preview preview = this.preview;
		if(preview == null || preview.source().isFreed()) return;

		Artboard source = preview.source();
		List<Selector> selectors = preview.selectors();

		boolean[] empty = this.empty;
		if(preview != lastChecked) {

			empty = new boolean[selectors.size()];
			if(preview.skipEmpty()) for(int i = 0 ; i < empty.length ; i++) {

				Selector x = selectors.get(i);
				empty[i] = x.valid() && source.regionIsEmpty(x.x() , x.bottomY(source.height()) , x.width() , x.height());

			}

			//empty is set first so a reader that sees the new preview also sees its flags
			this.empty = empty;
			lastChecked = preview;

		}

		//stroke widths are given to NanoVG in screen pixels as is, so the thickness needs no zoom conversion
		float thickness = OUTLINE_THICKNESS;

		for(int i = 0 ; i < selectors.size() ; i++) {

			Selector x = selectors.get(i);

			int outline , fill;
			if(!x.valid()) {

				outline = INVALID_OUTLINE;
				fill = INVALID_FILL;

			} else if(empty[i]) {

				outline = EMPTY_OUTLINE;
				fill = EMPTY_FILL;

			} else {

				outline = groupColor(x.group());
				fill = (outline & 0xffffff00) | VALID_FILL_ALPHA;

			}

			float leftX = source.leftX() + x.x();
			float bottomY = source.topY() - x.topY() - x.height();

			float rightX = leftX + x.width();
			float topY = bottomY + x.height();

			frame.newPath()
				.fillColor(fill)
				.strokeColor(outline)
				.strokeWidth(thickness)
				.moveTo(leftX , bottomY)
				.lineTo(rightX , bottomY)
				.lineTo(rightX , topY)
				.lineTo(leftX , topY)
				.lineTo(leftX , bottomY)
				.fill()
				.stroke()
				.closePath();

		}

		//drawn last so it shows over the selectors
		Hover hover = this.hover;
		if(hover != null) frame.newPath()
			.strokeColor(hover.color())
			.strokeWidth(HOVER_THICKNESS)
			.moveTo(hover.left() , hover.bottom())
			.lineTo(hover.right() , hover.bottom())
			.lineTo(hover.right() , hover.top())
			.lineTo(hover.left() , hover.top())
			.lineTo(hover.left() , hover.bottom())
			.stroke()
			.closePath();

	}

}
