package cs.csss.ui.utils;

import static cs.csss.ui.utils.UIUtils.toByte;
import static org.lwjgl.nuklear.Nuklear.nk_checkbox_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_begin_text;
import static org.lwjgl.nuklear.Nuklear.nk_combo_end;
import static org.lwjgl.nuklear.Nuklear.nk_combo_item_text;
import static org.lwjgl.nuklear.Nuklear.nk_layout_row_dynamic;
import static org.lwjgl.nuklear.Nuklear.nk_propertyd;
import static sc.core.ui.SCUIConstants.TEXT_LEFT;
import static sc.core.ui.SCUIConstants.TEXT_CENTERED;

import java.util.Arrays;
import java.util.List;

import org.lwjgl.nuklear.NkContext;
import org.lwjgl.nuklear.NkVec2;
import org.lwjgl.system.MemoryStack;

import cs.csss.project.NonVisualLayerPrototype;
import cs.csss.project.NonVisualLayerPrototype.FlagBit;
import cs.csss.project.nvq.NVQEnumeration;
import net.steelsoftworks.nvq.Condition;

/**
 * Lays out controls choosing an NVQ condition (spec §8.3) on a layer type's values, for the editor's previews of NVQ queries. The choices
 * suit the layer type's kind: flags pick bits, enumerations pick named values, and every kind can match a number or a range.
 *
 * <p>
 * 	The condition is made only when a choice changes, so laying out the picker every frame allocates nothing. {@link #version()} changes
 * 	with it, so callers can tell when to query again.
 * </p>
 */
public final class ConditionPicker {

	//named values or bits offered as checkboxes; the rest can be matched by number or range
	private static final int MAX_ITEMS = 16 , ROW = 25;

	/**
	 * The kinds of condition offered.
	 */
	private enum Kind {

		ANY("Any value") ,
		FLAGS_ANY("Has any of these flags") ,
		FLAGS_ALL("Has all of these flags") ,
		ONE_OF("Is one of these values") ,
		EQUALS("Equals") ,
		RANGE("In range");

		final String text;

		Kind(String text) {

			this.text = text;

		}

	}

	private static final Kind[]
		FLAGS_KINDS = {Kind.ANY , Kind.FLAGS_ANY , Kind.FLAGS_ALL , Kind.EQUALS} ,
		ENUMERATED_KINDS = {Kind.ANY , Kind.ONE_OF , Kind.EQUALS , Kind.RANGE} ,
		SCALAR_KINDS = {Kind.ANY , Kind.EQUALS , Kind.RANGE};

	//property names start with # so they are hidden; each picker's are its own, so two pickers in one window keep separate state
	private final String valueName , lowName , highName;
	private final StringBuilder label = new StringBuilder(64);

	private NonVisualLayerPrototype type;
	private Kind kind = Kind.ANY;
	private long value , low , high;
	private final boolean[] picked = new boolean[MAX_ITEMS];

	private Condition condition = Condition.any();
	private String problem;
	private boolean dirty = true;
	private int version;

	/**
	 * Creates a picker.
	 *
	 * @param id text making this picker's hidden property names unique in its window, such as {@code "A"}
	 */
	public ConditionPicker(String id) {

		valueName = "#" + id + "Value:";
		lowName = "#" + id + "From:";
		highName = "#" + id + "To:";

	}

