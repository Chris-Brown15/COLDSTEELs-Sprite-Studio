package cs.csss.project.nvq;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The nonvisual data of an artboard that isn't positional: its origin and its tags (NVQ spec §5.4). A shallow copy of an artboard shares
 * its source's frame data, as NVQ exports them as one frame.
 */
public class FrameData {

	/**
	 * A tag on an artboard.
	 *
	 * @param type its type
	 * @param payload its payload, which {@code type} accepts
	 */
	public record Tag(TagTypeDefinition type , int payload) {

		/**
		 * Checks the tag.
		 */
		public Tag {

			Objects.requireNonNull(type);

		}

		/**
		 * Returns how this tag reads, such as {@code Spawn = muzzle}, or just the type's name for a type with no payload.
		 *
		 * @return The tag as text.
		 */
		public String text() {

			String payloadText = type.payloadText(payload);
			return payloadText.isEmpty() ? type.name() : type.name() + " = " + payloadText;

		}

	}

	private long originX , originY;
	private final List<Tag> tags = new ArrayList<>();

	/**
	 * Returns the x coordinate of the origin, in texels from the artboard's left edge, as an NVQ raw.
	 *
	 * @return X coordinate of the origin.
	 */
	public long originX() {

		return originX;

	}

	/**
	 * Returns the y coordinate of the origin, in texels from the artboard's bottom edge, as an NVQ raw.
	 *
	 * @return Y coordinate of the origin.
	 */
	public long originY() {

		return originY;

	}

	/**
	 * Moves the origin.
	 *
	 * @param x x coordinate in texels from the left edge, as an NVQ raw
	 * @param y y coordinate in texels from the bottom edge, as an NVQ raw
	 */
	public void origin(long x , long y) {

		originX = x;
		originY = y;

	}

	/**
	 * Returns the tags, in the order they were added.
	 *
	 * @return An unmodifiable view of the tags.
	 */
	public List<Tag> tags() {

		return Collections.unmodifiableList(tags);

	}

	/**
	 * Adds a tag at {@code index}.
	 *
	 * @param index position among the tags, from 0 to the number of tags
	 * @param tag a tag
	 */
	public void addTag(int index , Tag tag) {

		tags.add(index , Objects.requireNonNull(tag));

	}

	/**
	 * Removes the tag at {@code index}.
	 *
	 * @param index position of a tag
	 * @return The tag removed.
	 */
	public Tag removeTag(int index) {

		return tags.remove(index);

	}

	/**
	 * Removes every tag of a type, as when the type is deleted.
	 *
	 * @param type a tag type
	 */
	public void removeTagsOf(TagTypeDefinition type) {

		tags.removeIf(tag -> tag.type == type);

	}

	/**
	 * Returns an independent copy, for an artboard duplicated rather than shallow copied.
	 *
	 * @return A copy of this frame data.
	 */
	public FrameData copy() {

		FrameData copy = new FrameData();
		copy.origin(originX , originY);
		copy.tags.addAll(tags);
		return copy;

	}

}
