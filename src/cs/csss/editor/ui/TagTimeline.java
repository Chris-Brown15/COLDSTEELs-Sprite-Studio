package cs.csss.editor.ui;

import static org.lwjgl.nuklear.Nuklear.nk_draw_text;
import static org.lwjgl.nuklear.Nuklear.nk_fill_rect;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_stroke_line;
import static org.lwjgl.nuklear.Nuklear.nk_text;
import static org.lwjgl.nuklear.Nuklear.nk_widget;
import static org.lwjgl.nuklear.Nuklear.nk_widget_bounds;
import static org.lwjgl.nuklear.Nuklear.nk_window_get_canvas;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;

import java.util.Arrays;

import org.lwjgl.nuklear.NkColor;
import org.lwjgl.nuklear.NkCommandBuffer;
import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkRect;
import org.lwjgl.nuklear.NkUserFont;
import org.lwjgl.system.MemoryStack;

import cs.csss.editor.Editor;
import cs.csss.editor.NVQPreview;
import cs.csss.project.Animation;
import cs.csss.project.nvq.NonVisualValues;
import net.steelsoftworks.nvq.Document;
import net.steelsoftworks.nvq.Enumeration;
import net.steelsoftworks.nvq.Frame;
import net.steelsoftworks.nvq.PayloadKind;
import net.steelsoftworks.nvq.TagType;

/**
 * The animation panel's tag timeline: one row for each tag type the current animation's frames use, showing each tag across the time its
 * frame shows, with the begins and ends NVQ's {@code tagChanges} query reports, and the tags {@code enteredTags} reports as the preview
 * plays. Frames of 0 milliseconds never show, so their tags are drawn as thin ticks.
 *
 * <p>
 * 	Everything is drawn with Nuklear's command buffer from the preview document. Each frame costs O(entries × tags + begins and ends) and
 * 	allocates nothing once its buffers have grown to fit.
 * </p>
 */
final class TagTimeline {

	private static final int
		ROW = 16 ,
		LABEL_WIDTH = 80 ,
		ENTERED_ROW = 20 ,
		//tag types shown at most; animations using more show the first ones
		MAX_ROWS = 6 ,
		BEGIN = 0x50e050ff ,
		END = 0xff5050ff ,
		TICK = 0xc0c0c0ff ,
		PLAYHEAD = 0xffffffff ,
		ROW_BACKGROUND = 0x00000040 ,
		LABEL = 0xe0e0e0ff;

	//an empty buffer, for asking how many results there are
	private static final long[] NO_ROOM = new long[0];

	private final Editor editor;
	private final StringBuilder label = new StringBuilder(64);
	private final StringBuilder entered = new StringBuilder(128);

	//row of each tag type shown, or -1; types in row order
	private int[] rowOfType = new int[0];
	private int[] typeOfRow = new int[MAX_ROWS];
	private int rows;
	private long[] changes = new long[0];
	private long[] enteredTags = new long[64 * Document.ENTERED_TAG_STRIDE];

	//the playhead's time last frame, to ask which tags were entered since, and the animation it was in
	private long lastTime = -1;
	private Animation lastAnimation;

	//the document and animation index height worked out the rows from, which layout draws, so both use one build
	private Document document;
	private int index;

	TagTimeline(Editor editor) {

		this.editor = editor;

	}

	/**
	 * Returns the height the timeline needs for {@code animation}, 0 if its frames have no tags or there is no preview yet. Call once per
	 * frame before {@link #layout}, which draws what this worked out.
	 */
	int height(Animation animation) {

		rows = 0;
		document = null;
		NVQPreview.Snapshot snapshot = animation != null ? editor.nvqPreview().current(null) : null;
		if(snapshot == null || snapshot.document() == null || snapshot.animationOf(animation) < 0) return 0;
		document = snapshot.document();
		index = snapshot.animationOf(animation);
		net.steelsoftworks.nvq.Animation entries = document.animation(index);
		if(rowOfType.length < document.tagTypeCount()) rowOfType = new int[document.tagTypeCount()];
		Arrays.fill(rowOfType , 0 , document.tagTypeCount() , -1);
		//tag types in the order they appear, which keeps rows still while the animation plays
		for(int k = 0 ; k < entries.entryCount() ; k++) {

			Frame frame = document.frame(entries.frame(k));
			for(int t = 0 ; t < frame.tagCount() && rows < MAX_ROWS ; t++) if(rowOfType[frame.tagType(t)] < 0) {

				rowOfType[frame.tagType(t)] = rows;
				typeOfRow[rows++] = frame.tagType(t);

			}

		}

		return rows == 0 ? 0 : rows * ROW + ENTERED_ROW;

	}

