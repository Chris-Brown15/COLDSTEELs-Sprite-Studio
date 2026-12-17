package cs.csss.project.io;

import static cs.csss.misc.files.FileOperations.*;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

import cs.csss.misc.files.CSFolder;
import cs.csss.project.Animation;
import cs.csss.project.AnimationSwapType;

/**
 * Class modeling the animation file exported by Sprite Studio. An animation file describes where an animation's frames are in the image
 * exported with it, and how long each frame lasts.
 * <p>
 * 	Every multibyte value is <b>big endian</b>, whatever machine wrote the file. Version 2 is laid out as follows:
 * </p>
 * <pre>
 * 	magic        4 bytes   the ASCII characters "CTSA"
 * 	version      int       2
 * 	name         string    a list size prefix (see FileOperations.writeSize: 1 to 4 bytes, the top two bits of the first byte giving the
 * 	                       number of bytes after it) then that many UTF-16 characters, 2 bytes each
 * 	frames       int       number of frames
 * 	leftU        float     left edge of frame 0 as a fraction of the image's width
 * 	bottomV      float     bottom edge of frame 0 as a fraction of the image's height, measured from the image's bottom
 * 	topV         float     top edge of frame 0, measured the same way
 * 	widthU       float     width of one frame as a fraction of the image's width
 * 	then, for each frame:
 * 	  time       float     milliseconds the frame lasts when it swaps by time
 * 	  updates    int       updates the frame lasts when it swaps by updates
 * 	  swapType   byte      0 to swap by time, 1 to swap by updates (AnimationSwapType.byteValue)
 * </pre>
 * <p>
 * 	Frames sit side by side, so frame {@code i} spans {@code leftU + i * widthU} to {@code leftU + (i + 1) * widthU}. Every UV is
 * 	{@code -1} for an animation with no frames.
 * </p>
 * <p>
 * 	Version 1 files have no magic number or version: they start with the name, and everything after the name is in the byte order of the
 * 	machine that wrote them, which was little endian on the machines Sprite Studio runs on. They are still read, assuming the reading
 * 	machine's byte order.
 * </p>
 */
class CTSAFile {

	public static final String FILE_EXTENSION = ".ctsa";

	/**
	 * The first four bytes of every animation file since version 2: the ASCII characters {@code CTSA}.
	 */
	public static final byte[] MAGIC = {'C' , 'T' , 'S' , 'A'};

	/**
	 * Version of animation files this class writes.
	 */
	public static final int VERSION = 2;

	private int version;
	
	private final Animation animation;
	private final ProjectSizeAndPositions imageBounds;

	private final String readFilePath;
	
	private String animationName;
	
	private int numberFrames;
	private float leftU , bottomV , topV , widthU;
	
	private FrameChunk[] frames;
	
	/**
	 * Write constructor.
	 *
	 * @param animation the animation to write
	 * @param imageBounds world area of the exported image the animation's frames are in, which its UVs are relative to
	 */
	public CTSAFile(Animation animation , ProjectSizeAndPositions imageBounds) {

		this.animation = animation;
		this.imageBounds = imageBounds;
		readFilePath = null;
		
	}

	/**
	 * Read constructor for a {@code .ctsa} file. 
	 * 
	 * @param filepath � filepath for reading
	 */
	public CTSAFile(String filepath) {
		
		this.readFilePath = filepath;
		animation = null;
		imageBounds = null;
				
	}
	
	void write(String filepath) throws IOException {

		StringBuilder append = new StringBuilder();
		if(!filepath.endsWith(CSFolder.separator)) append.append(CSFolder.separator);
		append.append(animation.name() + FILE_EXTENSION);

		filepath += append.toString();

		File newFile = new File(filepath);
		var sizes = imageBounds;

		//FileOperations keeps one byte order per thread, so make sure it is big endian rather than trusting the last user to reset it
		setByteOrder(ByteOrder.BIG_ENDIAN);

		try(FileOutputStream writer = new FileOutputStream(newFile)) {

			writer.write(MAGIC);
			putInt(VERSION , writer);
			putString(animation.name() , writer);
			putInt(animation.numberFrames() , writer);
			putFloat(animation.leftU(sizes.leftmostX() , sizes.rightmostX()) , writer);
			putFloat(animation.bottomV(sizes.lowermostY() , sizes.uppermostY()) , writer);
			putFloat(animation.topV(sizes.lowermostY() , sizes.uppermostY()) , writer);
			putFloat(animation.widthU(sizes.leftmostX(), sizes.rightmostX()) , writer);
			putAnimationChunks(writer);

		}

	}

	/**
	 * Reads the file given to the read constructor, in the current format or version 1.
	 *
	 * @throws IOException if the file can't be read, or is from a newer version of Sprite Studio.
	 */
	void read() throws IOException {

		assert Files.exists(Paths.get(readFilePath)) : readFilePath + " does not name a file path.";
		assert readFilePath.endsWith(FILE_EXTENSION) : readFilePath + " does not have the .ctsa file path.";

		try(BufferedInputStream reader = new BufferedInputStream(new FileInputStream(readFilePath))) {

			setByteOrder(ByteOrder.BIG_ENDIAN);

			//version 1 files start with the name instead, so if the magic number isn't there, go back to the start
			reader.mark(MAGIC.length);
			if(Arrays.equals(reader.readNBytes(MAGIC.length) , MAGIC)) {

				version = getInt(reader);
				if(version > VERSION) throw new IOException(readFilePath + " is version " + version + ", newer than this version of Sprite Studio reads.");

			} else {

				reader.reset();
				version = 1;

			}

			animationName = getString(reader);

			//version 1 wrote everything after the name in the writing machine's byte order
			if(version == 1) setByteOrder(ByteOrder.nativeOrder());

			numberFrames = getInt(reader);
			leftU = getFloat(reader);
			bottomV = getFloat(reader);
			topV = getFloat(reader);
			widthU = getFloat(reader);
			frames = getFrameChunks(numberFrames , reader);

		} finally {

			setByteOrder(ByteOrder.BIG_ENDIAN);

		}

	}

	private void putAnimationChunks(FileOutputStream writer) throws IOException{

		animation.forAllFrames(frame -> {

			putFloat(frame.time() , writer);
			//frames only swap by time now; the fields stay so readers of the format don't change
			putInt(0 , writer);
			putByte(AnimationSwapType.SWAP_BY_TIME.byteValue , writer);

		});

	}

	private FrameChunk[] getFrameChunks(int numberChunks , InputStream reader) throws IOException {

		FrameChunk[] chunks = new FrameChunk[numberChunks];
		for(int i = 0 ; i < numberChunks ; i++) chunks[i] = new FrameChunk(getFloat(reader) , getInt(reader) , getByte(reader));
		return chunks;

	}

	/**
	 * Returns the version of the file read, 1 for files from before the magic number.
	 *
	 * @return Version of the file read.
	 */
	int getVersion() {

		return version;

	}

	int getNumberFrames() {
	
		return numberFrames;
		
	}

	float getLeftU() {
		
		return leftU;
		
	}

	float getBottomV() {
		
		return bottomV;
		
	}

	float getTopV() {
		
		return topV;
		
	}

	float getWidthU() {
		
		return widthU;
		
	}

	FrameChunk[] getFrames() {
		
		return frames;
		
	}

	/**
	 * @return the animationname.
	 */
	String getAnimationName() {
		
		return animationName;
		
	}

	record FrameChunk(float time , int updates , byte swapType) {}
	
}
