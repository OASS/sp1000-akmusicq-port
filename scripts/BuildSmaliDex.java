import brut.androlib.smali.SmaliBuilder;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Assemble an apktool-decoded smali directory to a single DEX with apktool's
 * bundled SmaliBuilder/dexlib2 (apktool 3.0.3).
 *
 * Usage: java -cp "<apktool.jar>;build-helper" BuildSmaliDex <smaliDir> <out.dex> 29
 * On POSIX use ':' instead of ';' in the classpath.
 */
public class BuildSmaliDex {
    public static void main(String[] arguments) throws Exception {
        File source = new File(arguments[0]);
        File output = new File(arguments[1]);
        int apiLevel = Integer.parseInt(arguments[2]);

        List<Path> files;
        try (java.util.stream.Stream<Path> walk = Files.walk(source.toPath())) {
            files = walk.filter(path -> path.toString().endsWith(".smali"))
                    .sorted()
                    .collect(Collectors.toList());
        }

        SmaliBuilder builder = new SmaliBuilder(apiLevel);
        DexBuilder dexBuilder = new DexBuilder(new Opcodes(apiLevel));
        int count = 0;
        for (Path file : files) {
            if (!builder.buildFile(file.toFile(), dexBuilder)) {
                throw new RuntimeException("Failed to build " + file);
            }
            count++;
        }
        dexBuilder.writeTo(new FileDataStore(output));
        System.out.println("Assembled " + count + " smali classes into " + output);
    }
}