	/**
	 * Lays out the timeline {@link #height} worked out, if it needs any room.
	 */
	void layout(NkContext context , MemoryStack stack , Animation animation) {

		if(rows == 0) return;
		net.steelsoftworks.nvq.Animation entries = document.animation(index);
		long total = 0;
		for(int k = 0 ; k < entries.entryCount() ; k++) total += entries.duration(k);

		nk_layout_row_dynamic(context , rows * ROW , 1);
		NkRect bounds = nk_widget_bounds(context , NkRect.malloc(stack));
		nk_widget(NkRect.malloc(stack) , context);
		NkCommandBuffer canvas = nk_window_get_canvas(context);
		NkUserFont font = context.style().font();
		NkRect rect = NkRect.malloc(stack);
		NkColor color = NkColor.malloc(stack) , background = NkColor.malloc(stack);
		float left = bounds.x() + LABEL_WIDTH , width = Math.max(1 , bounds.w() - LABEL_WIDTH);

		for(int r = 0 ; r < rows ; r++) {

			float y = bounds.y() + r * ROW;
			nk_fill_rect(canvas , rect.set(left , y + 1 , width , ROW - 2) , 0 , set(background , ROW_BACKGROUND));
			TagType type = document.tagType(typeOfRow[r]);
			nk_draw_text(canvas , rect.set(bounds.x() , y , LABEL_WIDTH - 4 , ROW) , type.name() , font , set(background , 0) , set(color , LABEL));

		}

		//each tag across the time its frame shows; frames of 0 ms are ticks where they would be
		long start = 0;
		for(int k = 0 ; k < entries.entryCount() ; k++) {

			Frame frame = document.frame(entries.frame(k));
			long duration = entries.duration(k);
			float x0 = left + width * start / Math.max(1 , total) , x1 = left + width * (start + duration) / Math.max(1 , total);
			for(int t = 0 ; t < frame.tagCount() ; t++) {

				//repeated tags of one type and payload draw once
				if(t > 0 && frame.tagType(t) == frame.tagType(t - 1) && frame.tagPayload(t) == frame.tagPayload(t - 1)) continue;
				int row = rowOfType[frame.tagType(t)];
				if(row < 0) continue;
				float y = bounds.y() + row * ROW;
				if(duration == 0) {

					nk_stroke_line(canvas , x0 , y + 1 , x0 , y + ROW - 1 , 2 , set(color , TICK));
					continue;

				}

				int payload = frame.tagPayload(t);
				nk_fill_rect(canvas , rect.set(x0 + 1 , y + 3 , Math.max(1 , x1 - x0 - 2) , ROW - 6) , 2 , set(color , NonVisualValues.hashedColor(payload) << 8 | 0xc0));
				if(x1 - x0 > 30) nk_draw_text(canvas , rect.set(x0 + 3 , y , x1 - x0 - 4 , ROW) , payloadText(label() , document , frame.tagType(t) , payload) , font , set(background , 0) , set(color , 0x000000ff));

			}

			start += duration;

		}

		//begins and ends at every boundary of one pass, and those where a loop wraps back to the start, at the right edge
		marks(canvas , color , bounds , document , index , -1 , total , false , left , width , total);
		if(total > 0) marks(canvas , color , bounds , document , index , total - 1 , total , true , left , width , total);

		float playhead = left + width * Math.min(animation.elapsedTime() , total) / Math.max(1 , total);
		nk_stroke_line(canvas , playhead , bounds.y() , playhead , bounds.y() + rows * ROW , 1.5f , set(color , PLAYHEAD));

		nk_layout_row_dynamic(context , ENTERED_ROW , 1);
		nk_text(context , enteredText(document , index , animation , total) , TEXT_LEFT|TEXT_CENTERED);

	}