	/**
	 * Lays out the picker for {@code type}. Choosing another layer type than last time starts over from "any value".
	 *
	 * @param context the Nuklear context
	 * @param stack a memory stack for this frame
	 * @param type the layer type whose values are tested
	 */
	public void layout(NkContext context , MemoryStack stack , NonVisualLayerPrototype type) {

		if(type != this.type) {

			this.type = type;
			kind = Kind.ANY;
			value = low = Math.clamp(0 , type.min() , type.max());
			high = type.max();
			Arrays.fill(picked , false);
			dirty = true;

		}

		Kind[] kinds = switch(type.kind()) {
			case FLAGS -> FLAGS_KINDS;
			case ENUMERATED -> ENUMERATED_KINDS;
			case SCALAR -> SCALAR_KINDS;
		};

		nk_layout_row_dynamic(context , ROW , 1);
		if(nk_combo_begin_text(context , kind.text , NkVec2.malloc(stack).set(260 , 30 * kinds.length + 10))) {

			nk_layout_row_dynamic(context , ROW , 1);
			for(Kind x : kinds) if(nk_combo_item_text(context , x.text , TEXT_LEFT|TEXT_CENTERED) && x != kind) {

				kind = x;
				dirty = true;

			}

			nk_combo_end(context);

		}

		switch(kind) {

			case FLAGS_ANY , FLAGS_ALL -> {

				List<FlagBit> bits = type.bits();
				for(int k = 0 ; k < Math.min(MAX_ITEMS , bits.size()) ; k++) {

					FlagBit bit = bits.get(k);
					nk_layout_row_dynamic(context , ROW , 1);
					if(nk_checkbox_text(context , label().append(bit.name()).append(" (bit ").append(bit.bit()).append(')') , toByte(stack , picked[k]))) {

						picked[k] = !picked[k];
						dirty = true;

					}

				}

			}

			case ONE_OF -> {

				List<NVQEnumeration.Entry> entries = type.enumeration().entries();
				for(int k = 0 ; k < Math.min(MAX_ITEMS , entries.size()) ; k++) {

					NVQEnumeration.Entry entry = entries.get(k);
					nk_layout_row_dynamic(context , ROW , 1);
					if(nk_checkbox_text(context , label().append(entry.name()).append(" (").append(entry.value()).append(')') , toByte(stack , picked[k]))) {

						picked[k] = !picked[k];
						dirty = true;

					}

				}

			}

			case EQUALS -> {

				nk_layout_row_dynamic(context , ROW , 1);
				long picked = (long) Math.rint(nk_propertyd(context , valueName , type.lowest() , value , type.highest() , 1 , 0.25f));
				if(picked != value) {

					value = picked;
					dirty = true;

				}

			}

			case RANGE -> {

				nk_layout_row_dynamic(context , ROW , 2);
				long from = (long) Math.rint(nk_propertyd(context , lowName , type.lowest() , low , type.highest() , 1 , 0.25f));
				long to = (long) Math.rint(nk_propertyd(context , highName , type.lowest() , high , type.highest() , 1 , 0.25f));
				if(from != low || to != high) {

					low = from;
					high = to;
					dirty = true;

				}

			}

			case ANY -> {}

		}

		if(dirty) remake();
		if(problem != null) NVQWidgets.problem(context , stack , problem);

	}

	/**
	 * Makes the condition from the current choices, or a problem saying why there is none. Runs only when a choice changed.
	 */
	private void remake() {

		dirty = false;
		version++;
		problem = null;
		condition = null;
		switch(kind) {

			case ANY -> condition = Condition.any();
			case EQUALS -> condition = Condition.equals(value);
			case RANGE -> {

				if(low > high) problem = "The range starts above where it ends.";
				else condition = Condition.inRange(low , high);

			}

			case FLAGS_ANY , FLAGS_ALL -> {

				long bits = 0;
				List<FlagBit> named = type.bits();
				for(int k = 0 ; k < Math.min(MAX_ITEMS , named.size()) ; k++) if(picked[k]) bits |= 1L << named.get(k).bit();
				if(bits == 0) problem = "Pick at least one flag.";
				else condition = kind == Kind.FLAGS_ANY ? Condition.flagsAny(bits) : Condition.flagsAll(bits);

			}

			case ONE_OF -> {

				List<NVQEnumeration.Entry> entries = type.enumeration().entries();
				int count = 0;
				for(int k = 0 ; k < Math.min(MAX_ITEMS , entries.size()) ; k++) if(picked[k]) count++;
				if(count == 0) problem = "Pick at least one value.";
				else {

					long[] values = new long[count];
					count = 0;
					for(int k = 0 ; k < Math.min(MAX_ITEMS , entries.size()) ; k++) if(picked[k]) values[count++] = entries.get(k).value();
					condition = Condition.inSet(values);

				}

			}

		}

	}

	/**
	 * Returns the condition chosen, or {@code null} if the choices don't make one yet, such as no flags picked.
	 *
	 * @return The condition, or {@code null}.
	 */
	public Condition condition() {

		return condition;

	}

	/**
	 * Returns why there is no condition, or {@code null} if there is one.
	 *
	 * @return The problem, or {@code null}.
	 */
	public String problem() {

		return problem;

	}

	/**
	 * Returns a number that changes whenever the condition does.
	 *
	 * @return The picker's version.
	 */
	public int version() {

		return version;

	}

	private StringBuilder label() {

		label.setLength(0);
		return label;

	}

}
