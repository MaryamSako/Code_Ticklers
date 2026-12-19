import java.io.IOException;
import java.util.Scanner;

public class SourceControlSystem {
  public static void main(String[] args) throws IOException {

    FileComparatorSystem fileComparatorSystem = new FileComparatorSystem();

    // User inputs the names of two files to compare
    // from the command line.
    String oldFile = args[0];
    String newFile = args[1];

    // Checks if the file paths are valid.
    boolean oldFileExists = fileComparatorSystem.checkIfFileExists(oldFile);
    boolean newFileExists = fileComparatorSystem.checkIfFileExists(newFile);

    // Continuously prompts the user to enter valid file paths
    // until they do.
    if (!oldFileExists || !newFileExists) {
      Scanner scanner = new Scanner(System.in);
      while (!oldFileExists || !newFileExists) {
        System.out.printf("At least one of the entered file paths is invalid. Please try again: ");
        oldFile = scanner.next();
        newFile = scanner.next();

        oldFileExists = fileComparatorSystem.checkIfFileExists(oldFile);
        newFileExists = fileComparatorSystem.checkIfFileExists(newFile);
      }
      // Do not close Scanner(System.in) to avoid closing System.in.
    }

    String unixDiff = fileComparatorSystem.getUnixDiff(oldFile, newFile);
    System.out.println(unixDiff);

    // Run line tracking after diff (uses Unix diff regions + Levenshtein matching).
    LineTracker.displayLineMapping(oldFile, newFile);
    LineTracker.writeXml(oldFile, newFile, "line-mapping.xml",
        "TEST1", new java.io.File(oldFile).getName());
  }
}