	/**
	 * Draws a mark for each begin and end in {@code (t0 , t1]}: begins in the top half of their tag type's row, ends in the bottom half.
	 */
	private void marks(NkCommandBuffer canvas , NkColor color , NkRect bounds , Document document , int index , long t0 , long t1 , boolean looping , float left , float width , long total) {

		long count = document.tagChanges(index , t0 , t1 , looping , NO_ROOM);
		if(changes.length < count * Document.TAG_CHANGE_STRIDE) changes = new long[(int) count * Document.TAG_CHANGE_STRIDE];
		document.tagChanges(index , t0 , t1 , looping , changes);
		for(int k = 0 ; k < count ; k++) {

			int s = k * Document.TAG_CHANGE_STRIDE;
			int row = rowOfType[(int) changes[s + 3]];
			if(row < 0) continue;
			boolean begin = changes[s + 2] == Document.BEGIN;
			float x = left + width * changes[s] / Math.max(1 , total) , y = bounds.y() + row * ROW;
			nk_stroke_line(canvas , x , begin ? y : y + ROW / 2 , x , begin ? y + ROW / 2 : y + ROW , 3 , set(color , begin ? BEGIN : END));

		}

	}

	/**
	 * Returns the line naming the tags most recently entered as the preview plays. The playhead's time is compared with last frame's, and
	 * when it moved, the tags entered in between are asked for, wrapping around the end of the animation.
	 */
	private CharSequence enteredText(Document document , int index , Animation animation , long total) {

		if(animation != lastAnimation) {

			lastAnimation = animation;
			lastTime = -1;
			entered.setLength(0);

		}

		if(!animation.playing() || total == 0) {

			lastTime = -1;
			return entered.length() == 0 ? "Play the animation to see the tags it enters." : entered;

		}

		long now = Math.min((long) animation.elapsedTime() , total - 1);
		if(now != lastTime) {

			//a time before last frame's means playback wrapped to the start
			long from = lastTime , to = lastTime < 0 || now > lastTime ? now : now + total;
			long count = document.enteredTags(index , from , to , true , enteredTags);
			if(count > 0) {

				entered.setLength(0);
				entered.append("Entered: ");
				int listed = (int) Math.min(count , enteredTags.length / Document.ENTERED_TAG_STRIDE);
				for(int k = 0 ; k < listed ; k++) {

					int s = k * Document.ENTERED_TAG_STRIDE;
					if(k > 0) entered.append(" , ");
					int type = (int) enteredTags[s + 2];
					entered.append(document.tagType(type).name());
					if(document.tagType(type).payloadKind() != PayloadKind.NONE) payloadText(entered.append(" = ") , document , type , (int) enteredTags[s + 3]);

				}

			}

			lastTime = now;

		}

		return entered;

	}

	/**
	 * Appends a payload: its enumeration's name for it if the tag type names its values, otherwise the number.
	 */
	private static StringBuilder payloadText(StringBuilder text , Document document , int tagType , int payload) {

		TagType type = document.tagType(tagType);
		if(type.payloadKind() == PayloadKind.NAMED) {

			Enumeration enumeration = document.enumeration(type.enumerationIndex());
			String name = enumeration.nameOf(payload);
			if(name != null) return text.append(name);

		}

		return type.payloadKind() == PayloadKind.NONE ? text.append(type.name()) : text.append(payload);

	}

	private static NkColor set(NkColor color , int rgba) {

		return color.set((byte) (rgba >>> 24) , (byte) (rgba >>> 16) , (byte) (rgba >>> 8) , (byte) rgba);

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

}
