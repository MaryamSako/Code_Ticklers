import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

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
     * Displays old-to-new line mapping on the screen.
     */
    public static void displayLineMapping(String oldFile, String newFile) throws IOException {
        List<String> oldLines = Files.readAllLines(new File(oldFile).toPath(), StandardCharsets.UTF_8);
        List<String> newLines = Files.readAllLines(new File(newFile).toPath(), StandardCharsets.UTF_8);
        int[] mapping = computeMapping(oldFile, newFile, oldLines, newLines);

        System.out.println("Old file line\tNew file line");
        for (int i = 1; i <= oldLines.size(); i++) {
            System.out.println(i + "\t" + mapping[i - 1]);
        }
    }

    /**
     * Writes line-tracking XML. Unix diff identifies changed regions, then
     * recursive Levenshtein distance is used to match removed/added lines.
     */
    public static void writeXml(String oldFile, String newFile, String outputXml,
            String testName, String fileName) throws IOException {
        List<String> oldLines = Files.readAllLines(new File(oldFile).toPath(), StandardCharsets.UTF_8);
        List<String> newLines = Files.readAllLines(new File(newFile).toPath(), StandardCharsets.UTF_8);
        int[] mapping = computeMapping(oldFile, newFile, oldLines, newLines);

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
            xml.append("<LOCATION ORIG=\"").append(i)
                    .append("\" NEW=\"").append(mapping[i - 1]).append("\"/>\n");
        }
        xml.append("</VERSION>\n");

        xml.append("</TEST>\n");
        Files.write(new File(outputXml).toPath(), xml.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Computes old->new line mapping (1-based new line numbers, or -1).
     * Uses Unix diff for changed regions and recursive Levenshtein for pairing.
     */
    private static int[] computeMapping(String oldFile, String newFile,
            List<String> oldLines, List<String> newLines) {
        int[] mapping = new int[oldLines.size()];
        Arrays.fill(mapping, -1);

        FileComparatorSystem comparator = new FileComparatorSystem();
        String diff = comparator.getUnixDiff(oldFile, newFile);

        // No diff output means files are identical after preprocessing.
        if (diff == null || diff.isEmpty()) {
            for (int i = 0; i < oldLines.size() && i < newLines.size(); i++) {
                mapping[i] = i + 1;
            }
            return mapping;
        }

        int oldLine = 1;
        int newLine = 1;
        List<Integer> deleted = new ArrayList<Integer>();
        List<Integer> added = new ArrayList<Integer>();
        List<Integer> unmatchedDeleted = new ArrayList<Integer>();
        List<Integer> unmatchedAdded = new ArrayList<Integer>();

        String[] lines = diff.split("\\R");
        for (String line : lines) {
            if (line.startsWith("@@")) {
                flushBlock(deleted, added, oldLines, newLines, mapping, unmatchedDeleted, unmatchedAdded);
                int[] positions = parseHunkHeader(line);
                oldLine = positions[0];
                newLine = positions[1];
            } else if (line.startsWith("---") || line.startsWith("+++")) {
                continue;
            } else if (line.startsWith(" ")) {
                flushBlock(deleted, added, oldLines, newLines, mapping, unmatchedDeleted, unmatchedAdded);
                if (oldLine - 1 < mapping.length) {
                    mapping[oldLine - 1] = newLine;
                }
                oldLine++;
                newLine++;
            } else if (line.startsWith("-")) {
                deleted.add(Integer.valueOf(oldLine));
                oldLine++;
            } else if (line.startsWith("+")) {
                added.add(Integer.valueOf(newLine));
                newLine++;
            } else if (line.startsWith("\\ No newline")) {
                continue;
            }
        }
        flushBlock(deleted, added, oldLines, newLines, mapping, unmatchedDeleted, unmatchedAdded);

        // Second pass: match remaining lines across hunks (handles moved lines).
        matchLines(unmatchedDeleted, unmatchedAdded, oldLines, newLines, mapping);

        return mapping;
    }

    /**
     * Matches deleted and added lines in a diff block using Levenshtein distance.
     * Unmatched lines are kept for a global pass (to handle moves).
     */
    private static void flushBlock(List<Integer> deleted, List<Integer> added,
            List<String> oldLines, List<String> newLines, int[] mapping,
            List<Integer> unmatchedDeleted, List<Integer> unmatchedAdded) {
        if (deleted.isEmpty() && added.isEmpty()) {
            return;
        }

        boolean[] usedAdded = new boolean[added.size()];
        for (int i = 0; i < deleted.size(); i++) {
            int oldIndex = deleted.get(i).intValue() - 1;
            if (oldIndex < 0 || oldIndex >= oldLines.size()) {
                continue;
            }

            int bestAddedPos = -1;
            int bestDistance = Integer.MAX_VALUE;
            String normalizedOld = normalizeLine(oldLines.get(oldIndex));

            for (int j = 0; j < added.size(); j++) {
                if (usedAdded[j]) {
                    continue;
                }
                int newIndex = added.get(j).intValue() - 1;
                if (newIndex < 0 || newIndex >= newLines.size()) {
                    continue;
                }
                String normalizedNew = normalizeLine(newLines.get(newIndex));
                int distance = Levenshtein.calculateDistance(normalizedOld, normalizedNew);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestAddedPos = j;
                }
            }

            // Pair with the closest added line (when one exists).
            if (bestAddedPos >= 0) {
                mapping[oldIndex] = added.get(bestAddedPos).intValue();
                usedAdded[bestAddedPos] = true;
            } else {
                unmatchedDeleted.add(deleted.get(i));
            }
        }

        for (int j = 0; j < added.size(); j++) {
            if (!usedAdded[j]) {
                unmatchedAdded.add(added.get(j));
            }
        }

        deleted.clear();
        added.clear();
    }

    /**
     * Matches remaining unmatched lines across the whole file (for moved lines).
     */
    private static void matchLines(List<Integer> deleted, List<Integer> added,
            List<String> oldLines, List<String> newLines, int[] mapping) {
        if (deleted.isEmpty() || added.isEmpty()) {
            return;
        }

        boolean[] usedAdded = new boolean[added.size()];
        for (int i = 0; i < deleted.size(); i++) {
            int oldIndex = deleted.get(i).intValue() - 1;
            if (oldIndex < 0 || oldIndex >= oldLines.size() || mapping[oldIndex] != -1) {
                continue;
            }

            int bestAddedPos = -1;
            int bestDistance = Integer.MAX_VALUE;
            String normalizedOld = normalizeLine(oldLines.get(oldIndex));

            for (int j = 0; j < added.size(); j++) {
                if (usedAdded[j]) {
                    continue;
                }
                int newIndex = added.get(j).intValue() - 1;
                if (newIndex < 0 || newIndex >= newLines.size()) {
                    continue;
                }
                String normalizedNew = normalizeLine(newLines.get(newIndex));
                int distance = Levenshtein.calculateDistance(normalizedOld, normalizedNew);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestAddedPos = j;
                }
            }

            if (bestAddedPos >= 0) {
                mapping[oldIndex] = added.get(bestAddedPos).intValue();
                usedAdded[bestAddedPos] = true;
            }
        }
    }

    private static String normalizeLine(String line) {
        return line.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    /**
     * Parses a unified diff hunk header and returns [oldStart, newStart].
     */
    private static int[] parseHunkHeader(String header) {
        // Example: @@ -1,3 +1,4 @@
        String[] parts = header.split(" ");
        int oldStart = parseStart(parts[1]);
        int newStart = parseStart(parts[2]);
        return new int[] { oldStart, newStart };
    }

    private static int parseStart(String token) {
        // token like "-1,3" or "+1" or "+1,4"
        String value = token.substring(1);
        int comma = value.indexOf(',');
        if (comma >= 0) {
            value = value.substring(0, comma);
        }
        return Integer.parseInt(value);
    }

    public static void decomposeFile(String oldFile){
        //The idea is to build a puzzle like system. Where the original file is decomposed into a pattern line by line
        //with variables and repeating names, saves as a character. Then the new file is attempted to be put in the puzzle
        //rows, with every line fitted into the best row for it, after being unix diffed to reduce error. A java parser is
        //intended to be used to make this process easier. 
    }
}

