/**
 * Sprite Studio's command line mode, which runs commands without the window so scripts and other programs can process images.
 * <p>
 * 	{@code SpriteStudioCLI.bat} starts Sprite Studio with {@code -cli} from its own folder. Commands are single-dash switches followed by
 * 	their values and options, given on the command line or, when none are, read from standard input one or more per line. Each command
 * 	prints one {@code ok:} line to standard output when it succeeds; errors, warnings and every log line go to standard error. See
 * 	{@link cs.csss.cli.CliSession CliSession} for the exit codes and {@code -help} for the commands.
 * </p>
 * <p>
 * 	Commands push the same events the editor's UI does, so they undo the same way. OpenGL is still used, through a hidden window, because
 * 	artboards and palettes are textures.
 * </p>
 * <p>
 * 	This package isn't exported: scripts aren't given a way to drive the command line mode.
 * </p>
 */
package cs.csss.cli;
