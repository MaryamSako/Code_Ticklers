import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public class LineTracker {
    /**
     * Example usage:
     * java LineTracker <oldFile> <newFile> <outputXml> [testName] [fileName]
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 3) {
            System.out.println("Usage: java LineTracker <oldFile> <newFile> <outputXml> [testName] [fileName]");
            return;
        }

        String oldFile = args[0];
        String newFile = args[1];
        String outputXml = args[2];
        String testName = args.length > 3 ? args[3] : "TEST1";
        String fileName = args.length > 4 ? args[4] : new File(oldFile).getName();

        writeXml(oldFile, newFile, outputXml, testName, fileName);
    }

    /**
     * Writes the XML skeleton. Each old line gets an address in both versions.
     * Version 2 currently uses the same address as version 1; the real
     * old-to-new line mapping will replace this later.
     */
    public static void writeXml(String oldFile, String newFile, String outputXml,
            String testName, String fileName) throws IOException {
        List<String> oldLines = Files.readAllLines(new File(oldFile).toPath(), StandardCharsets.UTF_8);
        List<String> newLines = Files.readAllLines(new File(newFile).toPath(), StandardCharsets.UTF_8);

        StringBuilder xml = new StringBuilder();
        xml.append("<TEST NAME=\"").append(testName)
                .append("\" FILE=\"").append(fileName).append("\">\n");

        xml.append("<VERSION NUMBER=\"1\" CHECKED=\"TRUE\">\n");
        for (int i = 1; i <= oldLines.size(); i++) {
            xml.append("<LOCATION ORIG=\"").append(i)
                    .append("\" NEW=\"").append(i).append("\"/>\n");
        }
        xml.append("</VERSION>\n");

        xml.append("<VERSION NUMBER=\"2\" CHECKED=\"TRUE\">\n");
        for (int i = 1; i <= oldLines.size(); i++) {
            // TODO: replace with the real old-to-new line mapping.
            int newAddress = i <= newLines.size() ? i : -1;
            xml.append("<LOCATION ORIG=\"").append(i)
                    .append("\" NEW=\"").append(newAddress).append("\"/>\n");
        }
        xml.append("</VERSION>\n");

        xml.append("</TEST>\n");
        Files.write(new File(outputXml).toPath(), xml.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static void decomposeFile(String oldFile){
        //The idea is to build a puzzle like system. Where the original file is decomposed into a pattern line by line
        //with variables and repeating names, saves as a character. Then the new file is attempted to be put in the puzzle
        //rows, with every line fitted into the best row for it, after being unix diffed to reduce error. A java parser is
        //intended to be used to make this process easier. 
    }
}

